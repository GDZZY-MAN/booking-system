import {createRequire} from 'node:module'
import assert from 'node:assert/strict'
const {chromium}=createRequire(import.meta.url)('../../.local/browser-tools/node_modules/playwright')
const b=await chromium.launch({channel:'msedge',headless:true})
try{const p=await b.newPage({viewport:{width:390,height:844},isMobile:true,hasTouch:true});await p.goto('http://10.154.76.240:15200/');assert.equal(await p.locator('.screen').count(),1);assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));await p.locator('[data-tab="service"]').click();assert(await p.locator('[data-pane="service"]').isVisible());console.log('PASS: standalone mobile preview and service switch')}finally{await b.close()}
