import {createRequire} from 'node:module'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const b=await chromium.launch({channel:'msedge',headless:true})
try {
 const c=await b.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,userAgent:'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1'})
 const results=await Promise.allSettled([['ctrip','https://m.ctrip.com/html5/'],['meituan','https://i.meituan.com/'],['qunar','https://m.qunar.com/']].map(async([name,url])=>{
 const p=await c.newPage();let error=''
 try {await p.goto(url,{waitUntil:'domcontentloaded',timeout:16000})}catch(e){error=e.message.split('\n')[0]}
 await p.waitForTimeout(2500)
 await p.screenshot({path:`design-demos/mobile-directions/refs/${name}.png`})
 console.log(JSON.stringify({name,url:p.url(),error,text:(await p.locator('body').innerText()).slice(0,850)}))
 await p.close()
 }))
 for(const r of results)if(r.status==='rejected')console.log(String(r.reason))
}finally{await b.close()}
