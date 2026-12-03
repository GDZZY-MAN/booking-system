// Uses synthetic APIs only; never changes real accounts, services or appointments.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdir } from 'node:fs/promises'
const require=createRequire(import.meta.url)
const { chromium }=require('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2]||'http://127.0.0.1:15173'
const browser=await chromium.launch({channel:'msedge',headless:true})
const errors=[]
const date='2030-06-03'
await mkdir('output/service-times',{recursive:true})
function at(time) { return `${date}T${time}:00+08:00` }
async function fixture(width) {
 const context=await browser.newContext({viewport:{width,height:1000}})
 await context.addInitScript(()=>{
  sessionStorage.setItem('youyue.home-entered','yes')
  const NativeDate=Date,instant=NativeDate.parse('2030-06-03T08:00:00+08:00')
  window.Date=class extends NativeDate {constructor(...args){super(...(args.length?args:[instant]))}static now(){return instant}}
 })
 let role='OWNER', writes=[], failure='', slotMode='normal'
 let service={id:61,name:'补习',durationMinutes:60,startIntervalMinutes:null,priceMode:'FIXED',priceCents:10000,active:true}
 const shop={id:91,slug:'interval-check',name:'时间设置检查',setupComplete:true,merchantState:'APPROVED',resourceKind:'MERCHANT',published:true}
 const viewer=()=>({role,username:'interval-check',shopId:91,employeeId:null,readerId:role==='READER'?31:null})
 const slotRows=()=>['09:00','10:00','11:00','13:00','14:00','18:00'].map(time=>({startsAt:at(time),endsAt:new Date(Date.parse(at(time))+service.durationMinutes*60000).toISOString()}))
 await context.route('**/api/v1/**',async route=>{
  const request=route.request(),path=new URL(request.url()).pathname.slice(7),method=request.method()
  const ok=json=>route.fulfill({json})
  if(path==='/auth/csrf')return ok({headerName:'X-CSRF-TOKEN',token:'test'})
  if(path==='/auth/me')return role?ok(viewer()):route.fulfill({status:401,json:{message:'请先登录'}})
  if(path==='/auth/reader/login'){role='READER';return ok(viewer())}
  if(path==='/owner/shop')return ok(shop)
  if(path==='/owner/services'){
   if(method!=='GET'){
    const body=request.postDataJSON();writes.push(body)
    service={...body,id:61}
   }
   return ok(method==='GET'?[service]:service)
  }
  if(path==='/owner/services/61'&&method==='PUT'){
   const body=request.postDataJSON();writes.push(body)
   if(failure)return route.fulfill({status:400,json:{message:failure}})
   service={...body,id:61};return ok(service)
  }
  if(path==='/public/interval-check')return ok({...shop,description:'',services:[service]})
  if(path.endsWith('/branding'))return ok({logo:'',cover:'',address:'测试地点',theme:'violet',businessNote:'',bookingNote:''})
  if(path.endsWith('/employees'))return ok([{id:71,name:'小帅'}])
  if(path.endsWith('/slots')){
   if(slotMode==='error')return route.fulfill({status:503,json:{message:'时段查询暂不可用'}})
   return ok(slotMode==='empty'?[]:slotRows())
  }
  if(path.endsWith('/appointment-progress'))return ok({aheadCount:0,inServiceCount:0,estimatedStartAt:at('09:00'),minutesUntilStart:60,unknown:false})
  if(path==='/public/interval-check/bookings'){
   const body=request.postDataJSON();writes.push(body)
   if(failure)return route.fulfill({status:409,json:{message:failure}})
   return ok({id:'interval-receipt',serviceName:service.name,employeeName:'小帅',status:'CONFIRMED',startsAt:body.startsAt,endsAt:new Date(Date.parse(body.startsAt)+service.durationMinutes*60000).toISOString()})
  }
  return ok([])
 })
 const page=await context.newPage();page.on('pageerror',error=>errors.push(error.message))
 return {context,page,get writes(){return writes},get service(){return service},role(value){role=value},fail(value){failure=value},slots(value){slotMode=value}}
}
const noOverflow=async page=>assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'horizontal overflow')
async function choose(page,width) {
 await page.goto(origin+'/s/interval-check')
 if(width<761){await page.locator('.service-option').first().click();await page.locator('.mobile-booking-bar button').click()}
 else await page.getByLabel('服务',{exact:true}).selectOption('61')
 await page.getByLabel('员工',{exact:true}).selectOption('71')
 await page.locator('.service-start-times').waitFor()
}
try {
 for(const width of [1440,390,320]) {
  const f=await fixture(width),{page}=f
  await page.goto(origin+'/owner?tab=services')
  await page.getByRole('button',{name:'编辑',exact:true}).click()
  assert(await page.getByLabel('按服务时长排',{exact:true}).isChecked())
  await page.getByText('示例：09:00、10:00、11:00 开始',{exact:true}).waitFor()
  await page.getByLabel('服务时长（分钟）',{exact:true}).fill('40')
  await page.getByText('示例：09:00、09:40、10:20 开始',{exact:true}).waitFor()
  await page.getByLabel('自定义开始间隔',{exact:true}).check()
  await page.getByLabel('开始间隔（分钟）',{exact:true}).fill('15')
  await page.getByText('示例：09:00、09:15、09:30 开始',{exact:true}).waitFor()
  await page.getByLabel('服务时长（分钟）',{exact:true}).fill('60')
  for(const invalid of ['0','481','1.5']) {
   await page.getByLabel('开始间隔（分钟）',{exact:true}).fill(invalid)
   assert.equal(await page.getByLabel('开始间隔（分钟）',{exact:true}).evaluate(input=>input.checkValidity()),false)
  }
  await page.getByLabel('开始间隔（分钟）',{exact:true}).fill('15')
  await page.getByRole('button',{name:'保存服务',exact:true}).click()
  await page.getByText('服务已保存。',{exact:true}).waitFor()
  assert.equal(f.writes.at(-1).startIntervalMinutes,15)
  await page.getByText('每隔 15 分钟可开始',{exact:true}).waitFor()
  await page.getByRole('button',{name:'编辑',exact:true}).click()
  assert(await page.getByLabel('自定义开始间隔',{exact:true}).isChecked())
  f.fail('保存失败，请重试。')
  await page.getByRole('button',{name:'保存服务',exact:true}).click()
  await page.getByRole('alert').filter({hasText:'保存失败'}).waitFor()
  assert(await page.getByLabel('自定义开始间隔',{exact:true}).isChecked())
  f.fail('')
  await page.getByLabel('按服务时长排',{exact:true}).check()
  await page.getByRole('button',{name:'保存服务',exact:true}).click()
  await page.getByText('服务已保存。',{exact:true}).waitFor()
  assert.equal(f.writes.at(-1).startIntervalMinutes,null)
  await noOverflow(page)
  await page.getByRole('button',{name:'编辑',exact:true}).click()
  if(width!==320)await page.screenshot({path:`output/service-times/merchant-${width}.png`,fullPage:true})
  await page.getByRole('button',{name:'取消',exact:true}).click()
  await page.getByRole('button',{name:'＋ 添加服务',exact:true}).click()
  assert(await page.getByLabel('按服务时长排',{exact:true}).isChecked())
  f.role('READER')
  await choose(page,width)
  assert.deepEqual(await page.locator('.start-time-group h3').allTextContents(),['上午','下午','晚上'])
  assert.deepEqual(await page.locator('.service-start-times .slot span').allTextContents(),['09:00','10:00','11:00','13:00','14:00','18:00'])
  await page.getByRole('radio',{name:'09:00–10:00',exact:true}).focus()
  await page.keyboard.press('Space')
  await page.locator('.selected-time-detail').filter({hasText:'09:00–10:00 · 共 60 分钟'}).waitFor()
  await page.getByRole('radio',{name:'14:00–15:00',exact:true}).check()
  await page.locator('.selected-time-detail').filter({hasText:'14:00–15:00 · 共 60 分钟'}).waitFor()
  await page.getByLabel('称呼',{exact:true}).fill('检查同学')
  await page.getByLabel('联系方式',{exact:true}).fill('fixture-contact')
  await noOverflow(page)
  if(width!==320)await page.screenshot({path:`output/service-times/booking-${width}.png`,fullPage:true})
  for(const theme of ['terra','indigo','butter','warm-purple','night-purple']) {
   await page.evaluate(theme=>document.documentElement.dataset.theme=theme,theme)
   await noOverflow(page)
  }
  f.fail('这个时段刚被预约，请重新选择。')
  await (width<761?page.locator('.mobile-booking-bar button'):page.getByRole('button',{name:'确认预约',exact:true})).click()
  await page.getByRole('alert').filter({hasText:'这个时段刚被预约'}).filter({visible:true}).waitFor()
  assert.equal(await page.locator('input[name="slot"]:checked').count(),0)
  f.fail('')
  await page.getByRole('radio',{name:'09:00–10:00',exact:true}).check()
  await (width<761?page.locator('.mobile-booking-bar button'):page.getByRole('button',{name:'确认预约',exact:true})).click()
  await page.getByRole('heading',{name:'预约已确认'}).waitFor()
  assert.equal(f.writes.at(-1).startsAt,at('09:00'))
  assert(f.writes.at(-1).requestKey)
  await choose(page,width)
  f.slots('empty')
  await page.getByLabel('日期',{exact:true}).fill('2030-06-04')
  await page.getByText('当天没有可预约时段，试试其他日期或员工。',{exact:true}).waitFor()
  f.slots('error')
  await page.getByLabel('日期',{exact:true}).fill(date)
  await page.getByRole('alert').filter({hasText:'时段查询暂不可用'}).waitFor()
  f.slots('normal')
  await page.getByRole('alert').getByRole('button',{name:'重试',exact:true}).click()
  await page.locator('.service-start-times').waitFor()
  // Return through the real login page and restore a still-available selected start.
  f.role(null)
  await choose(page,width)
  await page.getByRole('radio',{name:'10:00–11:00',exact:true}).check()
  await (width<761?page.locator('.mobile-booking-bar button'):page.getByRole('button',{name:'登录后继续预约',exact:true})).click()
  await page.waitForURL(url=>url.pathname==='/reader/login')
  await page.getByLabel('校园账号',{exact:true}).fill('fixture-reader')
  await page.getByLabel('密码',{exact:true}).fill('fixture-password')
  await page.getByRole('button',{name:'登录',exact:true}).click()
  await page.waitForURL(url=>url.pathname==='/s/interval-check')
  await page.getByRole('radio',{name:'10:00–11:00',exact:true}).waitFor({state:'attached'})
  assert(await page.getByRole('radio',{name:'10:00–11:00',exact:true}).isChecked())
  // A saved choice that disappeared after rules changed must not be silently submitted.
  await page.evaluate(({date,start})=>sessionStorage.setItem('campus.booking-draft',JSON.stringify({path:'/s/interval-check',date,startsAt:start,serviceId:61,employeeId:71})),{date,start:at('09:15')})
  await page.reload()
  await page.getByText('原时段已不可预约，请重新选择。',{exact:true}).filter({visible:true}).waitFor()
  assert.equal(await page.locator('input[name="slot"]:checked').count(),0)
  await f.context.close()
 }
 assert.deepEqual(errors,[])
 console.log('PASS: merchant interval settings, preview, validation, save/retry, grouped starts, keyboard, full duration, conflicts, login/draft restoration, empty/error states, 1440/390/320 layouts and six themes.')
} finally {await browser.close()}
