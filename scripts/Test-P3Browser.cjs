const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const readline = require('node:readline/promises')
const { execFileSync } = require('node:child_process')
const { chromium, expect } = require('../frontend/node_modules/@playwright/test')

const root = path.resolve(__dirname, '..')
const base = 'http://localhost:15173'
const resultKey = 'system/p3-browser/latest'
const output = path.join(root, 'results', resultKey)
const resultTool = path.join(__dirname, 'test_result_paths.py')
const report = []
const batch = new Date().toISOString().replace(/[:.]/g, '-')
const pauseForScreenshots = process.argv.includes('--pause-for-screenshots')
let evidenceActive = false

async function screenshotCheckpoint(page, label) {
  if (!pauseForScreenshots) return null
  const folder = path.join(output, 'screenshots')
  const file = path.join(folder, `${label}.png`)
  fs.mkdirSync(folder, { recursive: true })
  const terminal = readline.createInterface({ input: process.stdin, output: process.stdout })
  try {
    await terminal.question(`${label}: review the visible page, then press Enter to save and continue. `)
    await page.screenshot({ path: file })
    return path.relative(root, file)
  } finally {
    terminal.close()
  }
}

function readProperties(relativePath) {
  const entries = fs.readFileSync(path.join(root, relativePath), 'utf8').split(/\r?\n/)
  return Object.fromEntries(entries.flatMap((line) => {
    const match = line.match(/^([^#!=\s][^=]*)=(.*)$/)
    if (!match) return []
    return [[match[1].trim(), match[2].trim().replace(/^(['"])(.*)\1$/, '$2')]]
  }))
}

async function go(page, route) {
  await page.goto(base + route, { waitUntil: 'domcontentloaded' })
}

async function signIn(page, role, email, password, expectedStatus = 200) {
  await go(page, `/login/${role}`)
  await page.getByLabel('邮箱', { exact: true }).fill(email)
  await page.getByLabel('密码', { exact: true }).fill(password)
  const [response] = await Promise.all([
    page.waitForResponse((response) =>
      new URL(response.url()).pathname === '/api/v1/auth/login' &&
      response.request().method() === 'POST',
    ),
    page.getByRole('button', { name: /登录.*空间/ }).click(),
  ])
  assert.equal(response.status(), expectedStatus, `Unexpected ${role} login HTTP status`)
  // Leaving the login page during this request can abort the session cookie or race Vue's redirect.
  if (expectedStatus === 200) await expect(page).toHaveURL(`${base}/${role}`, { timeout: 15000 })
}

async function check(browser, name, scenario) {
  const context = await browser.newContext()
  const page = await context.newPage()
  const screenshots = []
  let step = 'open page'
  try {
    await scenario(page, (label) => { step = label }, async (label) => {
      const file = await screenshotCheckpoint(page, label)
      if (file) screenshots.push(file)
    })
    report.push({ case: name, result: 'PASS', ...(screenshots.length ? { screenshots } : {}) })
    console.log(`PASS ${name}`)
  } catch (error) {
    const observed = { case: name, result: 'FAIL', step, error: error.name, pathname: new URL(page.url()).pathname }
    if (typeof error.actual === 'number' && typeof error.expected === 'number') {
      observed.http = { actual: error.actual, expected: error.expected }
    }
    if (screenshots.length) observed.screenshots = screenshots
    report.push(observed)
    console.log(`FAIL ${name} at ${step} (${error.name})`)
    process.exitCode = 1
  } finally {
    await context.close()
  }
}

async function checkPaymentHistory(browser, api) {
  const payment = api.findLast((entry) => entry.case === 'SYS-02 Wechat' && entry.result === 'STARTED')
  assert.ok(payment, 'P3 Wechat payment evidence is missing')
  const state = JSON.parse(fs.readFileSync(path.join(root, '.local', 'p3-live-state.json'), 'utf8'))
  assert.ok(state.second_booking, 'P3 amended booking fixture is missing')
  await check(browser, 'SYS-02 live payment and SYS-03 booking history', async (page, step, capture) => {
    step('wait for customer session and workspace')
    await signIn(page, 'customer', `p3-${state.run}-c1@example.test`, state.password)
    step('open paid Wechat order')
    await go(page, `/customer/payments/${payment.order}`)
    await expect(page.getByRole('heading', { name: '支付尝试记录' })).toBeVisible()
    await expect(page.getByRole('heading', { name: /Wechat/ })).toBeVisible()
    await capture('sys-02-sandbox-payment')
    step('open amended booking history')
    await go(page, `/customer/bookings/${state.second_booking}`)
    await expect(page.getByRole('heading', { name: '变更与退款记录' })).toBeVisible()
    await expect(page.getByRole('heading', { name: /改订/ })).toBeVisible()
    await capture('sys-03-amendment-history')
  })
}

async function main() {
  execFileSync('python', [resultTool, 'begin', resultKey, batch], { stdio: ['ignore', 'ignore', 'inherit'] })
  evidenceActive = true
  if (pauseForScreenshots && !process.stdin.isTTY) {
    throw new Error('Screenshot checkpoints require an interactive terminal.')
  }
  const config = readProperties('.local/development.test.env')
  const demo = readProperties('.local/p3-demo-accounts.properties')
  assert.equal(config.SERVER_PORT, '18080')
  const customer = 'lin.demo@example.test'
  const staff = 'frontdesk.demo@example.test'
  const checksPath = path.join(root, 'results', 'system', 'p3', 'live', 'checks.jsonl')
  const api = fs.existsSync(checksPath)
    ? fs.readFileSync(checksPath, 'utf8').trim().split('\n').map((line) => JSON.parse(line))
    : []

  const browser = await chromium.launch({ channel: 'msedge', headless: !pauseForScreenshots })
  try {
    if (process.argv.includes('--payment-only')) {
      await checkPaymentHistory(browser, api)
      return
    }
    await check(browser, 'SYS-01 public catalog', async (page) => {
      await go(page, '/explore')
      await expect(page.getByRole('heading', { name: '园景大床房（演示）' })).toBeVisible()
    })
    await check(browser, 'SYS-01 customer portal and sign-out', async (page) => {
      await signIn(page, 'customer', customer, demo[customer])
      await expect(page).toHaveURL(`${base}/customer`)
      const nav = page.getByRole('navigation', { name: '工作空间导航' })
      await expect(nav.getByRole('link', { name: '探索客房' })).toBeVisible()
      await expect(nav.getByRole('link', { name: '账户与角色' })).toHaveCount(0)
      await go(page, '/admin/users')
      await expect(page).toHaveURL(`${base}/customer`)
      await nav.getByRole('link', { name: '沙箱钱包' }).click()
      await expect(page.getByRole('heading', { name: '沙箱钱包' })).toBeVisible()
      await nav.getByRole('link', { name: '会员权益' }).click()
      await expect(page.getByRole('heading', { name: '你的会员权益已生效' })).toBeVisible()
      await nav.getByRole('link', { name: '我的邮箱' }).click()
      await expect(page.getByRole('heading', { name: '我的邮箱' })).toBeVisible()
      await page.getByRole('button', { name: '退出登录' }).click()
      await expect(page).toHaveURL(`${base}/login/customer`)
      await go(page, '/customer/bookings')
      await expect(page).toHaveURL(`${base}/login/customer`)
    })
    await check(browser, 'SYS-01 wrong portal', async (page) => {
      await signIn(page, 'admin', customer, demo[customer], 403)
      await expect(page.getByRole('alert')).toContainText('账户角色与当前登录入口不符')
      await expect(page.getByRole('navigation', { name: '工作空间导航' })).toHaveCount(0)
    })
    await check(browser, 'SYS-04 staff workspace', async (page) => {
      await signIn(page, 'staff', staff, demo[staff])
      await expect(page).toHaveURL(`${base}/staff`)
      const nav = page.getByRole('navigation', { name: '工作空间导航' })
      await expect(nav.getByRole('link', { name: '账户与角色' })).toHaveCount(0)
      await nav.getByRole('link', { name: '客房与封房' }).click()
      await expect(page.getByRole('heading', { name: '客房与封房' })).toBeVisible()
    })
    await check(browser, 'SYS-04 admin audit and SYS-05 all-site mailbox', async (page) => {
      await signIn(page, 'admin', config.BOOTSTRAP_ADMIN_EMAIL, config.BOOTSTRAP_ADMIN_PASSWORD)
      await expect(page).toHaveURL(`${base}/admin`)
      const nav = page.getByRole('navigation', { name: '工作空间导航' })
      await nav.getByRole('link', { name: '审计记录' }).click()
      await expect(page.getByRole('heading', { name: '审计记录' })).toBeVisible()
      await nav.getByRole('link', { name: '全站邮件' }).click()
      await expect(page.getByRole('heading', { name: '全站邮件' })).toBeVisible()
    })
    await checkPaymentHistory(browser, api)
  } finally {
    await browser.close()
  }
}

main().catch((error) => {
  const blocked = /spawn EPERM/.test(error.message)
  report.push({ case: 'Browser setup', result: blocked ? 'BLOCKED' : 'FAIL', error: blocked ? 'spawn EPERM' : error.name })
  console.log(blocked ? 'Browser launch blocked by the current session (spawn EPERM).' : `Browser run failed (${error.name}).`)
  process.exitCode = 1
}).finally(() => {
  if (!evidenceActive) return
  try {
    const file = path.join(output, 'browser.json')
    fs.writeFileSync(file, JSON.stringify(report, null, 2) + '\n')
    console.log(`Evidence saved: ${path.relative(root, file)}`)
  } finally {
    execFileSync('python', [resultTool, 'finish', resultKey, batch])
  }
})
