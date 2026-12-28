const {chromium}=require('playwright');
const assert=require('node:assert/strict'), http=require('node:http'),fs=require('node:fs'),path=require('node:path');
const root=path.resolve(__dirname,'../pages-base'),out=process.env.ARTIFACT_DIR||path.join(require('node:os').tmpdir(),'tangkai-smoke');fs.mkdirSync(out,{recursive:true});
const server=process.env.BASE_URL?null:http.createServer((req,res)=>{const file=path.join(root,req.url==='/'?'index.html':req.url.split('?')[0]);if(!file.startsWith(root)||!fs.existsSync(file)){res.writeHead(404);res.end();return}res.setHeader('Content-Type',file.endsWith('.js')?'text/javascript':file.endsWith('.css')?'text/css':'text/html');res.end(fs.readFileSync(file))}).listen(8765);
const covTotals=new Map();
async function collectCoverage(page){
 const entries=await page.coverage.stopJSCoverage();
 for(const entry of entries){
  if(!entry.url||!entry.url.startsWith('http'))continue;
  if(!new URL(entry.url).pathname.endsWith('.js'))continue;
  let covered=0,total=0;
  for(const fn of entry.functions){for(const range of fn.ranges){total++;if(range.count>0)covered++;}}
  const prev=covTotals.get(entry.url)||{covered:0,total:0};
  // Three viewports run the same page: a range covered at any width counts.
  covTotals.set(entry.url,{covered:Math.max(prev.covered,covered),total:Math.max(prev.total,total)});
 }
}
function writeCoverage(){
 const files=[...covTotals.entries()].map(([url,v])=>({url,...v}));
 const covered=files.reduce((n,f)=>n+f.covered,0),total=files.reduce((n,f)=>n+f.total,0);
 const out=process.env.COVERAGE_OUT||path.join(root,'coverage-browser.json');
 fs.writeFileSync(out,JSON.stringify({files},null,1));
 console.log(`browser coverage: ${files.length} scripts, ranges ${covered}/${total}`);
 for(const f of files)console.log(`  ${new URL(f.url).pathname} ${f.covered}/${f.total}`);
}
(async()=>{const browser=await chromium.launch({executablePath:process.env.CHROME_PATH||undefined});try{for(const width of [320,390,1280]){
 const page=await browser.newPage({viewport:{width,height:1000},hasTouch:true});await page.coverage.startJSCoverage({resetOnNavigation:false});const errors=[];page.on('pageerror',e=>errors.push(e.message));await page.goto(process.env.BASE_URL||'http://localhost:8765/');await page.waitForFunction(()=>window.mapState);const state=()=>page.evaluate(()=>window.mapState());const initial=await state();assert.equal(initial.nodes.length,59);assert.equal(initial.connections,58);
 assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth),width,'page overflow');
 // Every label stays inside its own card at world scale.
 const overflow=await page.locator('.node').evaluateAll(groups=>groups.flatMap(g=>{const box=g.querySelector('rect'),w=+box.getAttribute('width'),h=+box.getAttribute('height');return [...g.querySelectorAll('text')].filter(t=>{const b=t.getBBox();return b.x<0||b.x+b.width>w||b.y<0||b.y+b.height>h}).map(t=>t.textContent)}));assert.deepEqual(overflow,[],'card text overflow');
 const overlaps=[];for(let i=0;i<initial.nodes.length;i++)for(let j=i+1;j<initial.nodes.length;j++){const a=initial.nodes[i],b=initial.nodes[j];if(Math.abs(a.x-b.x)<(a.w+b.w)/2&&Math.abs(a.y-b.y)<(a.h+b.h)/2)overlaps.push([a.id,b.id])}assert.deepEqual(overlaps,[],'overlapping cards');
 await page.locator('#zoom-in').click();assert.ok((await state()).scale>initial.scale);await page.locator('#zoom-out').click();assert.ok(Math.abs((await state()).scale-initial.scale)<.001);
 await page.locator('#read-size').click();assert.equal((await state()).scale,1);const box=await page.locator('#viewport').boundingBox();await page.mouse.move(box.x+box.width/2,box.y+box.height/2);await page.mouse.down();await page.mouse.move(box.x+box.width/2+40,box.y+box.height/2+20,{steps:5});await page.mouse.up();assert.ok(Math.abs((await state()).x-(width*.44-1800))>10);
 await page.locator('#viewport').focus();const beforeKey=await state();await page.keyboard.press('ArrowRight');assert.equal((await state()).x,beforeKey.x-60);
 await page.locator('#branch').selectOption('making');assert.ok((await state()).scale>initial.scale);await page.locator('#fit').click();assert.ok(Math.abs((await state()).scale-initial.scale)<.001);
 // Real multi-touch events exercise the two-pointer pinch handler in Chromium.
 await page.locator('#viewport').evaluate(e=>e.scrollIntoView({block:'center',behavior:'instant'}));const cdp=await page.context().newCDPSession(page);const r=await page.locator('#viewport').boundingBox(),cx=r.x+r.width/2,cy=r.y+r.height/2;
 await cdp.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:cx-35,y:cy,id:1},{x:cx+35,y:cy,id:2}]});await cdp.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x:cx-65,y:cy,id:1},{x:cx+65,y:cy,id:2}]});await cdp.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});assert.ok((await state()).scale>initial.scale*1.3,'pinch zoom');
 await page.locator('#fit').click();await page.screenshot({path:`${out}/tangkai-${width}.png`,fullPage:true});if(width===390){await page.locator('#read-size').click();await page.locator('#viewport').screenshot({path:`${out}/tangkai-reading-size.png`});await page.locator('#branch').selectOption('making');await page.locator('#viewport').screenshot({path:`${out}/tangkai-branch.png`})}
 // The wheel, the zoom keys, a branch card and a refused right-click: paths the page offers that
 // this test had never touched.
 await page.locator('#viewport').evaluate(e=>e.scrollIntoView({block:'center',behavior:'instant'}));
 await page.mouse.move(cx,cy);await page.mouse.wheel(0,-120);assert.ok((await state()).scale>initial.scale,'the wheel zooms');
 await page.locator('#fit').click();await page.locator('#viewport').focus();
 await page.keyboard.press('Equal');assert.ok((await state()).scale>initial.scale,'= zooms in');
 await page.keyboard.press('-');assert.ok(Math.abs((await state()).scale-initial.scale)<.01,'- zooms back out');
 await page.keyboard.press('0');assert.ok(Math.abs((await state()).scale-initial.scale)<.001,'0 fits everything');
 await page.locator('#branch-cards .branch-card').first().click();assert.ok((await state()).scale>initial.scale,'a branch card focuses its area');
 await page.locator('#fit').click();
 // A reader who asked their system for less motion gets the instant scroll, not the smooth one.
 await page.emulateMedia({reducedMotion:'reduce'});
 await page.locator('#branch-cards .branch-card').last().click();assert.ok((await state()).scale>initial.scale,'a branch card focuses its area with reduced motion');
 await page.emulateMedia({reducedMotion:'no-preference'});
 await page.locator('#fit').click();
 const beforeRight=await state();await page.mouse.move(cx,cy);await page.mouse.down({button:'right'});await page.mouse.up({button:'right'});assert.equal((await state()).x,beforeRight.x,'a right-click starts no pan');
 await page.locator('summary').click();assert.ok(await page.getByRole('heading',{name:'◈ Making by hand'}).isVisible());assert.deepEqual(errors,[]);console.log(`PASS ${width}px: 59 cards, 58 edges, no overlap/overflow, zoom/pan/keyboard/fit/branch/pinch/text outline`);await collectCoverage(page);await page.close();
 }}finally{writeCoverage();await browser.close();server?.close()}})().catch(e=>{console.error(e);server?.close();process.exitCode=1});
