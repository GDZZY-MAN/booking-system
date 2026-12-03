import {createRequire} from 'node:module'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const b=await chromium.launch({channel:'msedge',headless:true})
try {
 const c=await b.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,userAgent:'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1'})
 for(const [name,url] of [['baidu','https://m.baidu.com/'],['uc','https://wap.uc.cn/']]) {
 const p=await c.newPage()
 try{await p.goto(url,{waitUntil:'domcontentloaded',timeout:18000});await p.waitForTimeout(2000);await p.screenshot({path:`design-demos/mobile-directions/refs/${name}.png`});console.log(name,p.url(),(await p.locator('body').innerText()).slice(0,150))}catch(e){console.log(name,e.message)}
 await p.close()
 }
}finally{await b.close()}
