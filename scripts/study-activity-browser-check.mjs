// Run against a dedicated test instance: creates synthetic reader accounts and activities.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
const require=createRequire(import.meta.url)
const {chromium}=require(process.env.BOOKING_PLAYWRIGHT_PATH || '../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2]
if(!origin)throw new Error('Provide a dedicated test origin')
const browser=await chromium.launch({channel:'msedge',headless:true})
const contexts=[],errors=[]
async function call(context,path,method='GET',data) {
  const headers={}
  if(method!=='GET'){const csrf=await(await context.request.get(origin+'/api/v1/auth/csrf')).json();headers[csrf.headerName]=csrf.token}
  const r=await context.request.fetch(origin+'/api/v1'+path,{method,data,headers})
  assert(r.ok(),path+' '+r.status()+' '+await r.text())
  return r.status()===204 || !r.headers()['content-type']?.includes('json')?null:r.json()
}
try {
  const suffix=randomUUID().slice(0,8),pages=[]
  for(let i=0;i<2;i++){
    const context=await browser.newContext({viewport:i?{width:390,height:844}:{width:1366,height:1000}});contexts.push(context)
    await call(context,'/auth/reader/register','POST',{username:'activity-ui-'+suffix+'-'+i,password:'Activity-test42'})
    const page=await context.newPage();pages.push(page);page.on('pageerror',e=>errors.push(e.message))
    await page.goto(origin+'/reader/study')
    await page.getByRole('heading',{name:'约个搭子',exact:true}).waitFor()
    assert.equal(await page.getByLabel('公开昵称').count(),0,'homepage should not expose the timetable form')
    assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'homepage overflows')
  }
  const [a,b]=pages
  await a.getByRole('button',{name:'邀请朋友约时间',exact:true}).click()
  await a.getByLabel('小组名称',{exact:true}).fill('多人共同空闲验证')
  await a.getByLabel('活动目标',{exact:true}).fill('一起复习')
  await a.getByRole('button',{name:'创建小组并邀请朋友',exact:true}).click()
  await a.waitForURL(/reader\/groups\//)
  const groupUrl=a.url(),id=groupUrl.split('/').pop()
  let g=await call(contexts[0],'/reader/groups/'+id)
  assert.equal(g.members[0].timetableReady,false)
  await b.goto(origin+'/reader/study?join='+g.joinToken)
  await b.getByRole('button',{name:'申请加入小组',exact:true}).click();await b.waitForURL(/reader\/groups\//)
  await a.getByRole('button',{name:'刷新状态',exact:true}).click()
  await a.getByRole('button',{name:'同意加入',exact:true}).click()
  await a.getByText('请先让每位成员确认所选周的时间资料。未确认不能当作全天有空。',{exact:true}).waitFor()
  for(let i=0;i<2;i++){
    const page=pages[i];await page.goto(groupUrl)
    await page.getByRole('link',{name:'管理我这周的课表与可用时间',exact:true}).click()
    await page.getByLabel('公开昵称',{exact:true}).fill('时间同学'+i)
    await page.getByLabel('学习目标（逗号分隔，最多10个）',{exact:true}).fill('六级')
    await page.getByLabel('自愿参与全平台搭子匹配',{exact:true}).check()
    await page.getByLabel('我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动',{exact:true}).check()
    await page.getByRole('button',{name:'保存课表与可用时间',exact:true}).click()
    await page.getByRole('status').filter({hasText:'课表与可用时间已保存'}).waitFor()
    assert(await page.getByLabel('我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动',{exact:true}).isChecked(),'saved profile must stay ready')
    assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'profile overflows')
    if(i===0){await page.getByRole('button',{name:'找新搭子',exact:true}).click();assert(await page.getByRole('button',{name:'查找学习搭子',exact:true}).isEnabled());await page.getByRole('button',{name:'我的课表与空闲',exact:true}).click()}
    await page.getByRole('link',{name:'返回小组，查看共同空闲',exact:true}).click()
  }
  await a.getByRole('button',{name:'刷新状态',exact:true}).click()
  await a.getByRole('button',{name:'选择这段空档',exact:true}).first().click()
  g=await call(contexts[0],'/reader/groups/'+id)
  const start=new Date(Math.ceil((Date.parse(g.common[0].startsAt)+60000)/60000)*60000).toISOString()
  // Date controls are entered in the application's fixed Beijing timezone.
  const local=new Date(Date.parse(start)+8*3600000).toISOString().slice(0,16)
  await a.getByLabel('活动开始时间（北京时间）',{exact:true}).fill(local)
  await a.getByRole('button',{name:'提议时间，请全员确认',exact:true}).click()
  await a.getByRole('button',{name:'这个时间方便，确认参加',exact:true}).click()
  await b.getByRole('button',{name:'刷新状态',exact:true}).click()
  await b.getByRole('button',{name:'这个时间方便，确认参加',exact:true}).click()
  await b.getByText('约时间已完成，活动已加入“我的安排”。不需要座位时，到这里就可以了。',{exact:true}).waitFor()
  await b.evaluate(()=>window.scrollTo(0,0));await b.screenshot({path:'.local/study-activity-group-mobile.png',fullPage:true})
  assert(await b.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'group page overflows')
  await b.getByRole('link',{name:'查看我的安排',exact:true}).click()
  await b.waitForURL(origin+'/reader');await b.locator('.agenda-item').first().waitFor();await b.getByRole('heading',{name:'多人共同空闲验证',exact:true}).last().waitFor()
  assert.equal(await b.locator('.agenda-item').count(),1,'time-only activity must appear exactly once')
  await b.screenshot({path:'.local/study-activity-agenda-mobile.png',fullPage:true})
  await a.goto(groupUrl);await a.getByRole('button',{name:'查找这个时间的座位方案',exact:true}).click()
  await a.getByText(/这个活动时间暂无满足全员需求的座位/).waitFor()
  assert.equal((await call(contexts[0],'/reader/groups/'+id)).activity.state,'CONFIRMED','no seats must not cancel activity')
  await a.goto(origin+'/reader/study');await a.getByRole('button',{name:'邀请朋友约时间',exact:true}).waitFor();await a.screenshot({path:'.local/study-activity-home-desktop.png',fullPage:true})
  await a.getByRole('button',{name:'我的课表与空闲',exact:true}).click()
  await a.getByLabel('课表周次',{exact:true}).selectOption({index:1})
  await a.getByText('这周尚未确认，不会被当作全天有空。',{exact:true}).waitFor()
  assert.equal(await a.getByLabel('我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动',{exact:true}).isChecked(),false)
  await a.getByRole('button',{name:'找新搭子',exact:true}).click();assert(await a.getByRole('button',{name:'查找学习搭子',exact:true}).isEnabled(),'matching must return to saved current-week profile')
  assert.deepEqual(errors,[])
  console.log('PASS: entry separation, join before timetable, individual confirmation, matching readiness, time-only agreement, agenda, optional seats, next-week isolation, mobile layout')
} catch(e) { for(let i=0;i<contexts.length;i++)for(const p of contexts[i].pages()){await p.screenshot({path:'.local/study-activity-failure-'+i+'.png',fullPage:true}).catch(()=>{});console.error('Page '+i+': '+p.url());console.error((await p.locator('main').innerText().catch(()=>'' )).slice(-1500))} throw e } finally {for(const c of contexts)await c.close();await browser.close()}
