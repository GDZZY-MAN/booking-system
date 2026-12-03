import {createRequire} from 'node:module'
import {pathToFileURL} from 'node:url'
import {readFile,writeFile} from 'node:fs/promises'
import assert from 'node:assert/strict'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const root='D:/商家自助预约平台/design-demos/mobile-subtraction'
const browser=await chromium.launch({channel:'msedge',headless:true})
try{
 const page=await browser.newPage({viewport:{width:930,height:1120}}),errors=[];page.on('pageerror',e=>errors.push(e.message))
 for(let i=1;i<=3;i++){
 await page.goto(pathToFileURL(root+`/dir-${i}.html`).href);await page.evaluate(()=>document.fonts.ready)
 assert(await page.locator('.screen main').evaluate(e=>e.scrollWidth<=e.clientWidth),'overflow')
 assert(await page.locator('.screen .listing').count()>0)
 await page.screenshot({path:root+`/dir-${i}.png`,fullPage:true});await page.locator('.screen').screenshot({path:root+`/home-${i}.png`})
 if(i===2){await page.locator('[data-tab="service"]').click();assert.equal(await page.locator('[data-pane="service"]').isVisible(),true)}
 console.log(`PASS subtraction ${i}: image render, real listing content, no overflow`)
 }
 const imgs=await Promise.all([1,2,3].map(async i=>'data:image/png;base64,'+(await readFile(root+`/home-${i}.png`)).toString('base64')))
 const titles=['A 内容直接呈现（推荐）','B 保留紧凑双入口','C 保留一行快捷功能']
 const html=`<!doctype html><meta charset="utf-8"><style>*{box-sizing:border-box}body{margin:0;padding:36px;background:#eceef2;color:#252733;font-family:-apple-system,'Microsoft YaHei UI',sans-serif}h1{font-size:28px;margin:0 0 10px}header p{font-size:14px;color:#606574;line-height:1.7;margin:0 0 26px}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:28px}h2{font-size:19px;margin:0 0 14px}img{display:block;width:100%;border:1px solid #dddfe7}footer{font-size:13px;color:#606574;margin-top:20px}</style><header><h1>首页做减法：让预约对象先被看见</h1><p>去掉宣传图、重复口号和层层卡片。保留搜索、真实列表和固定底部导航。</p></header><div class="grid">${imgs.map((src,i)=>`<section><h2>${titles[i]}</h2><img src="${src}" alt="${titles[i]}"/></section>`).join('')}</div><footer>这是预览，正式首页尚未应用。消息页和子页面导航修复已落到代码中。</footer>`
 await writeFile(root+'/comparison.html',html);await page.setViewportSize({width:1320,height:1120});await page.goto(pathToFileURL(root+'/comparison.html').href);await page.screenshot({path:root+'/comparison.png',fullPage:true})
 assert.deepEqual(errors,[])
}finally{await browser.close()}
