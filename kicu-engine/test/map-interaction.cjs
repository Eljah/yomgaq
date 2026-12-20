const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),http=require('node:http');
const {chromium}=require('playwright');
const folder=path.resolve(process.argv[2]||'target/v5-site');
const server=http.createServer((req,res)=>{
 const url=new URL(req.url,'http://localhost'),file=path.join(folder,url.pathname==='/'?'index.html':url.pathname);
 if(!file.startsWith(folder+path.sep)||!fs.existsSync(file)){res.writeHead(404);return res.end();}
 const type=file.endsWith('.js')?'text/javascript':file.endsWith('.css')?'text/css':file.endsWith('.geojson')?'application/json':'text/html';
 res.writeHead(200,{'Content-Type':type});fs.createReadStream(file).pipe(res);
});
(async()=>{
 await new Promise(r=>server.listen(0,'127.0.0.1',r));
 const browser=await chromium.launch({...(process.env.CHROMIUM_BIN?{executablePath:process.env.CHROMIUM_BIN}:{}),headless:true,args:['--no-sandbox']});
 try{
  const page=await browser.newPage({viewport:{width:1280,height:900}});
  const errors=[];page.on('pageerror',e=>errors.push(String(e)));
  await page.route('https://tile.openstreetmap.org/**',r=>r.abort());
  await page.goto('http://127.0.0.1:'+server.address().port+'/?lang=ru');
  await page.waitForFunction(()=>data&&priorityData&&priorityMarkers.size>0&&document.querySelectorAll('#streets button').length===15);
  assert.equal(await page.locator('#limit').inputValue(),'400');
  assert.equal(await page.locator('.priority-rank').count(),7);
  assert.deepEqual((await page.locator('.priority-rank').allTextContents()).map(Number).sort((a,b)=>a-b),[1,2,3,4,5,6,7]);
  const top=await page.evaluate(()=>longestIntervals(data.routes,400).map(r=>[r.id,r.length,canonicalRouteKey(r)]));
  assert.equal(new Set(top.map(x=>x[2])).size,15);
  assert.ok(top.every((x,i)=>i===0||top[i-1][1]>=x[1]));
  await page.locator('#streets button').first().click();
  const selected=await page.evaluate(()=>({id:selectedRoute?.id,layers:highlighted.getLayers().length,expected:selectedRoute?.edgeIds.length}));
  assert.equal(selected.id,top[0][0]);assert.equal(selected.layers,selected.expected);
  await page.locator('#priorities button').nth(0).click();
  let preview=await page.evaluate(()=>({colors:[...new Set(highlighted.getLayers().map(l=>l.options.color))],count:highlighted.getLayers().length}));
  assert.ok(preview.colors.includes('#20d463')&&!preview.colors.includes('#ff1736'));
  assert.equal(await page.locator('.split-preview .ok-side').count(),2);
  await page.locator('#priorities button').nth(1).click();
  preview=await page.evaluate(()=>({colors:[...new Set(highlighted.getLayers().map(l=>l.options.color))],count:highlighted.getLayers().length}));
  assert.ok(preview.colors.includes('#20d463')&&preview.colors.includes('#ff1736'));
  assert.equal(await page.locator('.split-preview .ok-side').count(),1);
  assert.equal(await page.locator('.split-preview .bad-side').count(),1);
  // Map marker (not only list) must open the same preview.
  await page.evaluate(()=>map.closePopup());
  const point=await page.evaluate(()=>{const p=map.latLngToContainerPoint([...priorityMarkers.values()][1].getLatLng());return [p.x,p.y]});
  await page.mouse.click(point[0],point[1]);
  await page.waitForSelector('.split-preview');
  assert.equal(await page.locator('.split-preview .bad-side').count(),1);
  await page.locator('#limit').selectOption('200');
  await page.waitForFunction(()=>priorityData?.objective===200&&priorityMarkers.size===15);
  assert.equal(await page.locator('.priority-rank').count(),15);
  assert.deepEqual(errors,[]);
  console.log('КИЧҮ real Chromium: 15 unique intervals, click highlighting, both-green and mixed split previews, direct marker click, permanent ranks, threshold switch passed');
 }finally{await browser.close();server.close();}
})().catch(e=>{console.error(e);server.close();process.exitCode=1});
