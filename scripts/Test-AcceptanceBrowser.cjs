const assert = require('node:assert/strict')
const fs = require('node:fs/promises')
const path = require('node:path')

const cases = []
const network = []
let config, expect, step
const pin = '713864'
const password = 'Synthetic-browser-test-only-94'
const seededType = '园景大床房（演示）'

function date(days) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit' })
    .format(new Date(Date.now() + days * 86400000))
}

function account(tag) {
  return { email: `${tag}-${config.run}@example.test`, password, displayName: `QA ${tag}` }
}

async function go(page, route) {
  await page.goto(config.origin + route, { waitUntil: 'domcontentloaded' })
}

async function api(context, route, options = {}) {
  const headers = { Accept: 'application/json' }
  if (options.method && options.method !== 'GET') {
    const csrfResponse = await context.request.get(`${config.origin}/api/v1/auth/csrf`)
    assert.equal(csrfResponse.status(), 200, 'CSRF request failed')
    const { data } = await csrfResponse.json()
    headers[data.headerName] = data.token
  }
  const response = await context.request.fetch(`${config.origin}/api/v1${route}`, { ...options, headers })
  network.push({ step, method: options.method || 'GET', path: `/api/v1${route.split('?')[0]}`, status: response.status() })
  assert.ok(response.ok(), `${route.split('?')[0]} returned ${response.status()}`)
  return (await response.json()).data
}

async function clickRequest(page, locator, method, route) {
  const [response] = await Promise.all([
    page.waitForResponse(r => {
      const url = new URL(r.url())
      return url.origin === config.origin && url.pathname === `/api/v1${route}` && r.request().method() === method
    }),
    locator.click(),
  ])
  assert.ok(response.ok(), `${method} ${route} returned ${response.status()}`)
  if (response.status() !== 204) return (await response.json()).data
}

async function signIn(page, role, user) {
  await go(page, `/login/${role}`)
  await page.getByLabel('邮箱', { exact: true }).fill(user.email)
  await page.getByLabel('密码', { exact: true }).fill(user.password)
  const result = await clickRequest(page, page.getByRole('button', { name: /登录.*空间/ }), 'POST', '/auth/login')
  assert.equal(result.role, role.toUpperCase())
  await expect(page).toHaveURL(`${config.origin}/${role}`)
}

async function prepareStaff(browser, admin) {
  const staff = account('staff')
  const context = await browser.newContext()
  try {
    const user = await api(context, '/auth/register', { method: 'POST', data: staff })
    await signIn(await context.newPage(), 'admin', admin)
    const changed = await api(context, `/admin/users/${user.id}/role`, { method: 'PUT', data: { role: 'STAFF' } })
    assert.equal(changed.role, 'STAFF')
    return staff
  } finally { await context.close() }
}

async function capture(page, name) {
  const file = `screenshots/${name}.png`
  await page.screenshot({
    path: path.join(config.evidence, file),
    animations: 'disabled',
    fullPage: true,
    mask: [page.locator('input[type="password"]')],
    timeout: 10000,
  })
  return file
}

async function roomType(context) {
  const type = (await api(context, '/room-types')).find(row => row.name === seededType)
  assert.ok(type, 'Seeded room type is missing')
  return type
}

async function selectRoomType(page, typeId) {
  assert.match(typeId, /^\d+$/, 'Expected a numeric room type ID')
  // The wrapping label also contains every option, so select by the rendered option value.
  const option = page.locator(`option[value="${typeId}"]`)
  const select = page.getByRole('combobox').filter({ has: option })
  await select.selectOption({ value: typeId })
  await expect(select).toHaveValue(typeId)
}

async function stay(page, typeId, checkIn, checkOut) {
  await page.getByLabel('入住日期').fill(checkIn)
  await page.getByLabel('离店日期').fill(checkOut)
  await selectRoomType(page, typeId)
  await page.getByLabel('每间人数').fill('2')
}

async function customerJourney(page, evidence) {
  step = 'register-customer-ui'
  const customer = account('customer')
  await go(page, '/login/customer')
  await page.getByRole('button', { name: /立即注册/ }).click()
  await page.getByLabel('称呼').fill(customer.displayName)
  await page.getByLabel('邮箱', { exact: true }).fill(customer.email)
  await page.getByLabel('密码', { exact: true }).fill(customer.password)
  await clickRequest(page, page.getByRole('button', { name: /注册账户/ }), 'POST', '/auth/register')
  await signIn(page, 'customer', customer)

  step = 'quote-and-create-booking-ui'
  const context = page.context()
  const type = await roomType(context)
  await go(page, '/customer/explore')
  await stay(page, type.id, date(14), date(16))
  step = 'create-booking-ui'
  const quote = await clickRequest(page, page.getByRole('button', { name: /获取本次报价/ }), 'POST', '/quotes')
  await page.getByLabel('联系人').fill('Browser booking fixture')
  await page.getByLabel('联系邮箱').fill(customer.email)
  await page.getByLabel('联系电话').fill('13800000000')
  const booking = await clickRequest(page, page.getByRole('button', { name: '确认预订，前往付款' }), 'POST', '/bookings')
  assert.equal(booking.totalAmount, quote.totalAmount)
  await expect(page).toHaveURL(`${config.origin}/customer/bookings/${booking.id}`)
  await page.getByRole('link', { name: '前往付款', exact: true }).click()
  await expect(page).toHaveURL(`${config.origin}/customer/payments/${booking.paymentOrderId}`)
  evidence.bookingId = booking.id
  evidence.orderId = booking.paymentOrderId

  step = 'wallet-and-pay-ui'
  await page.getByLabel('验证本项目登录密码').fill(customer.password)
  await page.getByLabel('新的6位数字支付密码').fill(pin)
  await page.getByLabel('再次输入支付密码').fill(pin)
  await clickRequest(page, page.getByRole('button', { name: '保存支付密码' }), 'POST', '/sandbox/wallet/setup')
  await page.getByText('模拟充值（不连接银行）', { exact: true }).click()
  await page.getByLabel('充值额度').selectOption('10000.00')
  await page.getByLabel('沙箱支付密码', { exact: true }).fill(pin)
  await clickRequest(page, page.getByRole('button', { name: '确认模拟充值' }), 'POST', '/sandbox/wallet/credits')
  const payment = await clickRequest(page, page.getByRole('button', { name: '创建支付请求' }), 'POST', `/payment-orders/${booking.paymentOrderId}/attempts`)
  const attempt = payment.attempts[0]
  await page.getByRole('button', { name: '进入收银台' }).click()
  await page.getByLabel('6位沙箱支付密码').fill(pin)
  await clickRequest(page, page.getByRole('button', { name: /授权扣款/ }), 'POST', `/sandbox/payment-attempts/${attempt.id}/authorize`)
  await expect.poll(async () => (await api(context, `/payment-orders/${booking.paymentOrderId}`)).status, { timeout: 30000 }).toBe('SUCCEEDED')
  await page.getByRole('button', { name: '查询支付结果' }).click()
  await expect(page.getByRole('heading', { name: /Alipay.*已成功/ })).toBeVisible()
  const entries = await api(context, '/sandbox/wallet/entries')
  assert.equal(entries.filter(entry => entry.kind === 'PAYMENT').length, 1)
  evidence.trade = attempt.outTradeNo
  evidence.screenshots.push(await capture(page, 'customer-payment'))

  step = 'amend-confirmed-booking-ui'
  await go(page, `/customer/bookings/${booking.id}`)
  await page.getByRole('button', { name: '调整入住安排' }).click()
  await stay(page, type.id, date(14), date(15))
  const amendment = `/bookings/${booking.id}/amendments`
  await clickRequest(page, page.getByRole('button', { name: '计算改订差价' }), 'POST', `/bookings/${booking.id}/amendment-quotes`)
  const change = await clickRequest(page, page.getByRole('button', { name: '确认提交改订' }), 'POST', amendment)
  assert.equal(change.state, 'APPLIED')
  await expect(page.getByRole('heading', { name: /第 2 版/ })).toBeVisible()
  assert.equal((await api(context, `/bookings/${booking.id}`)).revision, 2)
  evidence.changeId = change.id
  evidence.screenshots.push(await capture(page, 'customer-amendment'))
}

async function staffJourney(page, evidence, staff) {
  step = 'staff-create-room-ui'
  await signIn(page, 'staff', staff)
  const type = await roomType(page.context())
  await go(page, '/staff/rooms')
  await selectRoomType(page, type.id)
  step = 'staff-submit-room-ui'
  const number = `QA-${config.run.slice(-12)}`
  await page.getByLabel('新房号').fill(number)
  const room = await clickRequest(page, page.getByRole('button', { name: '添加房间' }), 'POST', '/admin/rooms')
  const available = async () => (await api(page.context(), `/availability?checkIn=${date(27)}&checkOut=${date(28)}&rooms=1&guestsPerRoom=2`))
    .find(row => row.roomType.id === type.id)?.availableRooms ?? 0
  const before = await available()
  step = 'staff-block-and-release-ui'
  const row = page.getByRole('row').filter({ hasText: number })
  await row.getByRole('button', { name: '维护封房' }).click()
  await page.getByLabel('开始日期').fill(date(27))
  await page.getByLabel('结束日期（不含）').fill(date(28))
  await page.getByLabel('封房原因').fill('Browser fixture')
  const blockId = await clickRequest(page, page.getByRole('button', { name: '新增封房' }), 'POST', `/admin/rooms/${room.id}/blocks`)
  assert.equal(await available(), before - 1)
  await expect(page.getByText(/Browser fixture.*生效中/)).toBeVisible()
  evidence.screenshots.push(await capture(page, 'staff-room-block'))
  await clickRequest(page, page.getByRole('button', { name: '解除封房' }), 'DELETE', `/admin/room-blocks/${blockId}`)
  assert.equal(await available(), before)
  Object.assign(evidence, { roomId: room.id, blockId, availableBefore: before, availableAfterRelease: before })
}

async function adminJourney(page, evidence, admin) {
  step = 'administrator-saves-catalog-ui'
  await signIn(page, 'admin', admin)
  await go(page, '/admin/catalog')
  await page.getByRole('button', { name: /创建房型/ }).click()
  const name = `Audit fixture ${config.run}`
  await page.getByLabel('名称', { exact: true }).fill(name)
  await page.getByLabel('说明').fill('Isolated browser test')
  await page.getByLabel('入住人数上限').fill('2')
  await page.getByLabel('基础房价（元/晚）').fill('199.00')
  const type = await clickRequest(page, page.getByRole('button', { name: '保存', exact: true }), 'POST', '/admin/room-types')
  await expect(page.getByRole('row').filter({ hasText: name })).toBeVisible()
  assert.ok((await api(page.context(), '/admin/audit-logs')).some(row => row.action === 'CREATE_TYPE' && row.resourceId === type.id))
  evidence.resourceId = type.id
  evidence.screenshots.push(await capture(page, 'admin-catalog-write'))
}

async function mailboxJourney(browser, page, evidence, staff) {
  step = 'mail-send-ui'
  const sender = account('mail')
  await api(page.context(), '/auth/register', { method: 'POST', data: sender })
  await signIn(page, 'customer', sender)
  await go(page, '/customer/mail')
  await page.getByRole('button', { name: /写邮件/ }).click()
  await page.getByLabel(/收件邮箱/).fill(staff.email)
  const subject = `Browser message ${config.run}`
  await page.getByLabel('主题').fill(subject)
  await page.getByLabel('正文').fill('Synthetic local message')
  const sent = await clickRequest(page, page.getByRole('button', { name: /发送邮件/ }), 'POST', '/mail/messages')

  const recipient = await browser.newContext()
  try {
    step = 'mail-read-trash-restore-ui'
    const inbox = await recipient.newPage()
    observe(inbox)
    await signIn(inbox, 'staff', staff)
    await expect.poll(async () => (await api(recipient, '/mail/messages')).items.some(row => row.id === sent.id), { timeout: 30000 }).toBe(true)
    await go(inbox, '/staff/mail')
    await inbox.getByRole('button', { name: new RegExp(subject) }).click()
    await expect(inbox.getByText('Synthetic local message', { exact: true })).toBeVisible()
    await clickRequest(inbox, inbox.getByRole('button', { name: '标为已读' }), 'PUT', `/mail/messages/${sent.id}/read`)
    await expect(inbox.getByRole('button', { name: '标为未读' })).toBeVisible()
    await clickRequest(inbox, inbox.getByRole('button', { name: '删除收件副本' }), 'PUT', `/mail/messages/${sent.id}/visibility`)
    await inbox.getByRole('button', { name: '回收站' }).click()
    await inbox.getByRole('button', { name: new RegExp(subject) }).click()
    await clickRequest(inbox, inbox.getByRole('button', { name: '恢复收件副本' }), 'PUT', `/mail/messages/${sent.id}/visibility`)
    await inbox.getByRole('button', { name: '收件箱' }).click()
    await expect(inbox.getByRole('button', { name: new RegExp(subject) })).toBeVisible()
    evidence.messageId = sent.id
    evidence.screenshots.push(await capture(inbox, 'mail-inbox-restored'))
  } finally { await recipient.close() }
}

async function run(browser, id, scenario) {
  const context = await browser.newContext()
  step = 'starting'
  const result = { id, screenshots: [] }
  let page
  try {
    page = await context.newPage()
    observe(page)
    await scenario(page, result)
    result.status = 'PASS'
  } catch (error) {
    Object.assign(result, { status: 'FAIL', step, error: error.name })
    let detail = String(error.message ?? error.name)
    for (const secret of [password, pin, config.adminPassword, config.customer?.password]) {
      if (secret) detail = detail.split(secret).join('[redacted]')
    }
    result.detail = detail.split('\n').slice(0, 8).join('\n')
    try {
      if (page) result.screenshots.push(await capture(page, `${id.toLowerCase()}-failure`))
    } catch {
      // The network and step evidence still records failures that closed the page.
    }
    process.exitCode = 1
  } finally {
    cases.push(result)
    await context.close()
    console.log(`${result.status} ${id}${result.step ? ` at ${result.step}` : ''}`)
  }
}

function observe(page) {
  page.setDefaultTimeout(15000)
  page.on('response', response => {
    const url = new URL(response.url())
    if (url.origin === config.origin && url.pathname.startsWith('/api/v1/')) {
      network.push({ step, method: response.request().method(), path: url.pathname, status: response.status() })
    }
  })
}

async function workerProof(page, result) {
  step = 'worker-recovery-sign-in'
  await signIn(page, 'customer', config.customer)
  step = 'worker-confirmed-booking'
  await go(page, `/customer/bookings/${config.bookingId}`)
  await expect(page.getByRole('heading', { name: `预订 #${config.bookingId}`, exact: true })).toBeVisible()
  await expect(page.locator('section .pill').filter({ hasText: /^已确认$/ })).toBeVisible()
  await expect(page.getByRole('link', { name: '查看付款记录', exact: true })).toBeVisible()
  result.bookingId = config.bookingId
  result.screenshots.push(await capture(page, config.proof))
}

async function main() {
  const fixture = JSON.parse(await fs.readFile(process.argv[2], 'utf8'))
  assert.match(fixture.origin, /^http:\/\/localhost:\d+$/)
  if (fixture.proof) {
    assert.match(fixture.proof, /^worker-[ab]-recovered$/)
    assert.match(fixture.bookingId, /^\d+$/)
  }
  config = fixture
  await fs.mkdir(path.join(config.evidence, 'screenshots'), { recursive: true })
  const playwright = require('../frontend/node_modules/@playwright/test')
  expect = playwright.expect.configure({ timeout: 15000 })
  const browser = await playwright.chromium.launch({ channel: 'msedge', headless: true })
  try {
    if (config.proof) {
      await run(browser, config.proof, workerProof)
      return
    }
    const admin = { email: 'acceptance-admin@example.test', password: config.adminPassword }
    let staff
    try { staff = await prepareStaff(browser, admin) }
    catch (error) { cases.push({ id: 'STAFF-FIXTURE', status: 'FAIL', error: error.name }); process.exitCode = 1 }
    await run(browser, 'CUSTOMER-BOOK-PAY-AMEND', customerJourney)
    await run(browser, 'ADMIN-CATALOG-AUDIT', (page, result) => adminJourney(page, result, admin))
    if (staff) {
      await run(browser, 'STAFF-BLOCK-RELEASE', (page, result) => staffJourney(page, result, staff))
      await run(browser, 'MAIL-SEND-READ-RESTORE', (page, result) => mailboxJourney(browser, page, result, staff))
    } else {
      cases.push({ id: 'STAFF-BLOCK-RELEASE', status: 'BLOCKED', reason: 'Staff fixture failed' })
      cases.push({ id: 'MAIL-SEND-READ-RESTORE', status: 'BLOCKED', reason: 'Staff fixture failed' })
    }
  } finally { await browser.close() }
}

main().catch(error => {
  cases.push({ id: 'BROWSER-SETUP', status: 'BLOCKED', error: error.code || error.name })
  console.error(`Browser setup blocked: ${error.code || error.name}. Check Node, Playwright and Edge installation.`)
  process.exitCode = 2
}).finally(async () => {
  if (!config?.evidence) return
  const report = config.proof ? `${config.proof}-browser` : 'browser'
  await fs.writeFile(path.join(config.evidence, `${report}-results.json`), JSON.stringify(cases, null, 2) + '\n')
  await fs.writeFile(path.join(config.evidence, `${report}-network.jsonl`), network.map(entry => JSON.stringify(entry)).join('\n') + '\n')
})
