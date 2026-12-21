const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm'),assert=require('node:assert/strict');
const site=process.argv[2]||path.join(__dirname,'../site');
const read=f=>fs.readFileSync(path.join(site,f),'utf8');
class Element{
 constructor(tag='div'){this.tagName=tag;this.children=[];this.style={};this.dataset={};this.value='';this.attrs={};this.tBodies=[]}
 append(...items){this.children.push(...items)}
 get childNodes(){return this.children}
 set textContent(v){this.children=[String(v)]}
 get textContent(){return this.children.map(x=>x instanceof Element?x.textContent:String(x)).join(' ')}
 setAttribute(k,v){this.attrs[k]=v}
 replaceChildren(...items){this.children=items}
 createTHead(){return this.head=new Section()}
 createTBody(){const s=new Section();this.tBodies.push(s);return s}
}
class Section extends Element{constructor(){super();this.rows=[]}insertRow(){const row=new Element();row.insertCell=()=>{const e=new Element();row.append(e);return e};this.rows.push(row);this.append(row);return row}}
const limits=[150,200,250,300,400,500];
const feature={"type":"Feature","properties":{"id":29,"rank":29,"edgeId":8186,"component":96,"name":"улица Щапова","tt":"Щапов урамы","class":"residential","way":567556297,"evidence":"approach_to_sidewalk","approachWays":[488095537,1089187011],"siteVerification":"not_surveyed","approachNodes":[1667680807],"approachKinds":["street_branch"],"approachMetres":[5.72,9.18],"approachAngles":[63.99],"junction":{"node":295856386,"way":41459856,"highway":"residential","distance":5.12},"redReduction":[19.42,19.42,19.42,19.42,19.42,19.42],"deficitReduction":[16.05,14.93,13.81,12.68,10.44,8.19],"beforeRouteLength":1000,"splitLengths":[500,500],"pressureLengths":[500,500],"splitPenalty":[0,0,0,0,0,0],"adjustedGain":[19.42,19.42,19.42,19.42,19.42,19.42],"cityRedAfter":[2250206.14,2187351.15,2124246.85,2065178.14,1958553.43,1855466.23]},"geometry":{"type":"Point","coordinates":[49.1317043,55.7919386]}};
(async()=>{
for(const page of ['graph','metrics','priorities'])for(const lang of ['tt','ru','en'])for(const weighted of [false,true]){
 const html=read('method-'+page+'.html');assert.match(html,/methods\.js/);assert.match(html,/methods\.css/);
 const els=Object.fromEntries(['article','tabs','audit','map-link','language','brand'].map(id=>[id,new Element()]));
 const location={search:'?lang='+lang+'&candidate=29&objective=0&model=crossing-priorities-v8&baseModel=crossing-route-graph-v10&snapshot=2026-12-19T00%3A03%3A01Z',href:'https://example.test/method-'+page+'.html?lang='+lang+'&candidate=29&objective=0&model=crossing-priorities-v8&baseModel=crossing-route-graph-v10&snapshot=2026-12-19T00%3A03%3A01Z'};
 if(weighted){location.search=location.search.replace('crossing-priorities-v8','crossing-priorities-apartments-v1')+'&weight=apartments';location.href=location.href.replace('crossing-priorities-v8','crossing-priorities-apartments-v1')+'&weight=apartments';}
 const document={body:{dataset:{page}},documentElement:{},getElementById:id=>els[id],createElement:tag=>new Element(tag)};
 const d={model:weighted?'crossing-priorities-apartments-v1':'crossing-priorities-v8',weightTotal:465618,knownFlats:499999,baseModel:'crossing-route-graph-v10',complete:true,objective:0,limits,features:[feature],networkLength:2340217.15,ranked:29,osmTimestamp:'2026-12-19T00:03:01Z'};
 const context=vm.createContext({URL,URLSearchParams,location,document,Node:Element,history:{replaceState(){}},fetch:async url=>{assert.equal(url,weighted?'priorities-apartments.geojson':'priorities.geojson');return {ok:true,json:async()=>d}}});
 vm.runInContext(read('methods.js'),context);await new Promise(r=>setImmediate(r));
 assert.equal(document.documentElement.lang,lang);
 const expectedBrand=lang==='en'?'KİÇÜ':'КИЧҮ';assert.equal(els.brand.textContent,expectedBrand);assert.ok(document.title.startsWith(expectedBrand+' · '));
 assert.equal(els.tabs.children.length,3);
 assert.ok(els.article.children.filter(e=>e.tagName==='h2').length>=5);
 if(page==='priorities'){assert.ok(els.article.children.some(e=>e.id==='length-priorities'));assert.ok(els.article.children.some(e=>e.id==='apartment-demand'));assert.ok(els.article.children.some(e=>e.id==='comparison'));assert.ok(!els.article.children.some(e=>e.id==='example'||e.id==='serov'));assert.match(els.article.textContent,/675/);assert.match(els.article.textContent,/337[.,]5/);assert.match(els.article.textContent,/684[.,]5/);assert.match(els.article.textContent,/29[.,]75/);assert.match(els.article.textContent,/ρ · P/);assert.doesNotMatch(els.article.textContent,/1112\.38|11173609406|597187435/);assert.match(els.audit.textContent,/#29/);assert.match(els.audit.textContent,/116[.,]52/);assert.match(els.audit.textContent,/1667680807/);assert.match(els.audit.textContent,/295856386/);if(weighted)assert.match(els.audit.textContent,/apt-eq|фатир-экв|кв.-экв/);}
}
const mapSource=read('map.js');
for(const [lang,expected] of [['tt','КИЧҮ'],['ru','КИЧҮ'],['en','KİÇÜ']]){const block=mapSource.split('\n').find(l=>l.startsWith(lang+':{'));assert.equal(block.match(/brand:'([^']+)'/)[1],expected);}
const filter=mapSource.match(/function visiblePriority\(f,limit,idx\)\{[\s\S]*?\n\}/)[0];
const ctx=vm.createContext({featureById:new Map([[1,{properties:{routeLength:260}}],[2,{properties:{routeLength:600}}]]),routeLength:p=>p.routeLength});
vm.runInContext(filter,ctx);
const test=(edgeId,rank,red,score,sev=0)=>ctx.visiblePriority({properties:{edgeId,rank,redReduction:[red],adjustedGain:[score],deficitReduction:[sev]}},400,0);
assert.equal(test(1,19,100,90),false);
assert.equal(test(2,0,100,90),false);
assert.equal(test(2,1,30,-400),false);
assert.equal(test(2,1,100,90),true);
assert.equal(test(2,1,0,0,20),true);
assert.match(read('index.html'),/<option value="limit" selected/);
// Test route identity, actual ranked route selection and split colouring using
// small Leaflet-compatible stubs (no browser download required).
const extract=name=>mapSource.match(new RegExp('function '+name+'\\([^\\n]*\\)\\{[\\s\\S]*?\\n\\}'))[0];
const routes=[{id:1,length:500,edgeIds:[1,2],begin:'node',end:'node'},{id:2,length:500,edgeIds:[2,1],begin:'node',end:'node'},{id:3,length:600,edgeIds:[3,4],begin:'node',end:'node'},{id:4,length:100,edgeIds:[5],begin:'node',end:'node'}];
const f=(id,routeId)=>({properties:{id,routeId,name:'Test '+id},geometry:{coordinates:[[49+id/100,55],[49+id/100,55.001]]}});
const features=[f(1,1),f(2,2),f(3,3),f(4,3),f(5,4)],list=new Element(),calls=[],layers=[];
const bounds=()=>({extend(){},isValid(){return true}});
const mapCtx=vm.createContext({data:{routes,features},featureById:new Map(features.map(x=>[x.properties.id,x])),document:{createElement:tag=>new Element(tag)},$:id=>id==='streets'?list:{value:'400'},nm:p=>p.name,t:x=>x,num:n=>String(n),LBounds:bounds,map:{closePopup(){},openPopup(){}},fitSelection(){calls.push('fit')},showRoute:p=>calls.push(p.routeId),popup:()=>new Element(),priorityData:{limits:[150,200,250,300,400,500]},clearSelection:()=>layers.splice(0),highlighted:{addLayer:l=>layers.push(l)},selectionRenderer:{},L:{polyline:(latlngs,options)=>({latlngs,options})}});
vm.runInContext(['canonicalRouteKey','longestIntervals','renderIntervals','previewSegments','showPrioritySplit'].map(extract).join('\n'),mapCtx);
assert.deepEqual(Array.from(mapCtx.longestIntervals(routes,400),r=>r.id),[3,1]);
mapCtx.renderIntervals(400);assert.equal(list.children.length,2);
list.children[0].children[0].onclick();assert.deepEqual(calls,['fit',3]);
const split={splitRoutes:[{segments:[{simulationEdgeId:1,coordinates:[[49,55],[49.01,55]],redAt:[true,true,true,true,false,false],adjacent:true}]},{segments:[{simulationEdgeId:2,coordinates:[[49,55],[49,55.01]],redAt:[true,true,true,true,true,false],adjacent:true}]}]};
mapCtx.showPrioritySplit(split);assert.equal(layers.length,4);
assert.deepEqual(layers.map(l=>l.options.color),['#fff','#fff','#20d463','#ff1736']);
assert.match(mapSource,/bindTooltip\(String\(p.rank\),\{permanent:true/);
assert.match(mapSource,/marker.on\('popupopen',\(\)=>showPrioritySplit\(p\)\)/);

assert.match(read('map.js'),/methodUrl\('priorities',p\.id\)/);
for(const p of ['graph','metrics','priorities'])assert.match(read('index.html'),new RegExp('method-'+p+'\\.html'));
console.log('КИЧҮ: 18 localized method screens and both priority modes passed');
})().catch(e=>{console.error(e);process.exitCode=1})
