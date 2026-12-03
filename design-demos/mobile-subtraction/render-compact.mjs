import {createRequire} from 'node:module'
import {pathToFileURL} from 'node:url'
import assert from 'node:assert/strict'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const root='D:/商家自助预约平台/design-demos/mobile-subtraction'
const b=await chromium.launch({channel:'msedge',headless:true})
try {
 const page=await b.newPage({viewport:{width:930,height:1120}})
 await page.goto(pathToFileURL(root+'/compact-entry.html').href);await page.evaluate(()=>document.fonts.ready)
 assert(await page.locator('.screen main').evaluate(e=>e.scrollWidth<=e.clientWidth))
 await page.locator('.screen').screenshot({path:root+'/compact-entry-home.png'})
 await page.screenshot({path:root+'/compact-entry-comparison.png',fullPage:true})
 await page.locator('[data-tab="service"]').click()
 assert(await page.locator('[data-pane="service"]').isVisible())
 await page.locator('.screen').screenshot({path:root+'/compact-entry-service.png'})
 console.log('Rendered compact-entry home, service state, and before/after comparison.')
} finally {await b.close()}
