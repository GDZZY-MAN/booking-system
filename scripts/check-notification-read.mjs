// Local-only regression: successful empty responses and group notification navigation.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
const { chromium }=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2] || 'http://127.0.0.1:15173'
assert(['127.0.0.1','localhost'].includes(new URL(origin).hostname))
const browser=await chromium.launch({channel:'msedge',headless:true}),owner=await browser.newContext(),member=await browser.newContext(),groups=[]
async function call(ctx,path,method='GET',data){
 const headers={};if(method!=='GET'){const c=await(await ctx.request.get(origin+'/api/v1/auth/csrf')).json();headers[c.headerName]=c.token}
 const r=await ctx.request.fetch(origin+'/api/v1'+path,{method,data,headers});assert(r.ok(),path+' '+r.status());const body=await r.text();return body?JSON.parse(body):null
}
try{
 const suffix=randomUUID().slice(0,8)
 for(const [i,ctx] of [owner,member].entries())await call(ctx,'/auth/reader/register','POST',{username:`notification-${suffix}-${i}`,password:'Local-test42'})
 for(let i=0;i<2;i++){
  const g=await call(owner,'/reader/groups','POST',{title:'通知回归测试'+i,requestKey:randomUUID()});groups.push(g.id)
  await call(member,'/reader/groups/join/'+g.joinToken,'POST')
 }
 const notifications=await call(owner,'/reader/groups/notifications'),target=notifications[0],other=notifications[1]
 const page=await owner.newPage(),errors=[];page.on('pageerror',e=>errors.push(e.message))
 let marks=0;page.on('request',r=>{if(r.method()==='POST' && r.url().includes('/groups/notifications/') && r.url().endsWith('/seen'))marks++})
 await page.goto(origin+'/reader/messages')
 await page.getByRole('button',{name:'查看并标记已读',exact:true}).first().waitFor()
 await page.evaluate(id=>{const router=document.querySelector('#app').__vue_app__.config.globalProperties.$router;let remove;remove=router.beforeResolve(to=>to.path==='/reader/groups/'+id?new Promise(resolve=>{window.__releaseNotificationNavigation=()=>{remove();resolve()}}):undefined)},target.groupId)
 const response=page.waitForResponse(r=>r.url().endsWith('/groups/notifications/'+target.id+'/seen') && r.request().method()==='POST')
 await page.getByRole('button',{name:'查看并标记已读',exact:true}).first().evaluate(b=>{b.click();b.click()})
 await page.getByText('组队通知 · 1 条未读',{exact:true}).waitFor()
 await page.waitForFunction(()=>typeof window.__releaseNotificationNavigation==='function')
 await page.evaluate(()=>window.__releaseNotificationNavigation())
 await page.waitForURL(url=>url.pathname==='/reader/groups/'+target.groupId)
 const r=await response;assert.equal(r.status(),200);assert.equal(await r.text(),'');assert.equal(marks,1)
 assert((await call(owner,'/reader/groups/notifications')).find(n=>n.id===target.id).seen)
 await page.goto(origin+'/reader/messages')
 await page.getByRole('button',{name:'查看小组',exact:true}).waitFor()
 await page.getByRole('button',{name:'查看小组',exact:true}).click()
 await page.waitForURL(url=>url.pathname==='/reader/groups/'+target.groupId);assert.equal(marks,1,'Already read notification skips mark request')
 await page.goto(origin+'/reader/messages')
 const pattern='**/api/v1/reader/groups/notifications/'+other.id+'/seen'
 await page.route(pattern,r=>r.fulfill({status:503,contentType:'application/json',body:JSON.stringify({code:'TEMPORARY',message:'测试：暂时无法保存已读状态'})}))
 const failed=page.waitForResponse(r=>r.request().method()==='POST' && r.url().includes('/groups/notifications/') && r.url().endsWith('/seen'))
 await page.getByRole('button',{name:'查看并标记已读',exact:true}).click()
 const failedResult=await failed;assert.equal(failedResult.status(),503,'Mocked failure: '+failedResult.url())
 await page.getByRole('alert').filter({hasText:'测试：暂时无法保存已读状态'}).waitFor({timeout:3000})
 assert.equal(new URL(page.url()).pathname,'/reader/messages');assert(!(await call(owner,'/reader/groups/notifications')).find(n=>n.id===other.id).seen)
 await page.unroute(pattern)
 await page.getByRole('button',{name:'查看并标记已读',exact:true}).click()
 await page.waitForURL(url=>url.pathname==='/reader/groups/'+other.groupId)
 // Verify the shared decoder without mutating business data.
 for(const test of [
  {status:200,body:'',expected:'undefined'},
  {status:204,body:'',expected:'undefined'},
  {status:200,body:'{"ok":true}',expected:'json'},
  {status:200,body:'<html>unexpected</html>',expected:'INVALID_RESPONSE'},
  {abort:true,expected:'NETWORK_ERROR'},
 ]){
  await page.route('**/api/v1/__response-contract',route=>test.abort?route.abort('failed'):route.fulfill({status:test.status,contentType:'application/json',body:test.body}))
  const result=await page.evaluate(async()=>{const {api}=await import('/src/api.ts');try{const value=await api('/__response-contract');return value===undefined?'undefined':value.ok?'json':'unexpected'}catch(e){return e.code}})
  assert.equal(result,test.expected)
  await page.unroute('**/api/v1/__response-contract')
 }
 assert.deepEqual(errors,[])
 console.log('PASS: empty 200/204, JSON, invalid JSON versus actual network failure, mark-read navigation, unread count, duplicate clicks, already-read view, failure and retry')
}catch(e){console.error('Notification debug:',await Promise.all(owner.pages().map(async p=>({url:p.url(),alerts:await p.locator('[role=alert]').allTextContents()}))));throw e
}finally{
 for(const id of groups)await call(owner,'/reader/groups/'+id+'/leave','POST').catch(()=>{})
 await browser.close()
}
