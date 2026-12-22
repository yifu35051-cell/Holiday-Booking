import { test, expect, type Page } from '@playwright/test'

async function customer(page: Page) {
  await page.route('**/api/v1/**', async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname
    if (path.endsWith('/auth/me'))
      return route.fulfill({
        json: {
          data: {
            id: '12',
            email: 'guest@holiday.test',
            displayName: 'Casey',
            role: 'CUSTOMER',
          },
        },
      })
    if (path.endsWith('/auth/csrf'))
      return route.fulfill({ json: { data: { headerName: 'X-CSRF-TOKEN', token: 'fixture' } } })
    if (path.endsWith('/mail/unread-count')) return route.fulfill({ json: { data: { count: 0 } } })
    return route.fulfill({ status: 404, json: { code: 'NOT_FOUND' } })
  })
}

for (const width of [1366, 390]) {
  test('inventory respects dates and selected types at width ' + width, async ({ page }) => {
    await page.setViewportSize({ width, height: 844 })
    await customer(page)
    const types = ['庭院大床房', '景观套房'].map((name, i) => ({
      id: String(i + 1),
      name,
      capacity: 2,
      active: true,
      basePrice: '680.00',
      description: '客房',
    }))
    await page.route('**/api/v1/room-types', (r) => r.fulfill({ json: { data: types } }))
    let selected = ''
    await page.route('**/api/v1/availability?*', (r) => {
      const params = new URL(r.request().url()).searchParams
      selected = params.get('roomTypeId') ?? ''
      expect(params.get('includeUnavailable')).toBe('true')
      return r.fulfill({
        json: {
          data: types.map((roomType, i) => ({
            roomType,
            availableRooms: i,
            totalPerRoom: '1360.00',
            nights: 2,
          })),
        },
      })
    })
    await page.goto('/customer/explore')
    const room = page.locator('.selection-row select')
    const search = page.getByRole('button', { name: '查询可用客房' })
    const quote = page.getByRole('button', { name: /获取本次报价/ })
    await search.click()
    await expect(page.locator('.inventory')).toHaveCount(2)
    await page.getByRole('button', { name: /调整入住安排/ }).click()
    await expect(page.locator('.room-card')).toHaveCount(1)
    await expect(quote).toBeDisabled()
    await expect(page.getByRole('button', { name: /继续预订/ })).toHaveCount(0)
    await room.selectOption('1')
    await search.click()
    await expect(page.locator('.inventory')).toContainText('剩余 0 间')
    expect(selected).toBe('1')
    await expect(page.locator('.room-card')).toHaveCount(1)
    await expect(quote).toBeDisabled()
    await room.selectOption('2')
    await expect(page.locator('.inventory')).toHaveCount(0)
    await search.click()
    await expect(page.locator('.inventory')).toContainText('剩余 1 间')
    await expect(quote).toBeEnabled()
    await expect(page.getByRole('button', { name: /继续预订/ })).toBeEnabled()
    await page.getByRole('button', { name: /添加其他房型/ }).click()
    await room.last().selectOption('2')
    await search.click()
    await expect(page.locator('.inventory')).toContainText('余量不足')
    await expect(quote).toBeDisabled()
    await room.last().selectOption('1')
    await search.click()
    await expect(page.locator('.inventory')).toHaveCount(2)
    expect(selected).toBe('2,1')
    await page.getByRole('button', { name: '查看全部房型' }).click()
    await expect(room).toHaveValue('')
    await expect(page.locator('.inventory')).toHaveCount(0)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      width,
    )
  })
  test('wallet prompts only when necessary at width ' + width, async ({ page }) => {
    await page.setViewportSize({ width, height: 844 })
    await customer(page)
    const wallet = {
      configured: false,
      balance: '0.00',
      currency: 'CNY',
      attemptsRemaining: 5,
      lockedUntil: null,
    }
    const attempt = {
      id: '99',
      status: 'PENDING',
      method: 'Wechat',
      provider: 'WIREMOCK',
      outTradeNo: 'TEST-99',
    }
    const payment = {
      id: '100',
      provider: 'WIREMOCK',
      currency: 'CNY',
      amount: '1360.00',
      status: 'PENDING',
      expiresAt: new Date(Date.now() + 900000).toISOString(),
      attempts: [] as (typeof attempt)[],
    }
    let starts = 0
    await page.route('**/api/v1/sandbox/wallet**', (r) => {
      const path = new URL(r.request().url()).pathname
      if (path.endsWith('/setup')) wallet.configured = true
      if (path.endsWith('/credits')) wallet.balance = r.request().postDataJSON().amount
      return r.fulfill({ json: { data: wallet } })
    })
    await page.route('**/api/v1/payment-orders/100**', (r) => {
      if (r.request().url().endsWith('/attempts')) {
        starts++
        expect(r.request().postDataJSON().method).toBe('Wechat')
        payment.attempts = [attempt]
      }
      return r.fulfill({ json: { data: payment } })
    })
    await page.route('**/api/v1/sandbox/payment-attempts/99/authorize', (r) => {
      if (wallet.attemptsRemaining === 5) {
        wallet.attemptsRemaining--
        return r.fulfill({ status: 409, json: { code: 'INVALID_PIN', message: '支付密码不正确' } })
      }
      wallet.balance = '8640.00'
      payment.status = attempt.status = 'SUCCEEDED'
      return r.fulfill({ json: { data: payment } })
    })
    await page.goto('/customer/payments/100?booking=3')
    const button = (name: string | RegExp) => page.getByRole('button', { name })
    await page.getByRole('radio', { name: /微信支付/ }).check()
    await expect(page.locator('.wallet-panel')).toHaveCount(0)
    await expect(page.getByText(/沙箱/)).toHaveCount(0)
    await button('设置支付密码').click()
    await page.getByLabel('当前账号登录密码').fill('test-pass-1234')
    await page.getByLabel('新的6位数字支付密码').fill('735190')
    await page.getByLabel('再次输入支付密码').fill('735190')
    await button('保存支付密码').click()
    await button('去充值').click()
    await expect(page.getByLabel('充值额度')).toHaveValue('10000.00')
    await page.getByLabel('支付密码', { exact: true }).fill('735190')
    await button('确认模拟充值').click()
    await expect(button(/确认支付/)).toBeVisible()
    expect(starts).toBe(0)
    await button(/确认支付/).click()
    const pin = page.locator('.pin-box input')
    await pin.fill('735191')
    await button(/授权扣款/).click()
    await expect(page.getByRole('dialog')).toContainText('剩余 4 次')
    await expect(pin).toHaveValue('')
    await pin.fill('735190')
    await button(/授权扣款/).click()
    await expect(page.getByRole('heading', { name: /支付成功/ })).toBeVisible()
    await expect(page.locator('.checkout-summary')).toContainText('8,640')
    await expect(page.getByRole('link', { name: '查看预订详情' })).toHaveAttribute(
      'href',
      '/customer/bookings/3',
    )
    expect(starts).toBe(1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      width,
    )
  })
}
