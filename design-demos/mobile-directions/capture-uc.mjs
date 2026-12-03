import {createRequire} from 'node:module'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const b=await chromium.launch({channel:'msedge',headless:true})
try{const p=await b.newPage({viewport:{width:390,height:844},isMobile:true,hasTouch:true});try{await p.goto('https://wap.uc.cn/',{waitUntil:'commit',timeout:12000});await p.waitForTimeout(2000);await p.screenshot({path:'design-demos/mobile-directions/refs/uc.png'});console.log((await p.locator('body').innerText()).slice(0,200))}catch(e){console.log(e.message)}}finally{await b.close()}
