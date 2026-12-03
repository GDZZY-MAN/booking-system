import {createRequire} from 'node:module'
import {pathToFileURL} from 'node:url'
import {readFile,writeFile} from 'node:fs/promises'
import assert from 'node:assert/strict'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const root='D:/商家自助预约平台/design-demos/booking-mobile-v2'
const browser=await chromium.launch({channel:'msedge',headless:true})
try {
 const page=await browser.newPage({viewport:{width:1370,height:1080}})
 const errors=[];page.on('pageerror',e=>errors.push(e.message))
 for(let i=1;i<=3;i++) {
 await page.goto(pathToFileURL(root+`/dir-${i}.html`).href);await page.evaluate(()=>document.fonts.ready)
 const geom=await page.locator('.screen').evaluateAll(es=>es.map(s=>({width:s.clientWidth,scroll:s.scrollWidth,main:s.querySelector('main').clientWidth,mainScroll:s.querySelector('main').scrollWidth})))
 assert(geom.every(g=>g.width>=g.scroll&&g.main>=g.mainScroll),'overflow')
 for(const img of await page.locator('img').all())assert(await img.evaluate(e=>e.complete&&e.naturalWidth>0))
 await page.screenshot({path:root+`/dir-${i}.png`,fullPage:true})
 await page.locator('.home').screenshot({path:root+`/home-${i}.png`})
 await page.locator('.intro').screenshot({path:root+`/intro-${i}.png`})
 if(i===2)await page.locator('.booking').screenshot({path:root+'/booking.png'})
 await page.locator('.home .catalog [data-tab="service"]').click()
 await page.locator('.home .catalog [data-pane="service"] .listing').waitFor({state:'visible'})
 await page.locator('.home .catalog [data-tab="space"]').click()
 await page.locator('.home .bottom button').nth(1).click();assert(await page.locator('.home .bottom button').nth(1).evaluate(e=>e.classList.contains('active')))
 await page.locator('.intro-action a').click();assert(await page.locator('#home').evaluate(e=>e===document.activeElement))
 console.log(`PASS ${i}: images, overflow, booking category tabs, bottom navigation, intro link`)
 }
 await page.setViewportSize({width:1140,height:1300});await page.goto(pathToFileURL(root+'/thumbs.html').href);await page.screenshot({path:root+'/thumbs.png',fullPage:true})
 const images=await Promise.all([1,2,3].map(async i=>'data:image/png;base64,'+(await readFile(root+`/home-${i}.png`)).toString('base64')))
 const names=['A 表单优先','B 紧凑预约首页（推荐）','C 纵向任务清单']
 const desc=['类型、场馆与日期集中查询','两项主要预约 + 两项辅助入口','清单直接进入各项功能']
 const html=`<!doctype html><html lang="zh-CN"><meta charset="utf-8"><title>三种预约入口排列</title><style>*{box-sizing:border-box}body{margin:0;padding:36px;background:#e9edf3;color:#293140;font-family:-apple-system,'Microsoft YaHei UI',sans-serif}h1{font-size:30px;margin:0 0 10px}header p{font-size:14px;color:#5d687a;margin:0 0 28px}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:28px}h2{font-size:20px;margin:0 0 8px}.grid p{font-size:13px;color:#5d687a;margin:0 0 14px}.grid img{display:block;width:100%;border:1px solid #d8dce5}footer{font-size:13px;color:#5d687a;margin-top:22px}</style><header><h1>围绕预约任务，重新组织手机首页</h1><p>参考携程、去哪儿、美团官方商店当前公开截图，按时宜的业务规模重新取舍。</p></header><div class="grid">${images.map((src,i)=>`<section><h2>${names[i]}</h2><p>${desc[i]}</p><img src="${src}" alt="${names[i]}"/></section>`).join('')}</div><footer>预览只比较布局；商店图不等于 App 最新版本实机。正式页面保持现状。</footer></html>`
 await writeFile(root+'/comparison.html',html);await page.setViewportSize({width:1320,height:1100});await page.goto(pathToFileURL(root+'/comparison.html').href);await page.screenshot({path:root+'/comparison.png',fullPage:true})
 assert.deepEqual(errors,[])
}finally{await browser.close()}
