// Browser regression using synthetic accounts only; every API call is intercepted.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdir } from 'node:fs/promises'
const require = createRequire(import.meta.url)
const { chromium } = require('../.local/browser-tools/node_modules/playwright')
const origin = process.argv[2] || 'http://127.0.0.1:15173'
await mkdir('output/account-delete', { recursive: true })
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const errors = []
try {
  for (const width of [1440, 390, 320]) {
    const context = await browser.newContext({ viewport: { width, height: 900 } })
    await context.addInitScript(() => sessionStorage.setItem('youyue.home-entered', 'yes'))
    let rows = [{ username: 'fixture-admin', role: 'ADMIN', enabled: true, shopName: '' },
      ...Array.from({ length: 19 }, (_, i) => ({ username: 'fixture-reader-' + String(i + 1).padStart(2, '0'), role: 'READER', enabled: true, shopName: '' }))]
    const calls = []
    let deletionMode = 'blocked', finishDeletion
    await context.route('**/api/v1/**', async route => {
      const request = route.request(), path = new URL(request.url()).pathname.slice(7)
      if (path === '/auth/me') return route.fulfill({ json: { username: 'fixture-admin', role: 'ADMIN', shopId: null, readerId: null, employeeId: null } })
      if (path === '/auth/csrf') return route.fulfill({ json: { headerName: 'X-CSRF-TOKEN', token: 'fixture' } })
      if (path === '/admin/accounts') return route.fulfill({ json: { items: rows, total: rows.length, page: 1, pageSize: 20 } })
      if (request.method() === 'DELETE') {
        calls.push({ path, body: request.postDataJSON() })
        if (deletionMode === 'blocked') return route.fulfill({ status: 409, json: { code: 'ACCOUNT_HAS_RECORDS', message: '账号有关联预约、课表或活动等记录，不能直接删除。可先停用账号，保留业务记录。' } })
        await new Promise(resolve => { finishDeletion = resolve })
        rows = rows.filter(row => row.username !== 'fixture-reader-10')
        return route.fulfill({ status: 204 })
      }
      if (path.includes('unread')) return route.fulfill({ json: { count: 0 } })
      return route.fulfill({ status: 404, json: { message: 'Unexpected mocked request: ' + request.method() + ' ' + path } })
    })
    const page = await context.newPage()
    page.on('pageerror', error => errors.push(error.message))
    await page.goto(origin + '/admin?tab=accounts')
    const selfRow = page.locator('.data-list > li').filter({ has: page.getByText('fixture-admin', { exact: true }) })
    await selfRow.waitFor()
    assert.equal(await selfRow.getByRole('button', { name: '删除账号', exact: true }).count(), 0)
    const row = page.locator('.data-list > li').filter({ has: page.getByText('fixture-reader-10', { exact: true }) })
    async function open() {
      await row.locator('summary').click()
      await row.getByRole('button', { name: '删除账号', exact: true }).click()
    }
    await open()
    const dialog = page.getByRole('dialog')
    await dialog.waitFor({ timeout: 3000 })
    const input = dialog.getByLabel('输入完整账号名称确认')
    assert.equal(await input.evaluate(el => document.activeElement === el), true)
    const bounds = await dialog.boundingBox()
    assert(bounds && bounds.y >= 0 && bounds.y + bounds.height <= 901, 'Confirmation must be within the viewport')
    assert.equal(calls.length, 0, 'Opening confirmation must not delete')
    const confirm = dialog.getByRole('button', { name: '确认删除账号', exact: true })
    await input.fill('incorrect-name'); assert(await confirm.isDisabled())
    await dialog.getByRole('button', { name: '取消', exact: true }).click()
    await dialog.waitFor({ state: 'hidden' }); assert.equal(calls.length, 0)
    await open(); assert.equal(await input.inputValue(), '')
    await page.keyboard.press('Escape'); await dialog.waitFor({ state: 'hidden' }); assert.equal(calls.length, 0)
    await open(); await input.fill('fixture-reader-10'); await confirm.click()
    await dialog.getByRole('alert').waitFor()
    assert.match(await dialog.getByRole('alert').innerText(), /不能直接删除/)
    assert.equal(await input.inputValue(), 'fixture-reader-10')
    assert.equal(await row.count(), 1)
    if (width === 1440 || width === 390) await page.screenshot({ path: `output/account-delete/dialog-${width}.png` })
    deletionMode = 'success'
    await confirm.click()
    await page.waitForFunction(() => document.querySelector('dialog button[type="submit"]')?.disabled)
    await page.keyboard.press('Escape')
    assert(await dialog.isVisible(), 'Pending deletion cannot be closed by Escape')
    assert.equal(calls.length, 2)
    finishDeletion()
    await dialog.waitFor({ state: 'hidden' })
    await page.getByRole('status').filter({ hasText: '账号“fixture-reader-10”已删除。' }).waitFor()
    assert.equal(await row.count(), 0)
    assert.equal(calls.length, 2)
    for (const call of calls) assert.deepEqual(call, { path: '/admin/accounts/READER/fixture-reader-10', body: { confirmation: 'fixture-reader-10' } })
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false)
    await context.close()
  }
  assert.deepEqual(errors, [])
  console.log('PASS: 20-account list; immediate visible confirmation and focus; exact username; cancel/Escape; inline refusal; pending protection; successful refresh; desktop and 390/320px mobile. No real accounts changed.')
} finally { await browser.close() }
