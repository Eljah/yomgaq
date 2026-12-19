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
const feature={properties:{id:241,rank:29,name:'Бакалейная улица',tt:'Бакалея урамы',class:'residential',component:828,evidence:'approach_to_sidewalk',way:71493785,approachWays:[823506781,1204837600],redReduction:[0,152.49,152.49,403.7,403.7,0],deficitReduction:[150,152.49,152.49,103.7,3.7,0],cityRedAfter:[2251626.66,2186344.84,2121511.08,2059642.45,1951284.14,1848626.31]},geometry:{coordinates:[49.054329,55.8296996]}};
(async()=>{
for(const page of ['graph','metrics','priorities'])for(const lang of ['tt','ru','en']){
 const html=read('method-'+page+'.html');assert.match(html,/methods\.js/);assert.match(html,/methods\.css/);
 const els=Object.fromEntries(['article','tabs','audit','map-link','language'].map(id=>[id,new Element()]));
 const location={search:'?lang='+lang+'&candidate=241&objective=400',href:'https://example.test/method-'+page+'.html?lang='+lang+'&candidate=241&objective=400'};
 const document={body:{dataset:{page}},documentElement:{},getElementById:id=>els[id],createElement:tag=>new Element(tag)};
 const d={model:'crossing-priorities-v1',complete:true,objective:400,limits,features:[feature],networkLength:2340217.15,ranked:29,osmTimestamp:'2026-12-19T00:03:01Z'};
 const context=vm.createContext({URL,URLSearchParams,location,document,Node:Element,history:{replaceState(){}},fetch:async url=>{assert.equal(url,'priorities-400.geojson');return {ok:true,json:async()=>d}}});
 vm.runInContext(read('methods.js'),context);await new Promise(r=>setImmediate(r));
 assert.equal(document.documentElement.lang,lang);
 assert.equal(els.tabs.children.length,3);
 assert.ok(els.article.children.filter(e=>e.tagName==='h2').length>=5);
 if(page==='priorities'){assert.match(els.article.textContent,/1112\.38/);assert.match(els.audit.textContent,/#29/);assert.match(els.audit.textContent,/403[.,]7/)}
}
assert.match(read('map.js'),/methodUrl\('priorities',p\.id\)/);
for(const p of ['graph','metrics','priorities'])assert.match(read('index.html'),new RegExp('method-'+p+'\\.html'));
console.log('КИЧҮ: 9 localized method screens and priority 29 audit passed');
})().catch(e=>{console.error(e);process.exitCode=1})
