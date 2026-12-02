// Local-only browser verification. Synthetic groups are closed in finally.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
const { chromium }=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const advisory=process.env.RECRUIT_ADVISORY==='1'
const origin=process.argv[2] || 'http://127.0.0.1:15173'
assert(['127.0.0.1','localhost'].includes(new URL(origin).hostname),'Use a local test instance')
const browser=await chromium.launch({channel:'msedge',headless:true}),contexts=[],created=[],errors=[]
async function call(ctx,path,method='GET',data,expected=200){
 const headers={};if(method!=='GET'){const c=await(await ctx.request.get(origin+'/api/v1/auth/csrf')).json();headers[c.headerName]=c.token}
 const r=await ctx.request.fetch(origin+'/api/v1'+path,{method,data,headers});assert(r.status()===expected || expected===200 && r.ok(),path+' '+r.status()+' '+await r.text())
 return r.headers()['content-type']?.includes('json')?r.json():null
}
const china=new Date(new Date().toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'})+'T00:00:00Z')
china.setUTCDate(china.getUTCDate()-(china.getUTCDay()+6)%7+7)
const week=china.toISOString().slice(0,10),start=week+'T10:00',end=week+'T11:00'
const nextDay=new Date(china);nextDay.setUTCDate(nextDay.getUTCDate()+1)
const changed=nextDay.toISOString().slice(0,10)
try{
 const suffix=randomUUID().slice(0,8)
 for(let i=0;i<3;i++){
  const c=await browser.newContext({viewport:{width:1366,height:1000}});contexts.push(c)
  await call(c,'/auth/reader/register','POST',{username:`recruit-ui-${suffix}-${i}`,password:'Local-test42'})
  if(advisory && i===0)continue
  await call(c,'/reader/study/profile','PUT',{nickname:'招募测试同学'+i,goals:['六级'],venueSlugs:[],discoverable:false,weekStart:week,dayStart:480,dayEnd:1320,busy:advisory && i===1?[{weekday:1,startMinute:540,endMinute:720,kind:'COURSE',label:'测试英语课'}]:[]})
 }
 const [a,b,c]=contexts,page=await a.newPage();page.on('pageerror',e=>errors.push(e.message))
 const friend=await call(a,'/reader/groups','POST',{title:'朋友私人讨论-'+suffix,requestKey:randomUUID(),goal:'作业',durationMinutes:60,weekStart:week});created.push(friend.id)
 await page.goto(origin+'/reader/study?view=match')
 await page.getByRole('heading',{name:'学习小组招募',exact:true}).waitFor()
 assert.equal(await page.getByText(friend.title,{exact:true}).count(),0)
 await page.getByRole('button',{name:'发布学习小组',exact:true}).click()
 await page.getByLabel('小组名称',{exact:true}).fill('六级招募验证-'+suffix)
 await page.getByLabel('学习目标',{exact:true}).fill('六级')
 await page.getByLabel('招募介绍',{exact:true}).fill('一起完成阅读练习。此条为本地测试，测试后关闭。')
 await page.getByLabel('活动开始时间',{exact:true}).fill(start)
 await page.getByLabel('活动结束时间',{exact:true}).fill(end)
 await page.getByLabel('人数上限',{exact:true}).fill('3')
 if(advisory)await page.getByText('活动所在周的课表尚未确认，请自行核对时间；不影响发布或参加。',{exact:true}).waitFor()
 await page.getByRole('button',{name:'发布招募',exact:true}).click()
 await page.waitForURL(/\/reader\/groups\//)
 const id=new URL(page.url()).pathname.split('/').at(-1);created.push(id)
 let g=await call(a,'/reader/groups/'+id);assert.equal(g.kind,'PARTNER')
 const other=await b.newPage();other.on('pageerror',e=>errors.push(e.message))
 await other.goto(origin+'/reader/recruitments/'+id)
 if(advisory)await other.getByText('活动时间与已录入课程或课前后15分钟重叠，请自行确认能否参加；仍可继续。',{exact:true}).waitFor()
 await other.getByRole('button',{name:'申请加入学习小组',exact:true}).click()
 await other.waitForURL(/\/reader\/groups\//)
 await page.getByRole('button',{name:'刷新状态',exact:true}).click()
 await page.getByRole('button',{name:'同意加入',exact:true}).click()
 await call(c,'/reader/study/recruitments/'+id+'/apply','POST',{version:1})
 await page.getByRole('button',{name:'调整招募与活动时间',exact:true}).click()
 await page.getByLabel('活动开始时间',{exact:true}).fill(changed+'T10:00')
 await page.getByLabel('活动结束时间',{exact:true}).fill(changed+'T11:00')
 await page.getByRole('button',{name:'保存并通知成员',exact:true}).click()
 await page.getByText('招募已更新，请成员核对新时间。',{exact:true}).waitFor()
 g=await call(a,'/reader/groups/'+id);assert.equal(g.recruitment.version,2)
 assert(g.members.every(m=>!m.timeConfirmed));assert(g.members.some(m=>m.state==='PENDING' && !m.requested))
 await call(c,'/reader/study/recruitments/'+id+'/apply','POST',{version:1},409)
 await call(c,'/reader/study/recruitments/'+id+'/apply','POST',{version:2})
 await page.getByRole('button',{name:'刷新状态',exact:true}).click()
 await page.getByRole('button',{name:'同意加入',exact:true}).click()
 g=await call(a,'/reader/groups/'+id)
 for(const ctx of contexts) await call(ctx,'/reader/groups/'+id+'/activity/confirm','POST',{version:g.activity.version})
 assert((await call(a,'/reader/study/arrangements')).some(r=>r.id===id))
 const anon=await browser.newContext(),loginPage=await anon.newPage();contexts.push(anon)
 await loginPage.goto(origin+'/reader/recruitments/'+id)
 await loginPage.waitForURL(/\/reader\/login/)
 assert.equal(new URL(loginPage.url()).searchParams.get('next'),'/reader/recruitments/'+id)
 await loginPage.getByLabel('校园账号',{exact:true}).fill(`recruit-ui-${suffix}-1`)
 await loginPage.getByLabel('密码',{exact:true}).fill('Local-test42')
 await loginPage.getByRole('button',{name:'登录',exact:true}).click()
 await loginPage.waitForURL(url=>url.pathname==='/reader/recruitments/'+id)
 await loginPage.getByRole('link',{name:'进入我的学习小组',exact:true}).waitFor()
 await call(a,'/reader/study/recruitments/'+id,'PUT',{requestKey:null,version:2,title:g.title,goal:g.activity.goal,description:g.recruitment.description,startsAt:g.recruitment.startsAt,endsAt:g.recruitment.endsAt,capacity:4})
 await page.goto(origin+'/reader/study?view=friends')
 await page.getByText(friend.title,{exact:true}).waitFor()
 assert.equal(await page.getByText(g.title,{exact:true}).count(),0)
 await page.getByRole('button',{name:'找新搭子',exact:true}).click()
 await page.waitForURL(url=>url.searchParams.get('view')==='match');await page.getByRole('heading',{name:'学习小组招募',exact:true}).waitFor();await page.getByLabel('活动周次',{exact:true}).selectOption(week)
 await page.getByRole('heading',{name:'我的学习小组',exact:true}).waitFor()
 assert.equal(await page.getByText(friend.title,{exact:true}).count(),0)
 await page.getByRole('heading',{name:g.title,exact:true}).waitFor()
 await page.screenshot({path:'.local/recruitment-original-desktop.png',fullPage:true})
 await page.getByRole('button',{name:'找同学',exact:true}).click()
 await page.getByRole('heading',{name:'找目标相近的新搭子',exact:true}).waitFor()
 await page.getByRole('button',{name:'找学习小组',exact:true}).click()
 await page.getByRole('button',{name:'发布学习小组',exact:true}).click()
 await page.getByLabel('小组名称',{exact:true}).fill('未保存测试')
 page.once('dialog',d=>d.dismiss());await page.getByRole('button',{name:'和朋友约时间',exact:true}).click()
 assert.equal(new URL(page.url()).searchParams.get('view'),'match')
 page.once('dialog',d=>d.accept());await page.getByRole('button',{name:'取消',exact:true}).click()
 for(const width of [320,360,390,430,844]){
  await page.setViewportSize({width,height:width===844?390:844})
  assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'Overflow at '+width)
  if(width===390)await page.screenshot({path:'.local/recruitment-original-mobile.png',fullPage:true})
 }
 await page.setViewportSize({width:320,height:844});await page.addStyleTag({content:'body{font-size:21px}'});
 assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'Large text overflow')
 assert.deepEqual(errors,[])
 if(advisory)console.log('PASS: unconfirmed timetable can publish; course overlap warns without disabling apply or confirmation')
 console.log('PASS: original style, publish/apply/approve/reschedule, stale applications, type separation, individual matching, unsaved guard, mobile widths and large text')
}catch(e){for(const ctx of contexts)for(const p of ctx.pages()){console.error('UI failure:',p.url(),await p.locator('h1,h2,[role=alert]').allTextContents());await p.screenshot({path:'.local/recruitment-failure.png',fullPage:true}).catch(()=>{})}throw e
}finally{
 for(const id of created)try{await call(contexts[0],'/reader/groups/'+id+'/leave','POST')}catch(e){console.error('Cleanup:',e.message)}
 for(const c of contexts)await c.close();await browser.close()
}
