import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
const require = createRequire(import.meta.url)
const { chromium } = require(process.env.BOOKING_PLAYWRIGHT_PATH || '../.local/browser-tools/node_modules/playwright')
const origin = (process.argv[2] || 'http://127.0.0.1:15173').replace(/\/$/, '')
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const contexts = []
const errors = []
async function context(options = {}) {
  const ctx = await browser.newContext(options)
  contexts.push(ctx)
  const page = await ctx.newPage()
  page.on('pageerror', e => errors.push(e.message))
  return page
}
const at = (page, path) => page.waitForURL(url => url.pathname === path)
const clearFog = page => page.locator('.cloud-transition').waitFor({ state: 'detached' })
const homepage = async page => {
  await page.goto(origin + '/')
  if (new URL(page.url()).pathname === '/welcome') await page.getByRole('link', { name: '直接进入', exact: false }).click()
  await at(page, '/')
  await page.locator('.home-portal').first().waitFor()
}
try {
  const page = await context({ viewport: { width: 1440, height: 1000 } })
  await page.goto(origin + '/')
  await at(page, '/welcome')
  assert.equal(await page.locator('.mobile-bottom-nav').count(), 0)
  await page.getByRole('link', { name: '进入首页', exact: true }).click()
  await page.locator('.cloud-transition').waitFor()
  await at(page, '/')
  await clearFog(page)
  assert.equal(await page.locator('.home-portal').count(), 4)
  assert.equal(await page.evaluate(() => sessionStorage.getItem('youyue.home-entered')), 'yes')
  await page.reload()
  await at(page, '/')

  // Real public pages and protected login return destinations; no bookings are submitted.
  for (const destination of ['/libraries', '/services', '/reader/study', '/reader']) {
    await page.locator('.home-portal[href="' + destination + '"]').click()
    await page.waitForURL(url => url.pathname === destination || url.pathname === '/reader/login')
    await clearFog(page)
    if (new URL(page.url()).pathname === '/reader/login') assert.equal(new URL(page.url()).searchParams.get('next') || '/reader', destination)
    await page.getByRole('link', { name: '时宜首页', exact: true }).click()
    await at(page, '/')
    assert.equal(await page.locator('.cloud-transition').count(), 0)
  }
  await page.locator('.home-portal[href="/libraries"]').click()
  await at(page, '/libraries')
  await clearFog(page)
  await page.goBack()
  await at(page, '/')
  await page.locator('.header-account .action-menu.desktop-only:not(.appearance-picker) summary').click()
  await page.getByRole('link', { name: '重看介绍', exact: true }).click()
  await at(page, '/welcome')
  await page.getByRole('link', { name: '直接进入', exact: false }).click()
  await at(page, '/')
  assert.equal(await page.locator('.cloud-transition').count(), 0)

  // A guard rejecting an already closing transition must reveal the unchanged source page.
  await page.evaluate(() => {
    const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router
    window.removeHomeCheckGuard = router.beforeResolve(to => to.path === '/libraries' ? false : undefined)
  })
  await page.locator('.home-portal[href="/libraries"]').click()
  await page.locator('.cloud-transition').waitFor()
  await clearFog(page)
  assert.equal(new URL(page.url()).pathname, '/')
  await page.evaluate(() => window.removeHomeCheckGuard())

  // Navigation errors clean up the cover as well; this guard performs no network writes.
  await page.evaluate(() => {
    const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router
    window.removeHomeCheckGuard = router.beforeResolve(to => {
      if (to.path === '/libraries') throw new Error('home navigation check: expected failure')
    })
  })
  await page.locator('.home-portal[href="/libraries"]').click()
  await page.locator('.cloud-transition').waitFor()
  await clearFog(page)
  assert.equal(new URL(page.url()).pathname, '/')
  await page.evaluate(() => window.removeHomeCheckGuard())

  for (const width of [320, 360, 390, 430]) {
    await page.setViewportSize({ width, height: 844 })
    const layout = await page.evaluate(() => {
      const nav = document.querySelector('.mobile-bottom-nav')
      return {
        overflow: document.documentElement.scrollWidth > innerWidth,
        fixed: getComputedStyle(nav).position,
        count: nav.querySelectorAll('a').length,
        rows: new Set([...nav.querySelectorAll('a')].map(el => Math.round(el.getBoundingClientRect().top))).size,
        bottom: Math.round(nav.getBoundingClientRect().bottom),
      }
    })
    assert.equal(layout.overflow, false)
    assert.equal(layout.fixed, 'fixed')
    assert.equal(layout.count, 5)
    assert.equal(layout.rows, 1)
    assert.equal(layout.bottom, 844)
    await page.evaluate(() => scrollTo(0, document.body.scrollHeight))
    const footer = await page.locator('.home-footer').boundingBox()
    const nav = await page.locator('.mobile-bottom-nav').boundingBox()
    assert(footer.y + footer.height <= nav.y + 1, 'The bottom bar must not cover the last content')
  }
  await page.getByRole('navigation', { name: '手机主导航' }).getByRole('link', { name: '约服务', exact: true }).click()
  await at(page, '/services')
  assert.equal(await page.locator('.cloud-transition').count(), 0)
  await page.getByRole('navigation', { name: '手机主导航' }).getByRole('link', { name: '首页', exact: true }).click()
  await at(page, '/')
  await page.setViewportSize({ width: 390, height: 844 })
  await page.locator('.home-content h1, .home-content h2, .home-content p, .home-portal-action').evaluateAll(elements => {
    elements.forEach(el => { el.style.fontSize = (parseFloat(getComputedStyle(el).fontSize) * 1.3) + 'px' })
  })
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false)
  await page.locator('.home-content [style]').evaluateAll(elements => elements.forEach(el => el.style.removeProperty('font-size')))
  await page.evaluate(() => {
    document.querySelector('.home-portal[href="/libraries"]').click()
    document.querySelector('.home-portal[href="/services"]').click()
  })
  await at(page, '/services')
  await clearFog(page)
  await page.getByRole('navigation', { name: '手机主导航' }).getByRole('link', { name: '首页', exact: true }).click()
  await at(page, '/')
  await page.setViewportSize({ width: 844, height: 390 })
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false)

  // Deep links are not gated by the introduction in a fresh tab.
  const deep = await context()
  await deep.goto(origin + '/reader/study?view=friends')
  await deep.waitForURL(url => url.pathname === '/reader/study' || url.pathname === '/reader/login')
  if (new URL(deep.url()).pathname === '/reader/login') assert.equal(new URL(deep.url()).searchParams.get('next'), '/reader/study?view=friends')
  await deep.goto(origin + '/queue/00000000-0000-0000-0000-000000000000')
  await deep.locator('#main').waitFor()
  assert(!deep.url().includes('/welcome'))

  const quiet = await context({ reducedMotion: 'reduce' })
  await quiet.goto(origin + '/')
  await at(quiet, '/welcome')
  await quiet.getByRole('link', { name: '进入首页', exact: true }).click()
  await at(quiet, '/')
  assert.equal(await quiet.locator('.cloud-transition').count(), 0)
  await quiet.locator('.home-portal[href="/services"]').click()
  await at(quiet, '/services')
  assert.equal(await quiet.locator('.cloud-transition').count(), 0)

  const noStorage = await browser.newContext()
  contexts.push(noStorage)
  await noStorage.addInitScript(() => Object.defineProperty(window, 'sessionStorage', { get() { throw new Error('disabled storage') } }))
  const fallback = await noStorage.newPage()
  await fallback.goto(origin + '/')
  await at(fallback, '/welcome')
  await fallback.getByRole('link', { name: '直接进入', exact: false }).click()
  await at(fallback, '/')
  assert.equal(await fallback.locator('.home-portal').count(), 4)
  assert.deepEqual(errors, [])
  console.log('PASS: welcome/history, four entries, login return, guard cancellation/error, rapid clicks, five fixed tabs, mobile widths/landscape/large text, deep links, reduced motion, disabled storage.')
} finally {
  await Promise.all(contexts.map(ctx => ctx.close()))
  await browser.close()
}
