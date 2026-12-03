import {createRequire} from 'node:module'
import {pathToFileURL} from 'node:url'
import {readFile,writeFile} from 'node:fs/promises'
import assert from 'node:assert/strict'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const root='D:/商家自助预约平台/design-demos/mobile-directions'
const b=await chromium.launch({channel:'msedge',headless:true})
try{
 const p=await b.newPage({viewport:{width:1170,height:1200},deviceScaleFactor:1})
 const errors=[];p.on('pageerror',e=>errors.push(e.message))
 await p.goto(pathToFileURL(root+'/thumbs.html').href);await p.screenshot({path:root+'/thumbs.png',fullPage:true})
 for(let i=1;i<=3;i++) {
 await p.setViewportSize({width:940,height:1060});await p.goto(pathToFileURL(root+`/dir-${i}.html`).href);await p.evaluate(()=>document.fonts.ready)
 assert.equal(await p.locator('.screen').count(),2)
 for(const image of await p.locator('img').all())assert(await image.evaluate(el=>el.complete&&el.naturalWidth>0),'image not loaded')
 await p.screenshot({path:root+`/dir-${i}.png`,fullPage:true})
 await p.locator('.home').screenshot({path:root+`/home-${i}.png`})
 await p.locator('.welcome').screenshot({path:root+`/welcome-${i}.png`})
 const geometry=await p.locator('.screen').evaluateAll(els=>els.map(s=>({mainClient:s.querySelector('main').clientWidth,mainScroll:s.querySelector('main').scrollWidth,screenHeight:s.clientHeight})))
 assert(geometry.every(x=>x.mainClient>=x.mainScroll),'horizontal overflow')
 await p.locator('.home .bottom button').nth(1).click();assert(await p.locator('.home .bottom button').nth(1).evaluate(e=>e.classList.contains('active')))
 await p.locator('.home .bottom button').nth(0).click()
 await p.locator('.welcome-cta a').click();assert(await p.locator('#home').evaluate(e=>e===document.activeElement))
 console.log(`PASS direction ${i}: images, layout, tab feedback, intro-to-home navigation`)
 }
 const names=['A · 轻量门户','B · 任务直达','C · 沉浸清单']
 const notes=['搜索 + 集中入口，像熟悉的手机门户','双主操作 + 辅助列表，预约任务更突出','深色场景 + 纵向清单，保留校园氛围']
 const images=await Promise.all([1,2,3].map(async i=>'data:image/png;base64,'+(await readFile(root+`/home-${i}.png`)).toString('base64')))
 const html=`<!doctype html><html lang="zh-CN"><meta charset="utf-8"><title>时宜手机布局方向对比</title><style>*{box-sizing:border-box}body{margin:0;padding:40px;background:#e9ebef;color:#252732;font-family:-apple-system,"Microsoft YaHei UI",sans-serif}header{display:flex;justify-content:space-between;align-items:end;margin-bottom:30px}h1{font-size:32px;margin:0 0 10px;letter-spacing:-.03em}p{font-size:15px;color:#5a5f6d;margin:0}header>span{font-size:13px;color:#646a77}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:28px}h2{font-size:22px;margin:0 0 8px}.grid p{font-size:13px;line-height:1.7;min-height:44px}.grid img{display:block;width:100%;border:1px solid #d2d6df}footer{display:flex;justify-content:space-between;margin-top:24px;font-size:13px;color:#626877}.recommended{display:inline-block;padding:4px 8px;border:1px solid #b9b0e8;border-radius:6px;font-size:12px;color:#5945b5;vertical-align:middle;margin-left:8px}</style><header><div><h1>把手机首页，做得更顺手。</h1><p>时宜 · 三种布局方向预览</p></div><span>仅做设计预览 · 正式页面保持现状</span></header><div class="grid">${images.map((src,i)=>`<section><h2>${names[i]}${i===0?'<span class="recommended">推荐</span>':''}</h2><p>${notes[i]}</p><img src="${src}" alt="${names[i]}首页预览"/></section>`).join('')}</div><footer><span>共用时宜标识、已有校园场景与功能入口。</span><span>每版另附介绍页，与首页使用同一视觉体系。</span></footer></html>`
 await writeFile(root+'/comparison.html',html)
 await p.setViewportSize({width:1320,height:1100});await p.goto(pathToFileURL(root+'/comparison.html').href);await p.screenshot({path:root+'/comparison.png',fullPage:true})
 assert.deepEqual(errors,[])
}finally{await b.close()}
