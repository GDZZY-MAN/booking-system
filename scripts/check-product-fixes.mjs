// Synthetic API fixtures: checks do not write real accounts or bookings.
import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
import {mkdir} from 'node:fs/promises'
const require=createRequire(import.meta.url),{chromium}=require('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2]||'http://127.0.0.1:15173'
const browser=await chromium.launch({channel:'msedge',headless:true})
await mkdir('output/product-fixes',{recursive:true})
let role=null, deleted=false, layoutWrites=0, registration
let shop={id:91,slug:'draft-fixture',name:'待完善店铺',description:'',published:false,merchantState:'DRAFT',resourceKind:'MERCHANT',reviewNote:'',setupComplete:false}
let seats=[{id:1,label:'A01',area:'东区',floor:1,mapRow:1,mapColumn:1,active:true,nearWindow:false,powerOutlet:false,aisle:false}]
const context=await browser.newContext({viewport:{width:1440,height:1000}})
const errors=[]
await context.addInitScript(()=>sessionStorage.setItem('youyue.home-entered','yes'))
await context.route('**/api/v1/**',async route=>{
 const req=route.request(),path=new URL(req.url()).pathname.slice(7),method=req.method(),body=method==='GET'?null:req.postDataJSON()
 const ok=json=>route.fulfill({json}),empty=()=>route.fulfill({status:204})
 if(path==='/auth/csrf')return ok({headerName:'X-CSRF-TOKEN',token:'fixture'})
 if(path==='/auth/me')return role?ok({role,username:'check-admin',shopId:91}):route.fulfill({status:401,json:{message:'请先登录'}})
 if(path==='/auth/register'){registration=body;role='OWNER';return ok({role,username:body.username,shopId:91})}
 if(path==='/owner/shop/setup')return ok({hasActiveService:false,hasBookableEmployee:false})
 if(path==='/owner/discovery')return ok({spaceType:'LIBRARY',category:'OTHER',quietLevel:'UNSPECIFIED',address:'',rules:'',serviceType:''})
 if(path==='/owner/shop'){if(method==='PUT')shop={...shop,...body,setupComplete:true};return ok(shop)}
 if(path==='/admin/accounts/READER/fixture-reader'&&method==='DELETE'){assert.equal(body.confirmation,'fixture-reader');deleted=true;return empty()}
 if(path==='/admin/accounts')return ok({items:deleted?[]:[{username:'fixture-reader',role:'READER',enabled:true,shopName:''}],total:deleted?0:1,page:1,pageSize:20})
 if(path==='/admin/venues')return ok([{id:91,name:'布局检查场馆',slug:'layout-check',published:false,spaceType:'LIBRARY',seatCount:1}])
 if(path==='/admin/venues/91/seats')return ok(seats)
 if(path==='/admin/venues/91/seats/layout'){
  layoutWrites++;assert.equal(body.length,1);const change=body[0];assert.equal(change.previousWindow,seats[0].nearWindow)
  seats=[{...seats[0],nearWindow:change.nearWindow,powerOutlet:change.powerOutlet,aisle:change.aisle,active:!change.aisle}];return ok(seats)
 }
 if(path.includes('unread'))return ok({count:0})
 return route.fulfill({status:404,json:{message:'Unexpected fixture '+method+' '+path}})
})
try{
 const page=await context.newPage();page.on('pageerror',e=>errors.push(e.message))
 await page.goto(origin+'/register');await page.getByLabel('账号',{exact:true}).fill('fixture-owner');await page.getByLabel('密码',{exact:true}).fill('fixture-pass42')
 assert.equal(await page.getByLabel('店铺名称',{exact:true}).count(),0)
 await page.getByRole('button',{name:'注册商家账号',exact:true}).click();await page.waitForURL('**/owner?tab=shop')
 assert.deepEqual(Object.keys(registration).sort(),['password','username'])
 await page.getByLabel('店铺名称',{exact:true}).fill('检查店铺');await page.getByLabel('预约链接标识').fill('fixture-shop');await page.getByRole('button',{name:'保存店铺资料'}).click();await page.getByText('店铺资料已保存。',{exact:true}).waitFor()
 assert.equal(shop.setupComplete,true)
 role='ADMIN';await page.goto(origin+'/admin?tab=accounts');await page.getByText('更多操作',{exact:true}).click();await page.getByRole('button',{name:'删除账号',exact:true}).click()
 const confirm=page.getByRole('button',{name:'确认删除账号',exact:true});assert.equal(await confirm.isDisabled(),true)
 await page.getByLabel('输入完整账号名称确认').fill('fixture-reader');await confirm.click();await page.getByText('账号“fixture-reader”已删除。',{exact:true}).waitFor();assert(deleted)
 await page.goto(origin+'/admin?tab=venues&venue=91');await page.getByRole('button',{name:'座位和区域',exact:true}).click();await page.getByRole('button',{name:'批量排座',exact:true}).click()
 const cell=page.locator('.planner-cell').first()
 await page.getByRole('button',{name:'标记靠窗',exact:true}).click();await cell.click();await page.getByRole('button',{name:'保存 1 处布局修改',exact:true}).click();await page.getByText('布局修改已保存。',{exact:true}).waitFor();assert(seats[0].nearWindow)
 await page.getByRole('button',{name:'留作通道',exact:true}).click();await cell.click();await page.getByRole('button',{name:'保存 1 处布局修改',exact:true}).click();await page.getByText('布局修改已保存。',{exact:true}).waitFor();assert(seats[0].aisle)
 await page.reload();await page.getByRole('button',{name:'座位和区域',exact:true}).click();await page.getByRole('button',{name:'批量排座',exact:true}).click();assert.match(await page.locator('.planner-cell').first().innerText(),/通道/)
 await page.getByRole('button',{name:'留作通道',exact:true}).click();await page.locator('.planner-cell').first().click();await page.getByRole('button',{name:'保存 1 处布局修改',exact:true}).click();await page.getByText('布局修改已保存。',{exact:true}).waitFor();assert(!seats[0].aisle);assert.equal(layoutWrites,3)
 await page.goto(origin);await page.locator('.home-portal--partners').waitFor();await page.locator('.lumen-home-section').screenshot({path:'output/product-fixes/home-entry-desktop.png'})
 for(const width of [390,320]){await page.setViewportSize({width,height:950});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await page.screenshot({path:`output/product-fixes/home-${width}.png`,fullPage:true})}
 assert.deepEqual(errors,[]);console.log('PASS: credential registration, draft setup, confirmed account deletion, saved facility/aisle edits, reload persistence, restore seat, mobile 390/320')
}finally{await browser.close()}
