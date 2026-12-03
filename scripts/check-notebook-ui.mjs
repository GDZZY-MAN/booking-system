// Isolated local instance only: real timetable persistence, mocked booking fixtures for regression checks.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
const { chromium }=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2]
assert(origin && ['localhost','127.0.0.1'].includes(new URL(origin).hostname),'Use an isolated local origin')
const browser=await chromium.launch({channel:'msedge',headless:true}),contexts=[],errors=[]
async function call(ctx,path,method='GET',data){const headers={};if(method!=='GET'){const c=await(await ctx.request.get(origin+'/api/v1/auth/csrf')).json();headers[c.headerName]=c.token}const r=await ctx.request.fetch(origin+'/api/v1'+path,{method,data,headers});assert(r.ok(),path+' '+r.status()+' '+await r.text());return r.headers()['content-type']?.includes('json')?r.json():null}
const date=new Date(new Date().toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'})+'T00:00:00Z');date.setUTCDate(date.getUTCDate()-(date.getUTCDay()+6)%7)
const week=date.toISOString().slice(0,10),next=new Date(+date+7*86400000).toISOString().slice(0,10)
const username='notebook-'+randomUUID().slice(0,10),password='Local-test42'
try {
 const ctx=await browser.newContext({viewport:{width:1440,height:1050}});contexts.push(ctx)
 await call(ctx,'/auth/reader/register','POST',{username,password})
 const input={nickname:'一周手账',goals:['四级'],venueSlugs:[],discoverable:false,weekStart:week,dayStart:480,dayEnd:1320,busy:[
  {weekday:1,startMinute:490,endMinute:585,kind:'COURSE',label:'高等数学'},
  {weekday:1,startMinute:615,endMinute:710,kind:'COURSE',label:'大学英语'},
  {weekday:2,startMinute:540,endMinute:635,kind:'COURSE',label:'程序设计基础 @理科楼301 教学楼信息与较长的课程备注'},
  {weekday:3,startMinute:490,endMinute:585,kind:'COURSE',label:'高等数学'},
  {weekday:4,startMinute:840,endMinute:935,kind:'COURSE',label:'中国近现代史'},
  {weekday:4,startMinute:900,endMinute:960,kind:'PERSONAL',label:'社团排练'},
  {weekday:5,startMinute:600,endMinute:695,kind:'COURSE',label:'大学英语'},
  {weekday:7,startMinute:1380,endMinute:1440,kind:'PERSONAL',label:'周末整理'}]}
 await call(ctx,'/reader/study/profile','PUT',input)
 await call(ctx,'/reader/study/profile','PUT',{...input,weekStart:next,busy:[{weekday:1,startMinute:600,endMinute:660,kind:'COURSE',label:'下周专属课程'}]})
 const page=await ctx.newPage();page.on('pageerror',e=>errors.push(e.message))
 await page.goto(origin+'/reader/study?view=profile&week='+week+'&returnTo=/reader')
 await page.waitForURL(u=>u.pathname==='/reader/timetable');await page.getByRole('heading',{name:'我的课表',exact:false}).waitFor()
 assert.equal(await page.locator('.notebook-day-column .course-card').count(),8)
 const maths=page.locator('.notebook-day-column .course-card').filter({hasText:'高等数学'});assert.equal(await maths.nth(0).getAttribute('data-tone'),await maths.nth(1).getAttribute('data-tone'))
 await maths.first().click();await page.getByRole('dialog').getByLabel('名称',{exact:true}).fill('高等数学（已调整）');await page.getByRole('button',{name:'保存这项安排',exact:true}).click()
 assert.equal((await call(ctx,'/reader/study/profile?week='+week)).busy[0].label,'高等数学','Draft must not persist before weekly save')
 page.once('dialog',d=>d.dismiss());await page.getByRole('link',{name:'返回我的安排',exact:true}).click();assert(new URL(page.url()).pathname==='/reader/timetable')
 await page.getByLabel('我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动',{exact:true}).check();await page.getByRole('button',{name:'保存课表与可用时间',exact:true}).click();await page.getByRole('status').filter({hasText:'已同步到我的安排'}).waitFor()
 assert.equal((await call(ctx,'/reader/study/profile?week='+week)).busy[0].label,'高等数学（已调整）')
 await page.getByRole('link',{name:'返回我的安排',exact:true}).click();await page.getByRole('button',{name:'本周',exact:true}).click()
 await page.locator('.week-event-course').first().waitFor();assert.equal(await page.locator('.week-event-course').count(),6);assert.equal(await page.locator('.week-event-personal').count(),2)
 await page.locator('.week-time-axis').waitFor();assert.equal(await page.getByRole('button',{name:'等高卡片',exact:true}).count(),0)
 const timelineCards=await page.locator('.week-event').evaluateAll(els=>els.map(el=>({height:el.getBoundingClientRect().height,boxSizing:getComputedStyle(el).boxSizing,padding:getComputedStyle(el).padding,border:getComputedStyle(el).borderLeftWidth})))
 assert.equal(timelineCards.length,8);assert(timelineCards.every(c=>c.boxSizing==='border-box' && c.padding==='4px 6px' && c.border==='1px'),'Consistent compact card geometry')
 const courseHeights=await page.locator('.week-event-course').evaluateAll(els=>els.map(el=>el.getBoundingClientRect().height));assert(courseHeights.every(h=>Math.abs(h-95*.7)<.5),'Long titles cannot enlarge equal-duration courses')
 assert(Math.max(...timelineCards.map(c=>c.height))>Math.min(...timelineCards.map(c=>c.height)),'Timeline retains real duration proportions')
 await page.locator('.lumen-week').screenshot({path:'.local/restored-agenda-timeline.png'})
 assert(await page.getByText('时间与其他安排重叠，请自行核对。',{exact:true}).count()>0)
 await page.getByRole('group',{name:'安排类型',exact:true}).getByRole('button',{name:'课程',exact:true}).click();assert.equal(await page.locator('.week-event-personal').count(),0)
 await page.getByRole('group',{name:'安排类型',exact:true}).getByRole('button',{name:'全部',exact:true}).click()
 await page.getByRole('button',{name:'下周',exact:true}).click();assert.equal(await page.locator('.week-event-course').count(),1);await page.getByRole('heading',{name:'下周专属课程',exact:true}).waitFor()
 await page.getByRole('link',{name:'编辑这项安排',exact:true}).click();await page.getByRole('dialog').getByLabel('名称',{exact:true}).waitFor();assert.equal(await page.getByRole('dialog').getByLabel('名称',{exact:true}).inputValue(),'下周专属课程');await page.getByRole('button',{name:'关闭',exact:true}).click()
 await page.getByLabel('课表周次',{exact:true}).selectOption(week)
 await page.waitForURL(u=>u.searchParams.get('week')===week)
 await page.waitForFunction(()=>document.querySelectorAll('.notebook-day-column .course-card').length===8)
 await page.screenshot({path:'.local/notebook-desktop.png',fullPage:true})
 for(const width of [320,390,430,844]){
  await page.setViewportSize({width,height:900});assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'Timetable overflow '+width)
  if(width===390){await page.getByRole('group',{name:'选择课表日期'}).getByRole('button').nth(0).click();await page.screenshot({path:'.local/notebook-mobile.png',fullPage:true});await page.locator('.notebook-day-list .course-card').first().click();await page.getByRole('dialog').waitFor();assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));await page.keyboard.press('Escape');assert.equal(await page.getByRole('dialog').count(),0);await page.getByRole('button',{name:'查看整周',exact:true}).click();assert(await page.locator('.notebook-week-scroll').count());await page.getByRole('button',{name:'按天查看',exact:true}).click()}
 }
 await page.setViewportSize({width:1440,height:1050});await page.evaluate(()=>document.documentElement.dataset.theme='night-purple');await page.screenshot({path:'.local/notebook-night.png',fullPage:true})
 await page.evaluate(()=>document.documentElement.dataset.theme='purple')
 // Existing booking actions and grouped-seat deduplication still work with the new union types.
 const seatId=randomUUID(),groupId=randomUUID(),serviceId=randomUUID(),groupSeatId=randomUUID()
 let reservations=[{id:seatId,slug:'test-space',venueName:'测试图书馆',area:'A区',seatLabel:'A1',status:'RESERVED',startsAt:next+'T14:00:00+08:00',endsAt:next+'T15:00:00+08:00'}, {id:groupSeatId,groupId,slug:'test-space',venueName:'测试图书馆',area:'A区',seatLabel:'A2',status:'RESERVED',startsAt:next+'T16:00:00+08:00',endsAt:next+'T17:00:00+08:00'}]
 await ctx.route('**/api/v1/reader/reservations',r=>r.fulfill({json:reservations}))
 await ctx.route('**/api/v1/reader/study/arrangements',r=>r.fulfill({json:[{id:groupId,title:'小组练习',state:'CONFIRMED',conflict:false,startsAt:next+'T16:00:00+08:00',endsAt:next+'T17:00:00+08:00'}]}))
 await ctx.route('**/api/v1/reader/service-bookings',r=>r.fulfill({json:[{id:serviceId,serviceName:'校园服务',venueName:'测试服务点',employeeName:'测试老师',slug:'test-service',status:'CONFIRMED',serviceState:'WAITING',address:'测试地址',startsAt:next+'T18:00:00+08:00',endsAt:next+'T19:00:00+08:00'}]}))
 let canceled=false
 await ctx.route('**/api/v1/reader/reservations/'+seatId+'/cancel',r=>{canceled=true;reservations=reservations.map(s=>s.id===seatId?{...s,status:'CANCELLED'}:s);return r.fulfill({status:204})})
 await page.getByRole('link',{name:'返回我的安排',exact:true}).click();await page.getByRole('button',{name:'下周',exact:true}).click()
 await page.getByRole('heading',{name:'校园服务',exact:true}).waitFor();await page.getByRole('button',{name:'预约详情',exact:true}).click();await page.getByText('测试地址',{exact:true}).first().waitFor()
 assert.equal(await page.locator('.agenda-item').filter({has:page.getByRole('heading',{name:'小组练习',exact:true})}).count(),1)
 await page.getByRole('button',{name:'取消预约',exact:true}).first().click();assert(canceled)
 await ctx.route('**/api/v1/reader/study/profile?week=*',r=>r.fulfill({status:503,json:{message:'test unavailable'}}))
 await page.getByRole('button',{name:'刷新安排',exact:true}).click();await page.getByRole('button',{name:'重试加载课表',exact:true}).waitFor();await page.getByRole('heading',{name:'校园服务',exact:true}).waitFor()
 await page.waitForFunction(()=>!document.querySelector('.panel-heading button.text-button')?.hasAttribute('disabled'))
 await ctx.unroute('**/api/v1/reader/study/profile?week=*');await page.getByRole('button',{name:'重试加载课表',exact:true}).evaluate(el=>el.click());await page.getByRole('heading',{name:'下周专属课程',exact:true}).waitFor()
 await page.getByRole('button',{name:'本周',exact:true}).click();await page.screenshot({path:'.local/notebook-agenda.png',fullPage:true})
 const anonymous=await browser.newContext();contexts.push(anonymous);const login=await anonymous.newPage();await login.goto(origin+'/reader/timetable?week='+next);await login.waitForURL(/reader\/login/);assert.equal(new URL(login.url()).searchParams.get('next'),'/reader/timetable?week='+next)
 await login.getByLabel('校园账号',{exact:true}).fill(username);await login.getByLabel('密码',{exact:true}).fill(password);await login.getByRole('button',{name:'登录',exact:true}).click();await login.waitForURL(u=>u.pathname==='/reader/timetable');assert.equal(new URL(login.url()).searchParams.get('week'),next)
 // Empty weeks, midnight end times, manual deletion, and the OCR review/apply boundary.
 const fresh=await browser.newContext({viewport:{width:390,height:900}});contexts.push(fresh)
 await call(fresh,'/auth/reader/register','POST',{username:'notebook-empty-'+randomUUID().slice(0,8),password})
 const empty=await fresh.newPage();empty.on('pageerror',e=>errors.push(e.message));await empty.goto(origin+'/reader/timetable');await empty.locator('.notebook-paper').waitFor()
 assert(await empty.getByRole('button',{name:'保存课表与可用时间',exact:true}).isDisabled())
 await empty.getByRole('button',{name:'添加私人安排',exact:true}).click();const editor=empty.getByRole('dialog');await editor.getByLabel('名称',{exact:true}).fill('午夜整理');await editor.getByLabel('星期',{exact:true}).selectOption('7');await editor.getByLabel('开始时间',{exact:true}).fill('23:00');await editor.getByLabel('结束时间（00:00 表示次日）',{exact:true}).fill('00:00');await empty.getByRole('button',{name:'保存这项安排',exact:true}).click()
 const saveWeek=async()=>{await empty.getByLabel('我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动',{exact:true}).check();await empty.getByRole('button',{name:'保存课表与可用时间',exact:true}).click();await empty.getByRole('status').filter({hasText:'已同步到我的安排'}).waitFor()}
 await saveWeek();assert.equal((await call(fresh,'/reader/study/profile?week='+week)).busy[0].endMinute,1440)
 const line=(text,x,y)=>({text,confidence:.99,box:[[x-15,y-7],[x+15,y-7],[x+15,y+7],[x-15,y+7]]})
 const fixture={width:822,height:1174,lines:[...['二','三','四','五','六','日'].map((name,i)=>line(name,232+i*108,60)),line('08:10',30,183),line('08:55',30,201),line('09:00',30,292),line('09:45',30,311),line('10:15',30,426),line('11:00',30,445),line('11:05',30,537),line('11:50',30,554),line('经济数学',121,152),line('政治经济学',121,374)],regions:[[71,129,174,337],[71,350,174,546]]}
 await fresh.route('**/api/v1/reader/study/recognize',r=>r.fulfill({json:fixture}))
 await empty.getByRole('button',{name:'截图导入',exact:true}).click();await empty.getByLabel('上传所选周截图',{exact:true}).setInputFiles({name:'synthetic-timetable.png',mimeType:'image/png',buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=','base64')})
 await empty.getByRole('button',{name:'应用 2 门课程到所选周课表',exact:true}).click();assert.equal((await call(fresh,'/reader/study/profile?week='+week)).busy.length,1,'OCR application is still a draft')
 await saveWeek();let saved=await call(fresh,'/reader/study/profile?week='+week);assert.equal(saved.busy.length,3);assert(saved.busy.some(b=>b.kind==='PERSONAL'))
 await empty.getByRole('group',{name:'选择课表日期'}).getByRole('button').nth(0).click();await empty.locator('.notebook-day-list .course-card').first().click();empty.once('dialog',d=>d.accept());await empty.getByRole('button',{name:'删除这项安排',exact:true}).click();await saveWeek();saved=await call(fresh,'/reader/study/profile?week='+week);assert.equal(saved.busy.length,2)
 await empty.addStyleTag({content:'body{font-size:21px}'});assert(await empty.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'Large text overflow')
 assert.deepEqual(errors,[])
 console.log('PASS: real save/sync, independent weeks, old-link/login redirects, draft guard, mobile/day/week/dialog, notebook/night screenshots, filters/overlap, booking actions, grouped seats, partial failure recovery, empty week, midnight, OCR apply and deletion')
}catch(e){for(const [i,c] of contexts.entries())for(const p of c.pages()){console.error('Page',p.url(),await p.locator('h1,h2,[role=alert]').allTextContents());await p.screenshot({path:'.local/notebook-failure-'+i+'.png',fullPage:true}).catch(()=>{})}throw e
}finally{for(const c of contexts)await c.close();await browser.close()}
