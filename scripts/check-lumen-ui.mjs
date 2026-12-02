// Browser checks use synthetic in-memory API responses; no production records are written.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { mkdir, writeFile } from 'node:fs/promises'
const require=createRequire(import.meta.url)
const {chromium}=require(process.env.BOOKING_PLAYWRIGHT_PATH || '../.local/browser-tools/node_modules/playwright')
const origin=(process.argv[2]||'http://127.0.0.1:15173').replace(/\/$/,'')
const browser=await chromium.launch({channel:'msedge',headless:true})
const errors=[], writes=[], results=[]
const date=new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit'}).format(Date.now())
const start=date+'T14:00:00+08:00',end=date+'T16:00:00+08:00'
const slot={startsAt:start,endsAt:end}
const venue={shopId:91,slug:'ui-fixture-space',name:'界面检查场馆',description:'浏览器验证数据，不写入系统。',cover:'',address:'检查用地点',rules:'请按预约时段使用座位。',spaceType:'LIBRARY',quietLevel:'QUIET',seatCount:24,powerCount:12,windowCount:8,floors:'2,3',published:true,openMinute:480,closeMinute:1320,slotMinutes:120}
const seats=Array.from({length:24},(_,i)=>({id:i+1,label:'A-'+String(i+1).padStart(2,'0'),area:'阅读区',floor:i<12?2:3,mapRow:Math.floor((i%12)/6)+1,mapColumn:i%6+1,available:i%5!==0,active:true,powerOutlet:i%2===0,nearWindow:i<6}))
const offering={id:61,name:'界面检查服务',durationMinutes:30,active:true,priceMode:'FIXED',priceCents:1200}
const listing={slug:'ui-fixture-service',name:'界面检查店铺',description:'浏览器验证数据',category:'PRINT',serviceType:'打印',address:'检查用地点',serviceCount:1,staffCount:1,rating:null,reviewCount:0,cover:'',logo:'',minPriceCents:1200,hasFree:false}
const viewer=role=>({role,shopId:role==='OWNER'?91:null,employeeId:null,readerId:role==='READER'?51:null,username:'ui-fixture'})
const booking={id:'seat-check',slug:venue.slug,venueName:venue.name,seatLabel:'A-03',area:'阅读区',username:'ui-fixture',status:'RESERVED',groupId:null,...slot}
const serviceBooking={id:'service-check',slug:listing.slug,venueName:listing.name,serviceName:offering.name,employeeName:'检查员工',status:'CONFIRMED',serviceState:'WAITING',address:'检查用地点',rating:null,actualStartedAt:null,actualEndedAt:null,expectedEndAt:null,...slot}
const order={...serviceBooking,customerName:'检查顾客',contact:'检查用联系方式',employeeId:71,serviceId:61,source:'APPOINTMENT',executionVersion:1}
const queue={id:'queue-check',slug:listing.slug,shopName:listing.name,number:4,state:'WAITING',serviceName:offering.name,durationMinutes:30,employeeId:71,employeeName:'检查员工',bookingId:null,customerName:'检查顾客',contact:'检查用联系方式',calledUntil:null,aheadCount:1,inServiceCount:1,estimatedStartAt:start,waitMinutes:10,unknown:false,createdAt:new Date().toISOString()}
const progress={bookingId:order.id,employeeId:71,serviceState:'IN_SERVICE',version:1,actualStartedAt:start,actualEndedAt:null,estimatedStartAt:start,estimatedEndAt:end,aheadCount:0,unknown:false,delayed:false}
async function fixture(role='READER',width=1440){
 const context=await browser.newContext({viewport:{width,height:1000}})
 await context.addInitScript(()=>sessionStorage.setItem('youyue.home-entered','yes'))
 // Keep the fixture appointment in the future regardless of the wall-clock hour.
 await context.addInitScript(fixtureDate=>{const NativeDate=Date,instant=NativeDate.parse(fixtureDate+'T08:00:00+08:00');window.Date=class extends NativeDate{constructor(...args){super(...(args.length?args:[instant]))}static now(){return instant}}},date)
 let currentRole=role,seatRows=[{...booking}],serviceRows=[{...serviceBooking}],queueState={...queue},serviceState={...progress}
 await context.route('**/api/v1/**',async route=>{
  const request=route.request(),u=new URL(request.url()),path=u.pathname.slice('/api/v1'.length),method=request.method()
  const ok=(json,status=200)=>route.fulfill({status,json})
  if(method!=='GET'){
   const body=request.postDataJSON();writes.push({path,body})
   if(path==='/auth/reader/login'){currentRole='READER';return ok(viewer(currentRole))}
   if(path==='/reader/libraries/'+venue.slug+'/reservations'){assert.equal(body.seatId,3);assert.equal(body.startsAt,start);assert(body.requestKey);return ok({...booking,id:'new-seat'})}
   if(path==='/public/'+listing.slug+'/bookings'){assert.equal(body.serviceId,61);assert.equal(body.employeeId,71);assert(body.requestKey);return ok({...serviceBooking,id:'new-service'})}
   if(path==='/reader/reservations/seat-check/cancel'){seatRows=seatRows.map(s=>({...s,status:'CANCELLED'}));return route.fulfill({status:204})}
   if(path==='/owner/queue/queue-check/call'){queueState={...queueState,state:'CALLED'};return route.fulfill({status:204})}
   if(path==='/owner/bookings/service-check/finish'){assert.equal(body.version,1);assert(body.requestKey);serviceState={...serviceState,serviceState:'COMPLETED'};return route.fulfill({status:204})}
   return route.fulfill({status:404,json:{message:'Unexpected fixture mutation '+path}})
  }
  if(path==='/auth/csrf')return ok({headerName:'X-CSRF-TOKEN',token:'fixture-csrf'})
  if(path==='/auth/me')return currentRole?ok(viewer(currentRole)):ok({code:'UNAUTHORIZED',message:'请先登录'},401)
  if(path==='/public/libraries')return ok([venue])
  if(path==='/public/libraries/'+venue.slug)return ok(venue)
  if(path==='/public/libraries/'+venue.slug+'/slots')return ok([slot])
  if(path==='/public/libraries/'+venue.slug+'/seats')return ok(seats)
  if(path==='/public/campus/services')return ok([listing])
  if(path==='/public/'+listing.slug)return ok({name:listing.name,description:listing.description,services:[offering],discovery:listing})
  if(path==='/public/'+listing.slug+'/branding')return ok({logo:'',cover:'',address:'检查用地点',businessNote:'',bookingNote:''})
  if(path==='/public/'+listing.slug+'/employees')return ok([{id:71,name:'检查员工'}])
  if(path==='/public/'+listing.slug+'/slots')return ok([slot])
  if(path.includes('/appointment-progress'))return ok({aheadCount:0,inServiceCount:0,estimatedStartAt:start,minutesUntilStart:10,unknown:false})
  if(path==='/reader/reservations')return ok(seatRows)
  if(path==='/reader/service-bookings')return ok(serviceRows)
  if(path==='/reader/study/arrangements')return ok([])
  if(path==='/reader/service-progress')return ok([])
  if(path==='/reader/queues')return ok([])
  if(path==='/owner/overview')return ok({shop:{id:91,name:listing.name,slug:listing.slug,description:'',published:true,resourceKind:'MERCHANT',merchantState:'APPROVED',reviewNote:''},setup:{hasActiveService:true,hasBookableEmployee:true},today:[{...order,serviceState:serviceState.serviceState}]})
  if(path==='/owner/service-progress'||path==='/employee/service-progress')return ok({orders:[order],services:[offering],employees:[{id:71,name:'检查员工',active:true,serviceIds:[61],shifts:[],closedDates:[]}],config:{enabled:true,mode:'EMPLOYEE'},tickets:[queueState],bookings:[serviceState]})
  if(path==='/owner/bookings'||path==='/employee/bookings')return ok([{...order,serviceState:serviceState.serviceState}])
  return ok([])
 })
 const page=await context.newPage();page.on('pageerror',e=>errors.push(e.message))
 return {context,page}
}
async function noOverflow(page,label){assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),label+' overflows')}
try{
 await mkdir('output/ui-lumen-live',{recursive:true})
 for(const width of [1440,390,320]){
  const {context,page}=await fixture('READER',width)
  await page.goto(origin+'/libraries');await page.getByRole('link').filter({hasText:venue.name}).first().waitFor();await noOverflow(page,'libraries '+width)
  await page.getByRole('searchbox',{name:'查找空间'}).fill('无匹配名称');await page.getByRole('heading',{name:'暂未找到符合偏好的空间'}).waitFor()
  await page.getByRole('searchbox',{name:'查找空间'}).fill('');await page.getByRole('link').filter({hasText:venue.name}).first().click()
  await page.getByLabel('预约时段（北京时间）').selectOption(start)
  await page.locator('.map-seat').first().waitFor({state:'attached'})
  if(width<761)await page.locator('.mobile-booking-bar button').click()
  await page.locator('.map-seat:not([disabled])').filter({hasText:'A-03'}).click()
  assert.equal(await page.locator('.map-seat[aria-pressed="true"]').count(),1)
  assert(await page.locator('.map-seat.occupied').first().isDisabled())
  await noOverflow(page,'seat '+width)
  if(width!==320)await page.screenshot({path:`output/ui-lumen-live/fixture-seats-${width}.png`,fullPage:true})
  await (width<761?page.locator('.mobile-booking-bar button'):page.getByRole('button',{name:'确认预约',exact:true})).click()
  await page.getByText('预约成功，按预约时段使用座位即可，无需签到。').waitFor()
  await page.goto(origin+'/services');await page.getByRole('link').filter({hasText:listing.name}).first().waitFor();await noOverflow(page,'services '+width)
  await page.getByRole('link').filter({hasText:listing.name}).first().click()
  if(width<761){await page.locator('.service-option').first().click();await page.locator('.mobile-booking-bar button').click()}else await page.getByLabel('服务',{exact:true}).selectOption('61')
  await page.getByLabel('员工',{exact:true}).selectOption('71')
  await page.locator('input[name="slot"]').first().check()
  await page.getByLabel('称呼',{exact:true}).fill('界面检查')
  await page.getByLabel('联系方式',{exact:true}).fill('ui-check-contact')
  await noOverflow(page,'service booking '+width)
  await (width<761?page.locator('.mobile-booking-bar button'):page.getByRole('button',{name:'确认预约',exact:true})).click()
  await page.getByRole('heading',{name:'预约已确认'}).waitFor()
  await page.goto(origin+'/reader');await page.locator('.agenda-item').first().waitFor();await noOverflow(page,'agenda '+width)
  await page.getByRole('button',{name:'本周',exact:true}).click()
  if(width===1440){await page.locator('.lumen-week').waitFor();assert.equal(await page.locator('.week-event').count(),2);await page.locator('.week-event-seat').click();assert((await page.evaluate(()=>document.activeElement.id)).startsWith('arrangement-seat'));await page.screenshot({path:'output/ui-lumen-live/fixture-agenda-1440.png',fullPage:true})}
  if(width===390)await page.screenshot({path:'output/ui-lumen-live/fixture-agenda-390.png',fullPage:true})
  await page.locator('.agenda-item').filter({hasText:venue.name}).getByRole('button',{name:'取消预约',exact:true}).click()
  await page.getByRole('status').filter({hasText:'预约已取消'}).waitFor()
  results.push({width,checks:'directories, search, seat selection, seat submit, service submit, weekly agenda, cancellation, overflow'})
  await context.close()
 }
 const {context,page}=await fixture('',390)
 await page.goto(origin+'/reader/login?next=/reader')
 await page.getByLabel('校园账号',{exact:true}).fill('fixture-user');await page.getByLabel('密码',{exact:true}).fill('fixture-password')
 await page.getByRole('button',{name:'登录',exact:true}).click();await page.waitForURL(origin+'/reader');await context.close()
 const owner=await fixture('OWNER',1440)
 await owner.page.goto(origin+'/owner');await owner.page.locator('.stat-grid').waitFor();assert.equal(await owner.page.locator('.stat-grid>*').count(),4)
 await owner.page.getByRole('link',{name:'接待与排队',exact:true}).click();await owner.page.locator('.desk-row-active').waitFor();await noOverflow(owner.page,'merchant desktop')
 await owner.page.screenshot({path:'output/ui-lumen-live/fixture-merchant-1440.png',fullPage:true})
 await owner.page.getByRole('button',{name:'叫号',exact:true}).click();await owner.page.getByRole('status').filter({hasText:'已叫号'}).waitFor()
 owner.page.on('dialog',dialog=>dialog.accept());await owner.page.getByRole('button',{name:'结束服务',exact:true}).click();await owner.page.getByRole('status').filter({hasText:'服务已结束'}).waitFor()
 await owner.page.setViewportSize({width:320,height:844});await noOverflow(owner.page,'merchant mobile');await owner.context.close()
 assert.deepEqual(errors,[])
 await writeFile('output/ui-lumen-live/checks.json',JSON.stringify({results,login:'passed',merchant:'call/finish passed',browserErrors:errors,interceptedWrites:writes.map(w=>w.path)},null,2))
 console.log('PASS: real Vue components with mocked APIs; 1440/390/320 layouts, search, login, seat/service submit, cancel, weekly focus, merchant call/finish. No browser errors. No real records written.')
}finally{await browser.close()}
