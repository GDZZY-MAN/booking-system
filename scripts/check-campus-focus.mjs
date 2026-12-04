// Run on a dedicated test instance. Creates synthetic readers, one venue and a group reservation.
import assert from 'node:assert/strict'
import { mkdir } from 'node:fs/promises'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'

const require = createRequire(import.meta.url)
const { chromium } = require(process.env.BOOKING_PLAYWRIGHT_PATH || '../.local/browser-tools/node_modules/playwright')
const origin = process.argv[2]?.replace(/\/$/, '')
assert(origin, 'Provide a dedicated test origin')
assert(process.env.STUDY_TEST_ADMIN && process.env.STUDY_TEST_PASSWORD, 'Provide test administrator credentials')
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const contexts = [], pagesToInspect = [], errors = [], removedRequests = []
const screenshotRoot = '.local/campus-focus'
await mkdir(screenshotRoot, { recursive: true })

async function call(context, path, method = 'GET', data) {
  const headers = {}
  if (method !== 'GET') {
    const csrf = await (await context.request.get(origin + '/api/v1/auth/csrf')).json()
    headers[csrf.headerName] = csrf.token
  }
  const response = await context.request.fetch(origin + '/api/v1' + path, { method, data, headers })
  const body = await response.text()
  assert(response.ok(), `${path} ${response.status()} ${body}`)
  return body.trim() ? JSON.parse(body) : undefined
}

async function newContext(viewport) {
  const context = await browser.newContext({ viewport })
  contexts.push(context)
  await context.addInitScript(() => sessionStorage.setItem('youyue.home-entered', 'yes'))
  return context
}

async function pageFor(context) {
  const page = await context.newPage()
  pagesToInspect.push(page)
  page.on('pageerror', issue => errors.push(issue.message))
  page.on('request', request => {
    if (/\/api\/v1\/(?:owner|employee|reader\/(?:service-|queues)|public\/(?:campus\/services|queue))/.test(request.url())) {
      removedRequests.push(request.url())
    }
  })
  return page
}

async function fits(page, label) {
  assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `${label} overflows`)
}

async function clickCommand(page, path, label) {
  const [response] = await Promise.all([
    page.waitForResponse(response => response.url().endsWith('/api/v1' + path) && response.request().method() === 'POST'),
    page.getByRole('button', { name: label, exact: true }).click(),
  ])
  assert(response.ok(), `${path} ${response.status()} ${await response.text()}`)
}

try {
  const visitor = await newContext({ width: 1440, height: 1000 })
  const home = await pageFor(visitor)
  await home.goto(origin + '/')
  await home.locator('.home-portals').waitFor()
  assert.equal(await home.locator('.home-portal').count(), 3)
  assert.deepEqual(await home.locator('.home-portal h2').allTextContents(), ['找座位', '学习组队', '我的安排'])
  assert.equal(await home.getByText(/商家|约服务/).count(), 0)
  await fits(home, 'desktop home')
  await home.screenshot({ path: screenshotRoot + '/home-desktop.png', fullPage: true })
  for (const [id, name] of [
    ['purple', '原版深紫'], ['terra', '陶橙'], ['indigo', '靛蓝'], ['butter', '黄油黄＋石墨灰'],
    ['warm-purple', '暖白紫'], ['night-purple', '夜景紫'],
  ]) {
    await home.locator('.appearance-picker > summary').click()
    await home.getByRole('group', { name: '选择主题配色' }).getByRole('button', { name, exact: true }).click()
    assert.equal(await home.evaluate(() => document.documentElement.dataset.theme), id)
    await fits(home, `home theme ${id}`)
  }
  await home.locator('.appearance-picker > summary').click()
  await home.getByRole('group', { name: '选择主题配色' }).getByRole('button', { name: '原版深紫', exact: true }).click()
  await fits(home, 'home default theme')
  for (const width of [320, 390, 430]) {
    await home.setViewportSize({ width, height: 844 })
    await home.locator('.mobile-home').waitFor()
    assert.equal(await home.locator('.mobile-bottom-nav a').count(), 4)
    await fits(home, `${width}px home`)
  }
  await home.screenshot({ path: screenshotRoot + '/home-mobile.png', fullPage: true })
  for (const route of ['/services', '/owner', '/employee', '/register', '/s/retired']) {
    await home.goto(origin + route)
    await home.getByRole('heading', { name: '页面找不到了' }).waitFor()
  }

  const admin = await newContext({ width: 1440, height: 1000 })
  await call(admin, '/auth/admin/login', 'POST', { username: process.env.STUDY_TEST_ADMIN, password: process.env.STUDY_TEST_PASSWORD })
  const suffix = randomUUID().slice(0, 8)
  const venue = await call(admin, '/admin/venues', 'POST', { name: '协同学习验证空间', slug: 'campus-qa-' + suffix })
  for (let column = 1; column <= 6; column++) {
    await call(admin, `/admin/venues/${venue.id}/seats`, 'POST', {
      label: 'A' + column, area: '学习区', active: true, nearWindow: true, powerOutlet: true,
      floor: 1, mapRow: 1, mapColumn: column,
    })
  }
  await call(admin, `/admin/venues/${venue.id}/discovery`, 'PUT', {
    spaceType: 'STUDY', quietLevel: 'QUIET', address: '模拟教学楼一楼', rules: '使用模拟数据进行测试。',
  })
  await call(admin, `/admin/venues/${venue.id}`, 'PUT', { published: true, openMinute: 480, closeMinute: 1320, slotMinutes: 60 })
  const adminPage = await pageFor(admin)
  await adminPage.goto(origin + '/admin')
  await adminPage.getByRole('heading', { name: '今日运营', exact: true }).waitFor()
  assert.equal(await adminPage.getByText(/商家|服务预约/).count(), 0)
  await adminPage.getByRole('link', { name: '账号管理', exact: true }).click()
  await adminPage.getByRole('heading', { name: '账号管理', exact: true }).last().waitFor()
  assert.equal(await adminPage.locator('select option').filter({ hasText: /商家|员工/ }).count(), 0)

  const beijingDate = new Date(new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Shanghai' }) + 'T00:00:00Z')
  beijingDate.setUTCDate(beijingDate.getUTCDate() - (beijingDate.getUTCDay() + 6) % 7)
  const week = beijingDate.toISOString().slice(0, 10)
  const readers = [], pages = []
  for (let index = 0; index < 3; index++) {
    const context = await newContext(index === 1 ? { width: 390, height: 844 } : { width: 1366, height: 1000 })
    await call(context, '/auth/reader/register', 'POST', { username: `campus-${suffix}-${index}`, password: 'Campus-test42' })
    await call(context, '/reader/study/profile', 'PUT', {
      nickname: '验证同学' + index, goals: ['共同复习'], venueSlugs: [venue.slug], discoverable: false,
      weekStart: week, dayStart: 480, dayEnd: 1320,
      busy: [{ weekday: 1, startMinute: 480, endMinute: 540, kind: 'COURSE', label: '模拟课程' }],
    })
    readers.push(context)
    pages.push(await pageFor(context))
  }
  const [owner, second, third] = readers
  const [a, b, c] = pages
  await a.goto(origin + '/reader/study')
  await a.getByRole('heading', { name: '学习组队', exact: true }).waitFor()
  assert.equal(await a.locator('.study-entry-cards h2').first().textContent(), '和朋友约时间')
  await a.getByRole('button', { name: '邀请朋友约时间', exact: true }).click()
  await a.getByLabel('小组名称', { exact: true }).fill('三人共同复习')
  await a.getByLabel('活动目标', { exact: true }).fill('共同复习')
  await a.getByRole('button', { name: '创建小组并邀请朋友', exact: true }).click()
  await a.waitForURL(/\/reader\/groups\//)
  const groupUrl = a.url(), id = new URL(groupUrl).pathname.split('/').pop()
  let group = await call(owner, '/reader/groups/' + id)
  for (const context of [second, third]) {
    await call(context, '/reader/groups/join/' + group.joinToken, 'POST')
    const profile = await call(context, '/reader/study/profile')
    group = await call(owner, `/reader/groups/${id}/approve`, 'POST', { publicId: profile.publicId, accept: true })
  }
  const plans = await call(owner, `/reader/groups/${id}/plans`)
  const plan = plans.find(item => item.slug === venue.slug)
  assert(plan, 'Expected common free time with three available seats')
  await call(owner, `/reader/groups/${id}/activity/propose`, 'POST', { version: group.activity.version, startsAt: plan.startsAt })
  await a.reload()
  await clickCommand(a, `/reader/groups/${id}/activity/confirm`, '这个时间方便，确认参加')
  for (const page of [b, c]) {
    await page.goto(groupUrl)
    await clickCommand(page, `/reader/groups/${id}/activity/confirm`, '这个时间方便，确认参加')
  }
  await a.reload()
  await a.getByRole('button', { name: '查找这个时间的座位方案', exact: true }).click()
  await a.getByRole('button', { name: '选择座位方案，请全员确认', exact: true }).first().click()
  for (const page of [a, b, c]) {
    await page.reload()
    await clickCommand(page, `/reader/groups/${id}/confirm`, '我同意此时间与座位，确认预约')
  }
  group = await call(owner, '/reader/groups/' + id)
  assert.equal(group.state, 'BOOKED')
  for (const context of readers) {
    const reservations = await call(context, '/reader/reservations')
    assert.equal(reservations.filter(row => row.groupId === id && row.status === 'RESERVED').length, 1)
  }
  await b.reload()
  await b.getByRole('heading', { name: '三人共同复习', exact: true }).waitFor()
  await fits(b, 'mobile group')
  await b.evaluate(() => scrollTo(0, 0))
  await b.screenshot({ path: screenshotRoot + '/group-mobile.png', fullPage: true })
  await b.goto(origin + '/reader')
  await b.getByRole('button', { name: '本周', exact: true }).click()
  await b.getByRole('heading', { name: '三人共同复习', exact: true }).last().waitFor()
  assert.equal(await b.getByRole('group', { name: '安排类型' }).getByText('服务预约').count(), 0)
  await fits(b, 'mobile agenda')
  await b.screenshot({ path: screenshotRoot + '/agenda-mobile.png', fullPage: true })
  const ownReservation = (await call(second, '/reader/reservations'))[0]
  await clickCommand(b, `/reader/reservations/${ownReservation.id}/cancel`, '取消我的座位')
  assert.equal((await call(second, '/reader/reservations'))[0].status, 'CANCELLED')
  assert.equal((await call(owner, '/reader/reservations'))[0].status, 'RESERVED')
  await b.goto(origin + '/reader/messages')
  await b.getByRole('heading', { name: /^消息与聊天/ }).waitFor()
  assert.deepEqual(errors, [])
  assert.deepEqual(removedRequests, [])
  console.log('PASS: campus navigation, retired routes, admin, three-person time consent, atomic seat booking, agenda, individual cancellation and messages; desktop and mobile fit.')
} catch (issue) {
  for (const [index, page] of pagesToInspect.entries()) {
    await page.screenshot({ path: `${screenshotRoot}/failure-${index}.png`, fullPage: true }).catch(() => {})
  }
  throw issue
} finally {
  for (const context of contexts) await context.close()
  await browser.close()
}
