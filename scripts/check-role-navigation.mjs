import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
const require = createRequire(import.meta.url)
const { chromium } = require('../.local/browser-tools/node_modules/playwright')
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const origin = process.argv[2] || 'http://127.0.0.1:15173'
const destinations = { OWNER: '/owner', EMPLOYEE: '/employee', ADMIN: '/admin' }
let checks = 0
try {
  for (const width of [390, 1440]) for (const role of ['OWNER', 'EMPLOYEE', 'ADMIN', 'READER', null]) {
    const context = await browser.newContext({ viewport: { width, height: 960 } })
    let identity = role
    const shop = { id: 1, slug: 'preview', name: '测试店铺', setupComplete: true, merchantState: 'APPROVED', published: true }
    await context.route('**/api/v1/**', async route => {
      const path = new URL(route.request().url()).pathname.replace('/api/v1', '')
      let body
      if (path === '/auth/me') { await new Promise(r => setTimeout(r, 100)); body = identity ? { role: identity, username: 'role-check', shopId: 1, employeeId: 1, readerId: 1 } : null }
      else if (path === '/owner/shop') body = shop
      else if (path === '/owner/overview') body = { shop, setup: { hasActiveService: true, hasBookableEmployee: true }, today: [] }
      else if (path === '/auth/logout') { identity = null; body = {} }
      else if (path === '/auth/csrf') body = { token: 'test', headerName: 'X-CSRF-TOKEN' }
      else { await route.fulfill({ status: 503, json: { message: '测试中未提供该接口' } }); return }
      await route.fulfill({ json: body })
    })
    const page = await context.newPage()
    await page.addInitScript(() => { sessionStorage.setItem('youyue.home-entered', 'yes'); window.campusFlashed = false; new MutationObserver(() => { if (document.querySelector('.home-portal')) window.campusFlashed = true }).observe(document, { childList: true, subtree: true }) })
    await page.goto(origin + '/')
    if (destinations[role]) {
      await page.waitForURL(url => url.pathname === destinations[role])
      await page.locator('.site-header').waitFor()
      assert.equal(await page.locator('.home-portal, .campus-nav, .mobile-bottom-nav').count(), 0)
      assert.equal(await page.evaluate(() => window.campusFlashed), false)
      for (const path of ['/welcome', '/reader', '/reader/study', '/reader/messages', '/reader/groups/test', '/queue/test']) {
        await page.goto(origin + path)
        await page.waitForURL(url => url.pathname === destinations[role])
      }
      await page.goto(origin + '/s/preview')
      await page.locator('.site-header').waitFor()
      assert.equal(new URL(page.url()).pathname, '/s/preview')
      assert.equal(await page.locator('.campus-nav, .mobile-bottom-nav').count(), 0)
      assert.equal(await page.locator('.brand').getAttribute('href'), destinations[role])
      await page.locator('.brand').evaluate(link => link.click())
      await page.waitForURL(url => url.pathname === destinations[role])
      await page.goto(origin + '/reader/login?next=/reader/study')
      await page.getByRole('heading', { name: '校园账号登录' }).waitFor()
      assert.equal(new URL(page.url()).pathname, '/reader/login')
      // Expired sessions must restore public navigation rather than retain a merchant identity.
      identity = null
      await page.goto(origin + '/')
      await page.locator('.home-portal').first().waitFor()
    } else {
      await page.locator('.home-portal').first().waitFor()
      assert.equal(await page.locator('.home-portal').count(), 4)
      assert.equal(await page.locator('.mobile-bottom-nav').count(), 1)
    }
    checks++
    await context.close()
  }
  console.log(`PASS ${checks} role/viewport cases: redirect before render, private campus routes, public preview, brand return, account switch, expired session.`)
} finally { await browser.close() }
