// Runs only against a dedicated test instance. Creates synthetic users and a venue.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
const require = createRequire(import.meta.url)
const { chromium } = require(process.env.BOOKING_PLAYWRIGHT_PATH || '../.local/browser-tools/node_modules/playwright')
const origin = process.argv[2]
if (!origin || !process.env.STUDY_TEST_ADMIN || !process.env.STUDY_TEST_PASSWORD) throw new Error('Dedicated origin and STUDY_TEST_ADMIN/PASSWORD are required')
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const contexts = [], errors = []
async function call(context, path, method = 'GET', data) {
  let headers = {}
  if(method !== 'GET') { const csrf = await (await context.request.get(origin+'/api/v1/auth/csrf')).json(); headers[csrf.headerName]=csrf.token }
  const response = await context.request.fetch(origin+'/api/v1'+path,{method,data,headers})
  assert(response.ok(), path+' '+response.status()+' '+await response.text())
  return response.status()===204 || !response.headers()['content-type']?.includes('json') ? null : response.json()
}
try {
  const admin = await browser.newContext(); contexts.push(admin)
  await call(admin,'/auth/admin/login','POST',{username:process.env.STUDY_TEST_ADMIN,password:process.env.STUDY_TEST_PASSWORD})
  const suffix=randomUUID().slice(0,8), slug='study-qa-'+suffix
  const venue = await call(admin,'/admin/venues','POST',{name:'协同预约验证空间',slug})
  for(let i=1;i<=6;i++) await call(admin,`/admin/venues/${venue.id}/seats`,'POST',{label:'Q'+i,area:'学习区',nearWindow:true,powerOutlet:true,active:true,floor:1,mapRow:1,mapColumn:i})
  await call(admin,`/admin/venues/${venue.id}`,'PUT',{published:true,openMinute:480,closeMinute:1320,slotMinutes:60})
  const pages=[]
  if(process.env.STUDY_TEST_OCR === '1') {
    const fixture=await admin.newPage()
    await fixture.setContent(`<html><body style="margin:0;width:700px;height:400px;font-family:'Microsoft YaHei',sans-serif;background:white"><div style="height:40px;display:grid;grid-template-columns:repeat(7,100px)">${['周一','周二','周三','周四','周五','周六','周日'].map(d=>`<div style="text-align:center;padding:8px">${d}</div>`).join('')}</div><div style="height:360px;background-image:linear-gradient(#ccc 1px,transparent 1px),linear-gradient(90deg,#ccc 1px,transparent 1px);background-size:100px 60px;position:relative"><div style="position:absolute;left:4px;top:4px;width:92px;height:112px;border-radius:4px;background:#c6e5d4;text-align:center;padding-top:10px;box-sizing:border-box;font-size:19px">高等数学<br/>第一教学楼</div><div style="position:absolute;left:204px;top:124px;width:92px;height:52px;background:#efd9ba;text-align:center;padding-top:10px;box-sizing:border-box;font-size:19px">大学英语</div></div></body></html>`)
    await fixture.evaluate(()=>{const course=document.createElement('div');course.textContent='计算机';course.style.cssText='position:absolute;left:304px;top:284px;width:92px;height:52px;background:#eee;text-align:center;padding-top:10px;box-sizing:border-box;font-size:19px';document.body.appendChild(course)})
    await fixture.setViewportSize({width:700,height:400});await fixture.screenshot({path:'.local/study-timetable.png'});await fixture.close()
  }
  for(let i=0;i<3;i++) {
    const context=await browser.newContext({viewport:i===1?{width:390,height:844}:{width:1366,height:1000}}); contexts.push(context)
    const page=await context.newPage();pages.push(page);page.on('pageerror',e=>errors.push(e.message))
    await call(context,'/auth/reader/register','POST',{username:`study-ui-${suffix}-${i}`,password:'Browser-test42'})
    await page.goto(origin+'/reader/study?view=profile')
    await page.getByLabel('公开昵称').fill('学习同学'+i)
    await page.getByLabel('学习目标（逗号分隔，最多10个）').fill('六级')
    await page.getByLabel('自愿参与全平台搭子匹配').check()
    if(i===0 && process.env.STUDY_TEST_OCR==='1') {
      await page.getByText('从课表截图识别课程',{exact:true}).click()
      await page.getByLabel('上传所选周截图',{exact:true}).setInputFiles('.local/study-timetable.png')
      await page.getByRole('heading',{name:'整理后的课程',exact:true}).waitFor({timeout:65000})
      await page.getByText('高级校正：每节课时间',{exact:true}).click()
      await page.getByLabel('逐节上课时间（每行一节）',{exact:true}).fill('08:00-08:45\n08:55-09:40\n10:00-10:45\n10:55-11:40\n14:00-14:45\n14:55-15:40')
      await page.getByRole('button',{name:'按补充时间重新整理'}).click()
      while(await page.locator('.draft-card.uncertain').count()) { await page.locator('.draft-card.uncertain').first().click();await page.getByRole('button',{name:'确认这门课程',exact:true}).click() }
      const math=page.locator('.draft-card').filter({hasText:'高等数学'});assert.equal(await math.count(),1);assert((await math.innerText()).includes('08:00–09:40'))
      assert.equal(await page.locator('.draft-card').filter({hasText:'计算机'}).count(),1)
      await page.getByRole('button',{name:/应用 .* 门课程到所选周课表/}).click()
      assert(await page.locator('.course-card').count()>=3)
    }
    await page.getByLabel('我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动').check()
    await page.getByRole('button',{name:'保存课表与可用时间'}).click()
    await page.getByRole('status').filter({hasText:'已保存'}).waitFor()
    assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'study page overflows')
  }
  const [a,b,c]=pages
  await a.getByRole('button',{name:'找新搭子',exact:true}).click()
  await a.getByRole('button',{name:'查找学习搭子',exact:true}).click()
  await a.getByRole('heading',{name:'学习同学1'}).waitFor()
  await a.locator('article').filter({has:a.getByRole('heading',{name:'学习同学1'})}).getByRole('button',{name:'发送搭子邀请'}).click()
  await a.waitForURL(/reader\/messages\?chat=/)
  const chat=new URL(a.url()).searchParams.get('chat')
  await b.goto(origin+'/reader/messages?chat='+chat)
  await b.getByRole('button',{name:'接受邀请',exact:true}).click()
  await b.getByRole('textbox',{name:'聊天消息',exact:true}).fill('一起复习六级')
  await b.getByRole('button',{name:'发送',exact:true}).click()
  await a.reload();await a.getByText('一起复习六级',{exact:true}).waitFor()
  await a.getByRole('link',{name:'邀请一起约时间'}).click()
  await a.getByRole('button',{name:'邀请聊天搭子组队'}).click()
  await a.waitForURL(/reader\/groups\//)
  const groupUrl=a.url(), groupId=groupUrl.split('/').pop()
  let group=await call(contexts[1],'/reader/groups/'+groupId)
  const newcomer = await browser.newContext(); contexts.push(newcomer)
  const loginPage = await newcomer.newPage(); await loginPage.goto(origin+'/reader/study?join='+group.joinToken)
  await loginPage.waitForURL(/reader\/login\?next=/)
  await loginPage.getByRole('link',{name:'没有校园账号？去注册'}).click()
  await loginPage.getByLabel('校园账号',{exact:true}).fill('study-new-'+suffix)
  await loginPage.getByLabel('密码',{exact:true}).fill('Browser-test42')
  await loginPage.getByRole('button',{name:'注册并登录',exact:true}).click()
  await loginPage.waitForURL(origin+'/reader/study?join='+group.joinToken)
  await loginPage.getByRole('heading',{name:'你收到了一份组队邀请'}).waitFor()
  await b.goto(groupUrl);await b.getByRole('button',{name:'同意邀请，申请加入'}).click()
  await a.reload();await a.locator('article').filter({hasText:'学习同学1'}).getByRole('button',{name:'同意加入',exact:true}).click()
  await c.goto(origin+'/reader/study?join='+group.joinToken)
  await c.getByRole('button',{name:'申请加入小组',exact:true}).click()
  await a.reload();await a.locator('article').filter({hasText:'学习同学2'}).getByRole('button',{name:'同意加入',exact:true}).click()
  group=await call(contexts[1],'/reader/groups/'+groupId)
  const suitable=(await call(contexts[1],'/reader/groups/'+groupId+'/plans'))[0]
  assert(suitable,'expected a slot within the group common availability')
  await a.getByRole('button',{name:'选择这段空档',exact:true}).first().click()
  await a.getByLabel('活动开始时间（北京时间）',{exact:true}).fill(new Date(Date.parse(suitable.startsAt)+8*3600000).toISOString().slice(0,16))
  await a.getByRole('button',{name:'提议时间，请全员确认',exact:true}).click()
  for(const page of [a,b,c]) {await page.reload();await page.getByRole('button',{name:'这个时间方便，确认参加',exact:true}).click()}
  await a.reload();await a.getByRole('button',{name:'查找这个时间的座位方案'}).click()
  await a.getByRole('button',{name:'选择座位方案，请全员确认'}).first().click()
  await a.getByRole('button',{name:'我同意此时间与座位，确认预约'}).click()
  await b.reload();await b.getByRole('button',{name:'我同意此时间与座位，确认预约'}).click()
  await c.reload();await c.getByRole('button',{name:'我同意此时间与座位，确认预约'}).click()
  await c.getByRole('heading',{name:'活动已约好，座位已预约',exact:true}).waitFor()
  await b.reload();assert(await b.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'group page overflows')
  await b.screenshot({path:'.local/study-group-mobile.png',fullPage:true})
  await a.reload();await a.screenshot({path:'.local/study-group-desktop.png',fullPage:true})
  await c.goto(origin+'/reader');await c.getByRole('button',{name:'取消我的座位',exact:true}).click()
  const first = await call(contexts[1],'/reader/reservations'), second = await call(contexts[2],'/reader/reservations'), third = await call(contexts[3],'/reader/reservations')
  assert.equal(first[0].status,'RESERVED');assert.equal(second[0].status,'RESERVED');assert.equal(third[0].status,'CANCELLED')
  await b.goto(origin+'/reader/study?view=profile');await b.getByRole('heading',{name:'我的学习资料',exact:true}).waitFor();await b.screenshot({path:'.local/study-mobile.png',fullPage:true})
  assert.deepEqual(errors,[])
  if(process.env.STUDY_TEST_OCR==='1') console.log('PASS: real local OCR recognized a synthetic Chinese timetable, mapped course blocks, and required user confirmation.')
  console.log('PASS: three readers saved timetables, matched, consented to chat, joined a group, confirmed seats, and cancelled individually; desktop/mobile have no overflow or JS errors.')
} finally { for(const context of contexts) await context.close();await browser.close() }
