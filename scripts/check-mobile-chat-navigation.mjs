// Synthetic APIs only: sending, reading and account states never touch real users.
import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
import {mkdir} from 'node:fs/promises'
const {chromium}=createRequire(import.meta.url)('../.local/browser-tools/node_modules/playwright')
const origin=process.argv[2]||'http://127.0.0.1:15190'
const browser=await chromium.launch({channel:'msedge',headless:true}),errors=[]
await mkdir('output/mobile-chat-navigation',{recursive:true})
const venue={shopId:1,slug:'fixture',name:'图书馆',description:'安静学习',address:'校园学习区',spaceType:'LIBRARY',quietLevel:'QUIET',cover:'',seatCount:12,windowCount:6,powerCount:6,floors:'1',openMinute:480,closeMinute:1320,slotMinutes:60}
const slot={startsAt:'2030-06-03T14:00:00+08:00',endsAt:'2030-06-03T15:00:00+08:00'}
async function fixture(width,role='READER',theme='purple'){
 const context=await browser.newContext({viewport:{width,height:844},reducedMotion:'reduce'})
 await context.addInitScript(theme=>{sessionStorage.setItem('youyue.home-entered','yes');localStorage.setItem('campus-booking.theme',theme);const D=Date,t=D.parse('2030-06-03T08:00:00+08:00');window.Date=class extends D{constructor(...args){super(...(args.length?args:[t]))}static now(){return t}}},theme)
 let messages=[{id:1,body:'hi',mine:true,createdAt:slot.startsAt},{id:2,body:'hi',mine:false,createdAt:slot.startsAt}],sends=[]
 await context.route('**/api/v1/**',r=>{
 const req=r.request(),path=new URL(req.url()).pathname.slice(7),ok=json=>r.fulfill({json})
 if(path==='/auth/me')return role?ok({role,readerId:1,shopId:1,username:'zzy'}):r.fulfill({status:401,json:{message:'请先登录'}})
 if(path==='/auth/csrf')return ok({headerName:'X-CSRF-TOKEN',token:'fixture'})
 if(path==='/reader/social/preferences')return ok({nickname:'同学',chatEnabled:true})
 if(path==='/reader/social/chats')return ok([{id:'chat',status:'ACCEPTED',resolutionReason:null,incoming:false,nickname:'同馆读者',unread:0,venueSlug:'fixture',venueName:'图书馆',context:'VENUE'}])
 if(path==='/reader/social/chats/chat/messages'){
 if(req.method()==='POST'){const body=req.postDataJSON();sends.push(body);messages.push({id:messages.length+1,body:body.body,mine:true,createdAt:slot.startsAt});return ok(messages.at(-1))}return ok(messages)
 }
 if(path==='/reader/social/chats/chat/seen')return ok({})
 if(path==='/reader/service-notices')return ok([{id:1,body:'服务预约提醒',seen:true,createdAt:slot.startsAt}])
 if(path==='/reader/groups/notifications')return ok([{id:1,groupId:'fixture',body:'组队通知',seen:true,createdAt:slot.startsAt}])
 if(path.startsWith('/reader/study/profile'))return ok({publicId:'reader',nickname:'同学',goals:[],venueSlugs:[],discoverable:false,weekStart:'2030-06-03',dayStart:480,dayEnd:1320,busy:[]})
 if(['/reader/social/reminders','/reader/social/sent-reminders','/reader/reservations','/reader/groups','/reader/study/arrangements','/reader/queues','/reader/service-bookings','/reader/service-progress'].includes(path))return ok([])
 if(path==='/public/libraries')return ok([venue])
 if(path==='/public/campus/services')return ok([])
 if(path==='/public/libraries/fixture')return ok(venue)
 if(path==='/public/fixture')return ok({id:1,name:'小帅小美补习店',description:'线上补习',services:[{id:1,name:'补习',durationMinutes:60,priceMode:'FIXED',priceCents:10000}]})
 if(path.endsWith('/branding'))return ok({theme:'forest',address:'线上',businessNote:'',bookingNote:'选择服务后继续选择时间。',cover:'',logo:''})
 if(path.endsWith('/employees'))return ok([{id:1,name:'老师'}])
 if(path.endsWith('/slots'))return ok([slot])
 if(path.endsWith('/reviews'))return ok([])
 return r.fulfill({status:404,json:{message:'模拟页面暂无数据'}})
 })
 const page=await context.newPage();page.setDefaultTimeout(10000);page.on('pageerror',e=>errors.push(e.message))
 return {context,page,get sends(){return sends},long(){messages=Array.from({length:60},(_,i)=>({id:i+1,body:'这是一条用于检查长会话滚动与布局的消息 '+i,mine:i%2===0,createdAt:slot.startsAt}))}}
}
async function anchored(page){
 await page.waitForFunction(()=>{const n=document.querySelector('.mobile-bottom-nav');return n&&n.getBoundingClientRect().height>0&&getComputedStyle(n).position==='fixed'})
 const n=await page.locator('.mobile-bottom-nav').boundingBox();assert(Math.abs(n.y+n.height-844)<2,'navigation must stay on viewport bottom')
 assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'page overflow')
 return n
}
try{
 for(const width of [320,390,414]){
 const f=await fixture(width),{page}=f
 await page.goto(origin+'/reader/messages?chat=chat');await page.locator('.chat-bubble').nth(1).waitFor()
 const nav=await anchored(page),compose=await page.locator('.chat-compose').boundingBox(),history=await page.locator('.chat-history').boundingBox()
 assert(compose.y+compose.height<=nav.y+1,'composer overlaps navigation');assert(history.y+history.height<=compose.y+1,'messages overlap composer')
 assert.equal(await page.locator('.message-notifications:visible').count(),0);assert.equal(await page.locator('.conversation-heading:visible').count(),0)
 assert(await page.evaluate(()=>document.documentElement.scrollHeight<=innerHeight+2),'chat should scroll inside its history')
 await page.screenshot({path:`output/mobile-chat-navigation/chat-${width}.png`,fullPage:true})
 await page.getByLabel('聊天消息',{exact:true}).fill('你好');await page.locator('.chat-compose button').click();await page.locator('.chat-bubble').filter({hasText:'你好'}).waitFor();assert.equal(f.sends.length,1);assert.equal(f.sends[0].body,'你好');assert(f.sends[0].requestKey)
 await page.getByLabel('会话操作',{exact:true}).click();await page.getByRole('button',{name:'结束会话',exact:true}).waitFor();assert(await page.getByRole('button',{name:'屏蔽对方',exact:true}).isVisible());assert(await page.getByRole('link',{name:'邀请一起约时间',exact:true}).isVisible())
 await page.getByLabel('会话操作',{exact:true}).click()
 await page.locator('.mobile-page-title .back-button').click();await page.waitForURL(u=>!u.searchParams.has('chat'));await page.locator('.message-notifications').first().waitFor()
 const cards=await page.locator('.message-notifications').all();const first=await cards[0].boundingBox(),second=await cards[1].boundingBox();assert(second.y-first.y-first.height>=10,'notification panels touch')
 await page.locator('.social-thread').first().click();await page.locator('.chat-bubble').nth(1).waitFor()
 f.long();await page.reload();await page.locator('.chat-bubble').nth(59).waitFor()
 assert(await page.locator('.chat-history').evaluate(e=>e.scrollHeight>e.clientHeight),'long history should scroll internally')
 await page.getByLabel('聊天消息',{exact:true}).focus()
 await page.evaluate(()=>{Object.defineProperty(visualViewport,'height',{configurable:true,get:()=>innerHeight-300});Object.defineProperty(visualViewport,'offsetTop',{configurable:true,get:()=>0});visualViewport.dispatchEvent(new Event('resize'))})
 await page.waitForFunction(()=>document.querySelector('.app-shell').classList.contains('keyboard-open'))
 assert.equal(await page.locator('.mobile-bottom-nav').isVisible(),false)
 const keyboardCompose=await page.locator('.chat-compose').boundingBox();assert(keyboardCompose.y+keyboardCompose.height<=544+1,'composer covered by keyboard')
 await page.getByLabel('聊天消息',{exact:true}).blur();await page.evaluate(()=>{delete visualViewport.height;delete visualViewport.offsetTop;visualViewport.dispatchEvent(new Event('resize'))});await anchored(page)
 for(const [path,current] of [['/reader/timetable','/reader'],['/reader/study','/reader/study'],['/reader/groups/missing','/reader/study'],['/reader/recruitments/missing','/reader/study'],['/library/fixture','/libraries'],['/library/fixture/social','/libraries'],['/s/fixture','/services'],['/queue/missing','/services']]){
 await page.goto(origin+path);await page.locator('main').waitFor();const n=await anchored(page);assert.equal(await page.locator('.mobile-bottom-nav [aria-current="page"]').getAttribute('href'),current)
 if(path==='/s/fixture'||path==='/library/fixture'){
 await page.locator('.mobile-booking-bar').waitFor();const b=await page.locator('.mobile-booking-bar').boundingBox();assert(b.y+b.height<=n.y+1,'booking bar overlaps navigation')
 }
 await page.evaluate(()=>{const spacer=document.createElement('div');spacer.style.height='1600px';document.querySelector('main').append(spacer);scrollTo(0,1600)});await anchored(page)
 }
 console.log(`PASS ${width}: chat layout, sending, options, long history, keyboard simulation, subpage navigation and booking bars`)
 await f.context.close()
 }
 const guest=await fixture(390,null);for(const path of ['/welcome','/reader/login','/reader/register']){await guest.page.goto(origin+path);await guest.page.locator('main:visible').waitFor();assert.equal(await guest.page.locator('.mobile-bottom-nav').count(),0)}await guest.context.close()
 const owner=await fixture(390,'OWNER');await owner.page.goto(origin+'/services');await owner.page.locator('main').waitFor();assert.equal(await owner.page.locator('.mobile-bottom-nav').count(),0);await owner.context.close()
 const desktop=await fixture(1440);await desktop.page.goto(origin+'/reader/messages?chat=chat');await desktop.page.locator('.chat-bubble').nth(1).waitFor();assert(await desktop.page.locator('.conversation-heading').isVisible());assert.equal(await desktop.page.locator('.mobile-bottom-nav').isVisible(),false);await desktop.context.close()
 assert.deepEqual(errors,[]);console.log('PASS: auth/intro/merchant exclusions, desktop chat, no page errors. Keyboard check is simulated, not an iOS device test.')
}finally{await browser.close()}
