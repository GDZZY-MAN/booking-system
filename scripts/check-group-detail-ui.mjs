// Run against an isolated local test instance; all synthetic groups are closed on exit.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
const { chromium }=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2] || 'http://127.0.0.1:15184'
assert(['localhost','127.0.0.1'].includes(new URL(origin).hostname))
const browser=await chromium.launch({channel:'msedge',headless:true}),contexts=[],created=[],errors=[]
async function call(ctx,path,method='GET',data){
 const headers={};if(method!=='GET'){const c=await(await ctx.request.get(origin+'/api/v1/auth/csrf')).json();headers[c.headerName]=c.token}
 const r=await ctx.request.fetch(origin+'/api/v1'+path,{method,data,headers});assert(r.ok(),path+' '+r.status()+' '+await r.text())
 return r.headers()['content-type']?.includes('json')?r.json():null
}
try {
 for(let i=0;i<3;i++){
  const c=await browser.newContext({viewport:{width:1366,height:1000}});contexts.push(c)
  await call(c,'/auth/reader/register','POST',{username:'group-layout-'+randomUUID().slice(0,10),password:'Local-test42'})
 }
 const [a,b,c]=contexts
 const monday=new Date(new Date().toLocaleDateString('en-CA',{timeZone:'Asia/Shanghai'})+'T00:00:00Z');monday.setUTCDate(monday.getUTCDate()-(monday.getUTCDay()+6)%7+7)
 const date=monday.toISOString().slice(0,10),startsAt=date+'T10:00:00+08:00',endsAt=date+'T11:00:00+08:00'
 let g=await call(a,'/reader/study/recruitments','POST',{requestKey:randomUUID(),version:0,title:'英语四级学习小组',goal:'英语四级',description:'一起练习阅读，交流复习方法。',startsAt,endsAt,capacity:3});created.push(g.id)
 const base='/reader/groups/'+g.id,page=await a.newPage();page.on('pageerror',e=>errors.push(e.message))
 await page.goto(origin+base)
 await page.getByRole('button',{name:'这个时间方便，确认参加',exact:true}).click()
 await page.getByText('你已确认这个时间，可修改表态。',{exact:true}).waitFor()
 g=await call(a,base);assert.equal(g.activity.state,'PROPOSED');assert(g.members[0].timeConfirmed)
 for(const ctx of [b,c])await call(ctx,'/reader/study/recruitments/'+g.id+'/apply','POST',{version:1})
 await page.getByRole('button',{name:'刷新状态',exact:true}).click()
 await page.getByRole('link',{name:'审核申请',exact:true}).waitFor()
 assert.equal(await page.locator('#group-applications .member-row').count(),2)
 await page.getByRole('button',{name:'同意加入',exact:true}).first().click()
 g=await call(a,base);assert(g.members.find(m=>m.mine).timeConfirmed)
 const joinedCtx=(await call(b,base)).members.find(m=>m.mine).state==='JOINED'?b:c
 await call(joinedCtx,base+'/activity/confirm','POST',{version:g.activity.version})
 await page.getByRole('button',{name:'刷新状态',exact:true}).click()
 await page.getByRole('heading',{name:'活动时间已确定',exact:true}).waitFor()
 await page.getByRole('button',{name:'这个时间不方便',exact:true}).click()
 await page.getByText('已确认 1/2 名正式成员 · 确认时间不会预约座位',{exact:true}).waitFor()
 await page.getByRole('button',{name:'这个时间方便，确认参加',exact:true}).click()
 for(const width of [1366,844,430,390,320]){
  await page.setViewportSize({width,height:900})
  assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'Overflow at '+width)
  const overlap=await page.evaluate(()=>{const buttons=[...document.querySelectorAll('main button, main a.button')].filter(e=>e.getBoundingClientRect().width);return buttons.some(e=>{const r=e.getBoundingClientRect();return r.left<0 || r.right>innerWidth+1})});assert(!overlap,'Button overflow at '+width)
  if(width===1366 || width===390)await page.screenshot({path:'.local/group-detail-'+width+'.png',fullPage:true})
 }
 await page.addStyleTag({content:'body{font-size:21px}'})
 assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'Large text overflow')
 assert.deepEqual(errors,[])
 console.log('PASS: single-member confirmation, application section, preserved answers, change of answer, desktop/mobile widths and large text')
} finally {
 for(const id of created)await call(contexts[0],'/reader/groups/'+id+'/leave','POST').catch(e=>console.error('Cleanup',e.message))
 await browser.close()
}
