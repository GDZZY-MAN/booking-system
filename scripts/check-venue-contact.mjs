// Synthetic APIs only: no real reservations, messages or invitations are changed.
import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
import {mkdir} from 'node:fs/promises'
const require=createRequire(import.meta.url)
const {chromium}=require('../.local/browser-tools/node_modules/playwright')
const browser=await chromium.launch({channel:'msedge',headless:true})
const origin=process.argv[2]||'http://127.0.0.1:15173'
const errors=[]
const at=(time,day='2032-06-02')=>`${day}T${time}:00+08:00`
await mkdir('output/venue-contact',{recursive:true})
async function fixture(width) {
 const context=await browser.newContext({viewport:{width,height:1000},reducedMotion:'reduce'})
 await context.addInitScript(()=>{
  sessionStorage.setItem('youyue.home-entered','yes')
  const NativeDate=Date,instant=NativeDate.parse('2032-06-01T08:00:00+08:00')
  window.Date=class extends NativeDate{constructor(...args){super(...(args.length?args:[instant]))}static now(){return instant}}
 })
 let mine={id:'own-reservation',slug:'overlap-fixture',venueName:'馆内交流检查馆',seatLabel:'A01',area:'一区',startsAt:at('11:00'),endsAt:at('14:00'),status:'RESERVED',groupId:null}
 const seat=(id,label,nickname,reservationId,start,end,floor=1,chatEnabled=true)=>({id,label,nickname,reservationId,startsAt:start,endsAt:end,area:floor===1?'一楼阅览区':'二楼靠窗区',floor,mapRow:1,mapColumn:id,available:true,nearWindow:true,powerOutlet:true,chatEnabled,remindersEnabled:false,chatId:null,chatStatus:null})
 let rows=[
  seat(1,'A01',null,null,null,null),
  seat(2,'A12','晚风','first-reader',at('11:00'),at('12:00')),
  seat(2,'A12','小舟','second-reader',at('12:00'),at('13:00')),
  seat(3,'B08','半程读者','partial-reader',at('13:00'),at('16:00'),2),
  seat(4,'B09','安静读者','quiet-reader',at('11:00'),at('14:00'),2,false),
  // Deliberately stale server rows must also be excluded by the page's current reservation context.
  seat(5,'A13','错开读者','boundary-reader',at('14:00'),at('17:00')),
  seat(6,'A14','另一天读者','other-day-reader',at('11:00','2032-06-03'),at('14:00','2032-06-03')),
 ]
 rows[0]={...rows[0],available:false,chatEnabled:false}
 let invitations=[],rejectNext=false,sourceExists=true
 await context.route('**/api/v1/**',async route=>{
  const req=route.request(),path=new URL(req.url()).pathname.slice(7)
  const ok=json=>route.fulfill({json})
  if(path==='/auth/me')return ok({role:'READER',readerId:1,username:'overlap-reader',shopId:0})
  if(path==='/auth/csrf')return ok({headerName:'X-CSRF-TOKEN',token:'fixture'})
  if(path==='/reader/reservations')return ok(sourceExists?[mine]:[])
  if(path==='/reader/social/venues/overlap-fixture/seats')return sourceExists?ok(rows):route.fulfill({status:409,json:{code:'RESERVATION_REQUIRED',message:'请先预约本场所座位，预约成功即可选择聊天对象。'}})
  if(path.endsWith('/invitations')) {
   const body=req.postDataJSON();invitations.push(body)
   if(rejectNext){rejectNext=false;rows=rows.map(row=>row.reservationId===body.reservationId?{...row,startsAt:at('08:00'),endsAt:at('11:00')}:row);return route.fulfill({status:409,json:{code:'RESERVATION_NOT_OVERLAPPING',message:'双方预约时间没有交集，请刷新后重新选择。'}})}
   return ok({id:'chat-overlap',status:'PENDING',incoming:false,nickname:'同馆读者',unread:0,venueSlug:'overlap-fixture',venueName:mine.venueName,context:'VENUE'})
  }
  if(path==='/reader/social/chats')return ok([])
  if(path.endsWith('/preferences'))return ok({nickname:'我',chatEnabled:true})
  return ok([])
 })
 const page=await context.newPage();page.on('pageerror',issue=>errors.push(issue.message))
 return {page,context,get invitations(){return invitations},reject(){rejectNext=true},disableAll(){rows=rows.map(row=>({...row,chatEnabled:false}))},cancelSource(){sourceExists=false}}
}
const noOverflow=async page=>assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'page overflow')
try {
 for(const width of [1440,390,320]) {
  const f=await fixture(width),{page}=f
  await page.goto(origin+'/library/overlap-fixture/social')
  await page.getByRole('heading',{name:'可联系读者',exact:true}).waitFor()
  assert.equal(await page.locator('.contact-card').count(),3)
  assert.equal(await page.getByLabel('查看预约时段').count(),0)
  assert.equal(await page.getByText('错开读者',{exact:true}).count(),0)
  assert.equal(await page.getByText('另一天读者',{exact:true}).count(),0)
  await page.getByLabel('查找读者').fill('B08')
  assert.equal(await page.locator('.contact-card').count(),1)
  await page.getByRole('button',{name:'选择 半程读者，B08',exact:true}).click()
  await page.locator('aside').getByText('共同在馆：13:00–14:00',{exact:true}).waitFor()
  await page.getByRole('tab',{name:'座位图选人',exact:true}).click()
  assert.equal(await page.getByRole('button',{name:'2F',exact:true}).getAttribute('aria-pressed'),'true')
  await page.locator('.map-seat.chosen').filter({hasText:'B08'}).waitFor()
  await page.getByRole('button',{name:/B09.*可联系/}).click()
  assert(await page.getByRole('button',{name:'暂不接收聊天邀请',exact:true}).isDisabled())
  await page.getByText('发送礼貌提醒',{exact:true}).click()
  assert(await page.getByRole('button',{name:'确认发送匿名提醒',exact:true}).isDisabled())
  await page.getByRole('button',{name:'1F',exact:true}).click()
  assert(await page.getByRole('button',{name:/A13.*暂不可联系/}).isDisabled())
  assert(await page.getByRole('button',{name:/A14.*暂不可联系/}).isDisabled())
  await page.getByRole('button',{name:/A12.*可联系/}).click()
  await page.getByRole('heading',{name:'选择该座位的读者',exact:true}).waitFor()
  assert.equal(await page.locator('.seat-reader-options button').count(),2)
  assert.equal(await page.getByRole('button',{name:'发送聊天邀请',exact:true}).count(),0)
  await noOverflow(page)
  if(width!==320)await page.screenshot({path:`output/venue-contact/map-pick-${width}.png`,fullPage:true})
  const choice=page.locator('.seat-reader-option').filter({hasText:'小舟'})
  await choice.focus();await page.keyboard.press('Enter')
  await page.locator('aside').getByRole('heading',{name:'小舟',exact:true}).waitFor()
  await page.getByRole('button',{name:'发送聊天邀请',exact:true}).click()
  await page.getByRole('status').filter({hasText:'邀请已发送'}).waitFor()
  assert.deepEqual(f.invitations.at(-1),{seatId:2,reservationId:'second-reader'})
  await page.getByRole('tab',{name:/读者列表/}).focus();await page.keyboard.press('Home')
  await page.getByLabel('查找读者').fill('')
  assert.equal(await page.locator('.contact-card.selected').getByText('小舟',{exact:true}).count(),1)
  await noOverflow(page)
  if(width!==320)await page.screenshot({path:`output/venue-contact/readers-${width}.png`,fullPage:true})
  // A new invitation to a changed reservation is rejected and the page refreshes stale selections.
  await page.getByRole('button',{name:'选择 晚风，A12',exact:true}).click()
  f.reject()
  await page.getByRole('button',{name:'发送聊天邀请',exact:true}).click()
  await page.getByRole('alert').filter({hasText:'双方预约时间没有交集'}).waitFor()
  assert.equal(await page.locator('.contact-card').count(),2)
  assert.equal(await page.locator('.contact-card.selected').count(),0)
  assert.equal(await page.getByRole('button',{name:'发送聊天邀请',exact:true}).count(),0)
  assert.deepEqual(f.invitations.at(-1),{seatId:2,reservationId:'first-reader'})
  await page.getByRole('button',{name:'刷新预约座位',exact:true}).click()
  await page.getByRole('heading',{name:'先选择聊天对象',exact:true}).waitFor()
  await page.getByRole('tab',{name:/读者列表/}).focus();await page.keyboard.press('ArrowRight')
  assert.equal(await page.getByRole('tab',{name:'座位图选人',exact:true}).getAttribute('aria-selected'),'true')
  await page.keyboard.press('Home')
  f.disableAll()
  await page.getByRole('button',{name:'刷新预约座位',exact:true}).click()
  await page.getByText('暂时没有预约时间与你重叠的可联系读者。',{exact:true}).waitFor()
  assert.equal(await page.locator('.contact-card').count(),0)
  f.cancelSource()
  await page.getByRole('button',{name:'刷新预约座位',exact:true}).click()
  await page.getByRole('alert').filter({hasText:'请先预约本场所座位'}).waitFor()
  assert.equal(await page.locator('.contact-browser, .seat-reader-options').count(),0)
  await noOverflow(page)
  await f.context.close()
 }
 assert.deepEqual(errors,[])
 console.log('PASS: overlapping reservation scope, hidden non-overlap dates/boundaries, common-time labels, search, seat reader picker, exact invitation target, quiet preferences, stale selection refresh, keyboard tabs, empty/cancelled states and 1440/390/320 layouts.')
}finally {await browser.close()}
