import {createRequire} from 'node:module'
import {writeFile} from 'node:fs/promises'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const root='D:/商家自助预约平台/design-demos/mobile-subtraction'
const sample={spaces:await(await fetch('http://127.0.0.1:15190/api/v1/public/libraries')).json(),services:await(await fetch('http://127.0.0.1:15190/api/v1/public/campus/services')).json()}
await writeFile(root+'/public-listings.json',JSON.stringify(sample,null,2))
const browser=await chromium.launch({channel:'msedge',headless:true})
try{
 const c=await browser.newContext({viewport:{width:390,height:844},reducedMotion:'reduce'})
 await c.addInitScript(()=>sessionStorage.setItem('youyue.home-entered','yes'))
 await c.route('**/api/v1/**',r=>{const path=new URL(r.request().url()).pathname.slice(7);if(path.startsWith('/public/'))return r.continue();if(path==='/auth/me')return r.fulfill({json:{role:'READER',readerId:1,username:'zzy'}});return r.fulfill({json:[]})})
 const page=await c.newPage();await page.goto('http://127.0.0.1:15190/');await page.locator('.mobile-catalog-item').first().waitFor();await page.screenshot({path:root+'/current-home.png'})
 console.log('Saved current home and read-only public listing snapshot.')
}finally{await browser.close()}
