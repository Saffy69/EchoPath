const {chromium} = require("playwright");
const assert = require("node:assert/strict");
const {pathToFileURL} = require("node:url");
const path = require("node:path");
(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME});
  try{
    const page=await browser.newPage();
    const errors=[];
    page.on('pageerror',e=>errors.push(e.message));
    page.on('request',r=>{if(!r.url().startsWith('file:'))errors.push(r.url())});
    await page.goto(pathToFileURL(path.join(__dirname,'../docs/index.html')).href);
    const press=async(key,n=1)=>{while(n-->0)await page.keyboard.press(key)};
    const status=()=>page.locator('#bearing').textContent();
    for(const width of [320,375,720,768,940,1280]){
      await page.setViewportSize({width,height:850});
      assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
      if(process.env.CAPTURE && [375,1280].includes(width))
        await page.screenshot({path:path.join(process.env.CAPTURE,'echo-'+width+'.png'),fullPage:true});
    }
    assert.equal(await status(),'15° right');
    await press('m');
    await page.getByText('Mute audio').waitFor({timeout:3500});
    await press('h');assert.equal(await status(),'Listen closely');
    await press('p');await press('m');assert.equal(await status(),'15° right');
    await page.click('#help');await press('ArrowLeft');await press('Escape');
    await press('ArrowRight'); assert.equal(await status(),'Straight ahead');
    await press('ArrowUp',15);
    assert.equal(await status(),'You made it');
    await page.click('#next');
    await press('ArrowUp',8);
    assert.match(await page.locator('#hint').textContent(),/Blocked/);
    await press('r');
    for(const route of [[[6,4],[-6,16],[-3,5]],[[6,5],[-6,10],[-6,10],[6,8],[5,5]]]){
      for(const [turn,steps] of route){
        await press(turn<0?'ArrowLeft':'ArrowRight',Math.abs(turn));await press('ArrowUp',steps);
      }
      assert.equal(await status(),'You made it');await page.click('#next');
    }
    assert.equal(await status(),'15° right');
    assert.deepEqual(errors,[]);
    console.log('PASS • six widths, offline, stereo control, listening mode, all three routes and restart');
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
