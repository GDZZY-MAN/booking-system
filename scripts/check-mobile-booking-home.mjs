// Synthetic public APIs only; no real accounts or reservations are modified.
import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
import {mkdir} from 'node:fs/promises'
const {chromium}=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2]||'http://127.0.0.1:15190'
const browser=await chromium.launch({channel:'msedge',headless:true})
const errors=[]
await mkdir('output/mobile-booking-implementation',{recursive:true})
const venues=Array.from({length:4},(_,i)=>({shopId:i+1,slug:'space-'+i,name:i?'校园自习室 '+i:'图书馆',description:'安静阅读与复习',address:'校园学习区',spaceType:'LIBRARY',quietLevel:'QUIET',cover:'',seatCount:12,windowCount:6,powerCount:6,floors:'1',openMinute:480,closeMinute:1320,slotMinutes:60}))
const listings=[{slug:'fixture',name:'小帅小美补习店',description:'补习服务',address:'线上',serviceType:'补习',category:'OTHER',cover:'',logo:'',serviceCount:1,staffCount:1,minPriceCents:10000,hasFree:false,rating:null,reviewCount:0},{slug:'print',name:'校园打印',description:'资料打印',address:'服务中心',serviceType:'打印',category:'PRINT',cover:'',logo:'',serviceCount:1,staffCount:1,minPriceCents:0,hasFree:true,rating:null,reviewCount:0}]
async function fixture(width,theme='purple',anonymous=false,remember=true){
 const context=await browser.newContext({viewport:{width,height:844},reducedMotion:'reduce'})
 await context.addInitScript(({theme,remember})=>{localStorage.setItem('campus-booking.theme',theme);if(remember)sessionStorage.setItem('youyue.home-entered','yes')},{theme,remember})
 const state={failSpace:false,failService:false,empty:false,long:false,publicReads:0}
 await context.route('**/api/v1/**',r=>{
  const path=new URL(r.request().url()).pathname.slice(7)
  const ok=json=>r.fulfill({json})
  if(path==='/auth/me')return anonymous?r.fulfill({status:401,json:{message:'请先登录'}}):ok({role:'READER',readerId:1,username:'fixture'})
  if(path==='/auth/csrf')return ok({headerName:'X-CSRF-TOKEN',token:'fixture'})
  if(path==='/public/libraries'){state.publicReads++;return state.failSpace?r.fulfill({status:503,json:{message:'空间列表暂不可用'}}):ok(state.empty?[]:state.long?venues.map(v=>({...v,name:'这是一个需要在手机上完整显示的较长图书馆名称以及校园公共学习空间'})):venues)}
  if(path==='/public/campus/services'){state.publicReads++;return state.failService?r.fulfill({status:503,json:{message:'服务列表暂不可用'}}):ok(state.empty?[]:listings)}
  if(path==='/public/fixture')return ok({id:1,name:'小帅小美补习店',slug:'fixture',description:'线上补习介绍',discovery:{serviceType:'补习',category:'OTHER',address:'线上'},services:[{id:1,name:'补习',durationMinutes:60,priceMode:'FIXED',priceCents:10000}]})
  if(path.endsWith('/branding'))return ok({theme:'forest',address:'线上',businessNote:'按预约时间提供服务。',bookingNote:'选择服务后继续选择人员与时间。',cover:'',logo:''})
  if(path.endsWith('/employees'))return ok([{id:1,name:'老师'}])
  if(path.startsWith('/public/libraries/space-'))return ok(venues[0])
  return ok([])
 })
 const page=await context.newPage();page.setDefaultTimeout(10000);page.on('pageerror',e=>errors.push(e.message))
 return {context,page,state}
}
const noOverflow=async page=>assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'horizontal overflow')
try{
 for(const width of [320,360,390,414]){
  const f=await fixture(width),{page}=f
  await page.goto(origin+'/');await page.locator('.mobile-catalog-item').first().waitFor();assert.equal(await page.locator('.mobile-catalog-item').count(),3)
  assert.equal(await page.locator('.lumen-hero').isVisible(),false)
  await noOverflow(page)
  const box=await page.locator('.mobile-home-matrix').boundingBox();assert(box.y+box.height<700,'main entries must fit above navigation')
  await page.getByRole('group',{name:'校园预约分类'}).getByRole('button',{name:'服务',exact:true}).click();assert.equal(await page.locator('.mobile-catalog-item').count(),2)
  const search=page.getByRole('searchbox',{name:'搜索空间、服务与店铺'})
  await search.fill('补习');await search.press('Enter');assert.equal(await page.locator('.mobile-catalog-item').count(),1)
  await page.getByRole('link',{name:'查看全部服务',exact:true}).click();await page.waitForURL(u=>u.pathname==='/services'&&u.searchParams.get('q')==='补习')
  assert.equal(await page.getByRole('searchbox').inputValue(),'补习');assert.equal(await page.locator('.service-directory-card').count(),1)
  await page.goto(origin+'/');await page.locator('.mobile-catalog-item').first().waitFor()
  await page.getByRole('searchbox',{name:'搜索空间、服务与店铺'}).fill('不存在的项目');assert.equal(await page.locator('.mobile-catalog-item').count(),0)
  assert.equal(await page.getByText('没有找到匹配的空间。试试其他关键词。',{exact:true}).count(),1)
  await page.getByRole('button',{name:'清空搜索'}).click();assert.equal(await page.locator('.mobile-catalog-item').count(),3)
  await page.goto(origin+'/welcome');await page.getByRole('heading',{name:/校园生活，\s*一站安排。/}).waitFor();await noOverflow(page)
  await page.getByRole('link',{name:'开始使用',exact:true}).click();await page.waitForURL(origin+'/');await page.locator('.mobile-home').waitFor()
  console.log(`PASS ${width}: public lists, cross-category search, query continuation, no results, clear, intro navigation`)
  await f.context.close()
 }
 for(const theme of ['purple','terra','indigo','butter','warm-purple','night-purple']){
  const f=await fixture(390,theme),{page}=f
  await page.goto(origin+'/');await page.locator('.mobile-catalog-item').first().waitFor();await noOverflow(page)
  assert.equal(await page.locator('.mobile-home-banner h1').evaluate(e=>getComputedStyle(e).fontSize),'22px')
  await page.screenshot({path:`output/mobile-booking-implementation/home-${theme}.png`,fullPage:true})
  await page.getByRole('group',{name:'校园预约分类'}).getByRole('button',{name:'服务',exact:true}).click()
  await page.locator('.mobile-catalog-item').filter({hasText:'小帅小美补习店'}).click();await page.waitForURL('**/s/fixture')
  await page.locator('.service-option').click();await page.locator('.mobile-booking-bar button').click();await page.getByLabel('员工',{exact:true}).waitFor({state:'visible'})
  await noOverflow(page)
  console.log(`PASS ${theme}: home geometry, service entry, service selection and next step`)
  await f.context.close()
 }
 const f=await fixture(360),{page}=f
 f.state.failSpace=true
 await page.goto(origin+'/');await page.getByRole('alert').filter({hasText:'空间暂时无法加载'}).waitFor()
 await page.getByRole('group',{name:'校园预约分类'}).getByRole('button',{name:'服务',exact:true}).click();await page.locator('.mobile-catalog-item').first().waitFor()
 await page.getByRole('group',{name:'校园预约分类'}).getByRole('button',{name:'空间',exact:true}).click();f.state.failSpace=false
 await page.getByRole('button',{name:'重新加载',exact:true}).click();await page.locator('.mobile-catalog-item').first().waitFor()
 f.state.empty=true;await page.reload();await page.getByText('暂无开放预约的空间。可以稍后再来看看。',{exact:true}).waitFor()
 f.state.empty=false;f.state.long=true;await page.reload();await page.locator('.mobile-catalog-item').first().waitFor();await noOverflow(page)
 await f.context.close()
 const guest=await fixture(390,'purple',true,false)
 await guest.page.goto(origin+'/');await guest.page.waitForURL('**/welcome');await guest.page.getByRole('link',{name:'开始使用',exact:true}).click();await guest.page.locator('.mobile-catalog-item').first().waitFor();await guest.context.close()
 const desktop=await fixture(1440)
 await desktop.page.goto(origin+'/');await desktop.page.locator('.home-portals').waitFor();assert.equal(await desktop.page.locator('.mobile-home').count(),0);assert.equal(desktop.state.publicReads,0);await noOverflow(desktop.page);await desktop.context.close()
 assert.deepEqual(errors,[])
 console.log('PASS: independent load failure/retry, empty lists, long names, first-time guest browsing, unchanged desktop, no page errors')
}finally{await browser.close()}
