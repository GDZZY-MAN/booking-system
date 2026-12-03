// Local-only UI regression with a synthetic response and controlled browser clock.
import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
import {randomUUID} from 'node:crypto'
const {chromium}=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2] || 'http://127.0.0.1:15173'
assert(['127.0.0.1','localhost'].includes(new URL(origin).hostname))
const browser=await chromium.launch({channel:'msedge',headless:true}),ctx=await browser.newContext()
try{
 const csrf=await(await ctx.request.get(origin+'/api/v1/auth/csrf')).json()
 const login=await ctx.request.post(origin+'/api/v1/auth/reader/register',{headers:{[csrf.headerName]:csrf.token},data:{username:'expiry-ui-'+randomUUID().slice(0,8),password:'Local-test42'}})
 assert(login.ok())
 const page=await ctx.newPage(),errors=[];page.on('pageerror',e=>errors.push(e.message))
 const now=Date.now(),id=randomUUID(),cancelled=randomUUID()
 await page.clock.install({time:new Date(now)})
 const row={id,groupId:null,slug:'fixture',venueName:'到期显示验证',seatLabel:'A1',area:'测试区',username:'test',startsAt:new Date(now+20000).toISOString(),endsAt:new Date(now+60000).toISOString(),status:'RESERVED'}
 let reads=0
 await page.route('**/api/v1/reader/reservations',route=>{reads++;return route.fulfill({contentType:'application/json',body:JSON.stringify([row,{...row,id:cancelled,seatLabel:'A2',status:'CANCELLED'}])})})
 await page.goto(origin+'/reader')
 const item=page.locator('#arrangement-seat'+id),cancel=page.locator('#arrangement-seat'+cancelled)
 await item.locator('.status').getByText('已预约',{exact:true}).waitFor()
 await page.clock.fastForward(30000)
 await item.locator('.status').getByText('预约时段内',{exact:true}).waitFor()
 assert.equal(await item.getByRole('button',{name:'结束使用',exact:true}).count(),1)
 await page.clock.fastForward(30000)
 await item.locator('.status').getByText('已结束',{exact:true}).waitFor()
 assert.equal(await item.getByRole('button',{name:'结束使用',exact:true}).count(),0)
 await cancel.locator('.status').getByText('已取消',{exact:true}).waitFor()
 await page.waitForFunction(()=>true)
 assert(reads>=2,'Reservation status is refreshed in the existing background polling')
 assert.deepEqual(errors,[])
 console.log('PASS: reserved → active → completed without reloading; no stale finish action; cancelled history preserved; reservation polling active')
}finally{await browser.close()}
