import {createRequire} from 'node:module'
import {writeFile} from 'node:fs/promises'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const b=await chromium.launch({channel:'msedge',headless:true})
try{
 const results=await Promise.allSettled([['qunar',395096736],['meituan',423084029]].map(async([name,id])=>{
 const p=await b.newPage();await p.goto('https://apps.apple.com/cn/app/id'+id,{waitUntil:'domcontentloaded',timeout:20000})
 const data=await p.evaluate(()=>({title:document.title,ld:[...document.querySelectorAll('script[type="application/ld+json"]')].map(x=>x.textContent),sources:[...document.querySelectorAll('picture source')].map(x=>x.srcset),images:[...document.images].map(x=>({src:x.currentSrc||x.src,alt:x.alt})),text:document.body.innerText.slice(-9000)}))
 await writeFile(`design-demos/booking-mobile-v2/refs/${name}-store.json`,JSON.stringify(data,null,2))
 console.log(JSON.stringify({name,title:data.title,ld:data.ld,sources:data.sources.slice(0,5),images:data.images.slice(0,8)}))
 await p.close()
 }))
 for(const r of results)if(r.status==='rejected')console.log(String(r.reason))
}finally{await b.close()}
