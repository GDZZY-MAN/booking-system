// Isolated public-page fixtures; no real accounts or reservations are changed.
const {chromium}=require(process.env.BOOKING_PLAYWRIGHT_PATH || '../.local/browser-tools/node_modules/playwright');
const fs=require('fs'),assert=require('assert/strict');
(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true});
 const origin=(process.argv[2]||'http://127.0.0.1:15173').replace(/\/$/,'');
 const out='output/scene-fusion';fs.mkdirSync(out,{recursive:true});const checks=[],errors=[];
 const themes=['purple','terra','indigo','butter','warm-purple','night-purple'];
 for(const width of [320,390,1024,1440,1920]){
  const c=await browser.newContext({viewport:{width,height:width<761?844:900},reducedMotion:'reduce'});
  await c.addInitScript(()=>sessionStorage.setItem('youyue.home-entered','yes'));
  await c.route('**/api/v1/**',r=>r.fulfill({status:r.request().url().endsWith('/auth/me')?401:200,json:r.request().url().endsWith('/auth/me')?{message:'请先登录'}:[]}));
  const p=await c.newPage();p.on('pageerror',e=>errors.push(e.message));
  for(const theme of themes){
   await p.goto(origin+'/');await p.evaluate(t=>{localStorage.setItem('campus-booking.theme',t)},theme);await p.reload();
   for(const page of ['home','welcome']){
    if(page==='welcome')await p.goto(origin+'/welcome');
    await p.waitForLoadState('networkidle');await p.locator('.library-scene img').evaluate(img=>img.decode());
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth+1),false,`${page} ${width} ${theme} overflow`);
    const info=await p.evaluate(()=>{const scene=document.querySelector('.library-scene'),copy=document.querySelector('.lumen-hero-copy,.welcome-copy'),image=scene.querySelector('img'),sr=scene.getBoundingClientRect(),cr=copy.getBoundingClientRect();return{source:image.getAttribute('src'),sceneTop:sr.y,copyBottom:cr.bottom,mask:getComputedStyle(image).maskImage,copyTop:cr.y,headerBottom:document.querySelector('header').getBoundingClientRect().bottom}});
    assert(info.source.includes(['purple','night-purple'].includes(theme)?'night.webp':'day.webp'));
    if(width<761)assert(info.sceneTop>=info.copyBottom-1,'mobile actions precede scene');
    if(page==='welcome')assert(info.copyTop-info.headerBottom<140,'welcome does not vertically float halfway down the screen');
    const action=p.locator(page==='home'?'.lumen-button-light':'.welcome-enter');
    const hit=await action.evaluate(el=>{const r=el.getBoundingClientRect();return el.contains(document.elementFromPoint(r.x+r.width/2,r.y+r.height/2))});assert(hit,'scene must not intercept the main action');
    await p.screenshot({path:`${out}/${page}-${theme}-${width}.png`,fullPage:true,animations:'disabled'});checks.push({page,theme,width,...info});
   }
  }
  await c.close();
 }
 await browser.close();assert.deepEqual(errors,[]);fs.writeFileSync(out+'/checks.json',JSON.stringify({checks,errors},null,2));console.log('PASS: '+checks.length+' homepage/welcome screenshots; six tones, five widths, mobile action order, welcome spacing and hit targets.');
})().catch(e=>{console.error(e);process.exitCode=1});
