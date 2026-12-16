'use strict';
const $=id=>document.getElementById(id),params=new URLSearchParams(location.search),decoder=new TextDecoder(),lang='ru';
const S=55.5569494,W=48.7235616,N=55.9538704,E=49.4521040;
const map=L.map('map',{minZoom:9,maxZoom:19,zoomControl:false,maxBounds:[[55.39,48.38],[56.18,49.82]],maxBoundsViscosity:1});
map.attributionControl.setPrefix('<a href="https://leafletjs.com">Leaflet</a>');
map.attributionControl.addAttribution('<a href="https://www.openstreetmap.org/copyright">© OpenStreetMap contributors</a>');
L.control.zoom({position:'topright',zoomInTitle:'Приблизить',zoomOutTitle:'Отдалить'}).addTo(map);
L.control.scale({imperial:false,position:'bottomleft'}).addTo(map);
const mobile=()=>innerWidth<=720,locations={archive:[55.792,49.13,innerWidth<=720?10:11],center:[55.791,49.12,15],north:[55.827,49.081,15]};
function go(k){
 if(k==='city')map.fitBounds([[S,W],[N,E]],{paddingTopLeft:mobile()?[12,80]:[350,30],paddingBottomRight:[15,35],animate:false});
 else {const [lat,lon,z]=locations[k];map.setView([lat,lon],z,{animate:false});if(!mobile())map.panBy([-145,0],{animate:false})}
}
function fold(hide){$('panel').hidden=hide;$('fold').textContent=hide?'+':'−';$('fold').setAttribute('aria-expanded',String(!hide))}
$('fold').onclick=()=>fold(!$('panel').hidden);fold(mobile());
document.querySelectorAll('[data-place]').forEach(b=>b.onclick=()=>{go(b.dataset.place);if(mobile())fold(true)});
const pos=(params.get('view')||'').split(',').map(Number);
if(pos.length===3&&pos[0]>=S&&pos[0]<=N&&pos[1]>=W&&pos[1]<=E&&pos[2]>=9&&pos[2]<=19)map.setView(pos.slice(0,2),Math.round(pos[2]));else go('archive');
const NAME=['linear','log','chart','dots','dotslog','auto'];
let mode=NAME.includes(params.get('mode'))?params.get('mode'):'log',overlay,base,canvasLabels,placeCount,houseCount,labelsShown,roads=[],addresses=[],busy=0,failed=false;
function save(){
 const p=map.getCenter();history.replaceState(null,'','?mode='+mode+'&view='+p.lat.toFixed(6)+','+p.lng.toFixed(6)+','+map.getZoom()+'&alpha='+$('alpha').value+'&base='+Number($('under').checked)+'&names='+Number($('labels').checked));
}
function status(){ $('status').textContent=failed?'Часть данных недоступна · повторить':busy?'Загрузка карты…':'' }
$('status').onclick=()=>{if(failed)location.reload()};
async function read(url){
 busy++;status();
 try{for(let i=0;i<3;i++)try{let r=await fetch(url);if(!r.ok)throw Error(url+' '+r.status);return await r.arrayBuffer()}catch(e){if(i===2)throw e;await new Promise(r=>setTimeout(r,350*(i+1)))}}
 finally{busy--;status()}
}
async function unpack(buf,fmt='gzip'){
 const stream=new Blob([buf]).stream().pipeThrough(new DecompressionStream(fmt));
 return new Uint8Array(await new Response(stream).arrayBuffer());
}
function report(e){console.error(e);failed=true;status()}
const packs=new Map(),indexes=new Map(),hoverCache=new Map();
function memo(cache,key,n,create){
 if(cache.has(key)){const p=cache.get(key);cache.delete(key);cache.set(key,p);return p}
 const p=create().catch(e=>{cache.delete(key);throw e});cache.set(key,p);
 if(cache.size>n)cache.delete(cache.keys().next().value);return p;
}
function index(name){
 return memo(indexes,name,8,async()=>JSON.parse(decoder.decode(await read(name+'.json'))));
}
async function block(name,entry,cache,limit){
 const [id,start,size]=entry,url=name+id+'.bin';
 const bytes=await memo(cache,url,limit,()=>read(url));
 return new Uint8Array(bytes,start,size);
}
function tile(n=256){let c=document.createElement('canvas');c.width=c.height=n;return c}
const opts={minZoom:9,maxZoom:19,noWrap:true,updateWhenIdle:true,keepBuffer:1};
const TRANSPARENT='data:image/gif;base64,R0lGODlhAQABAAD/ACwAAAAAAQABAAACADs=';
function pngLayer(kind){
 const name='xyz-'+kind;
 const layer=new (L.GridLayer.extend({createTile(c,done){
   const img=document.createElement('img');img.alt='';img.decoding='async';img.className='atlas';
   let url;
   function release(){if(url){URL.revokeObjectURL(url);url=null}}
   img.onload=()=>{release();done(null,img)};
   img.onerror=()=>{release();const e=Error('PNG '+name);report(e);done(e,img)};
   (async()=>{
    const idx=await index(name),entry=idx[c.z+'/'+c.x+'/'+c.y];
    if(!entry||overlay!==this){img.src=TRANSPARENT;return}
    const bytes=await block(name,entry,packs,10);
    if(overlay!==this){img.src=TRANSPARENT;return}
    url=URL.createObjectURL(new Blob([bytes],{type:'image/png'}));img.src=url;
   })().catch(e=>{report(e);done(e,img)});
   return img;
 }}))({...opts,tileSize:512,maxNativeZoom:16,zIndex:320,bounds:[[S,W],[N,E]]});
 return layer;
}
function opacity(){const a=$('alpha').value;$('pct').textContent=a+'%';overlay?.setOpacity(a/100);save()}
function select(kind){
 if(overlay)overlay.remove();mode=kind;
 const auto=kind==='auto'||kind==='chart',log=kind==='log'||kind==='dotslog'||auto;
 const tab=auto?kind:kind.startsWith('dots')?'points':'lines';
 document.querySelectorAll('[data-id]').forEach(b=>b.setAttribute('aria-pressed',String(tab===b.dataset.id)));
 if(auto)$('other').open=true;
 $('logScale').disabled=auto;
 $('scaleRow').classList.toggle('lock',auto);
 if(!auto)lastLog=log;
 $('logScale').checked=log;
 $('source').textContent=auto?(kind==='chart'?'JFreeChart · архивная шкала':'Точки · автоматическая шкала'):tab==='lines'?'Исходные PNG · 20 000 × 20 000':'Журнал · 250 285 узлов';
 $('ticks').innerHTML=(auto?['0,011','0,078','0,55','3,86','27,27']:log?['0,3','0,53','0,95','1,69','3']:['0,3','0,98','1,65','2,33','3']).map(n=>'<span>'+n+'</span>').join('');
 $('note').textContent=(log?'Логарифмическая':'Линейная')+' шкала'+(auto?' · диапазон по журналу':' · пределы по умолчанию')+'. Синий — короче, красный — длиннее.';
 overlay=pngLayer(kind);
 overlay.addTo(map);opacity();
}
let lastLog=true;
function paired(lines){return lines?(lastLog?'log':'linear'):(lastLog?'dotslog':'dots')}
$('logScale').onchange=()=>{lastLog=$('logScale').checked;select(paired(!mode.startsWith('dots')))};
document.querySelectorAll('[data-id]').forEach(b=>b.onclick=()=>{
 const id=b.dataset.id;select(id==='lines'?paired(true):id==='points'?paired(false):id);
 if(mobile()&&(id==='chart'||id==='auto'))fold(true)
});
$('alpha').value=params.get('alpha')||100;$('alpha').oninput=opacity;
$('under').checked=params.get('base')==='1';$('labels').checked=params.get('names')==='1';
const backdrop='https://eljah.github.io/yomgaq/';
const asset=async name=>unpack(await read(backdrop+name+'.bin'));
let baseTask,labelTask,pathTask,addressTask,groups;
async function loadBase(){
 groups=baseFeatures(await asset('base-51ebb071-92e9-3ead-abe0-7ef3da04fcaf'));
 base=new (L.GridLayer.extend({createTile(c){const t=tile();paintBase(t,c,groups);return t}}))({...opts,zIndex:1});
 if($('under').checked)base.addTo(map);
 details();
}
async function loadLabels(){
 const extra=JSON.parse(decoder.decode(await asset('metrics-b7b9c6f6-a646-3152-8fe3-341b949c753c')));
 roads=extra.streets.map(decorate).sort((a,b)=>a.rank-b.rank);
 const pane=map.createPane('letters');pane.style.zIndex=430;pane.style.pointerEvents='none';
 canvasLabels=L.DomUtil.create('canvas','leaflet-zoom-hide',pane);canvasLabels.hidden=!$('labels').checked;
 details();
}
function details(){
 const zoom=map.getZoom();
 if(base&&$('under').checked&&zoom>=15&&!pathTask)pathTask=asset('paths-027ee3f8-d61c-35fa-8304-d042265fbec5').then(b=>{groups[5]=baseFeatures(b)[5];if(map.hasLayer(base))base.redraw()}).catch(report);
 if(canvasLabels&&$('labels').checked){
  paintLabels();
  if(zoom>=16&&!addressTask)addressTask=asset('addresses-721930c3-4c46-330a-80d4-c772ffc7f055').then(b=>{addresses=JSON.parse(decoder.decode(b));paintLabels()}).catch(report)
 }
}
function toggles(){
 const visible=$('under').checked;
 $('map').classList.toggle('black',!visible);
 if(base){if(visible)base.addTo(map);else base.remove()}
 if(visible&&!baseTask)baseTask=loadBase().catch(report);
 if($('labels').checked&&!labelTask)labelTask=loadLabels().catch(report);
 if(canvasLabels)canvasLabels.hidden=!$('labels').checked;
 details();save();
}
if(!window.DecompressionStream){
 for(const key of ['under','labels']){$(key).checked=false;$(key).disabled=true;$(key).parentElement.title='Нужна поддержка DecompressionStream'}
}
$('under').onchange=$('labels').onchange=toggles;
map.on('moveend resize',()=>{details();save()});
select(mode);toggles();
const fmt=n=>n.toLocaleString('ru-RU');
let fixed=false,serial=0,timer;
const marker=L.circleMarker([0,0],{radius:6,fillColor:'#fff',fillOpacity:.85,color:'#112930',weight:2,interactive:false});
async function nearest(ll,request){
 const z=map.getZoom(),{x,y}=map.project(ll,19),r=18*2**(19-z);
 const idx=await index('hover-');
 let best=r*r,p;const work=[];
 for(let i=Math.floor((x-r)/4096);i<=Math.floor((x+r)/4096);i++)for(let j=Math.floor((y-r)/4096);j<=Math.floor((y+r)/4096);j++){
  const entry=idx[i+'/'+j];if(!entry)continue;
  const dx=Math.max(0,Math.abs(x-(i+.5)*4096)-2048),dy=Math.max(0,Math.abs(y-(j+.5)*4096)-2048);
  if(dx*dx+dy*dy<best)work.push([dx*dx+dy*dy,entry])
 }
 work.sort((a,b)=>a[0]-b[0]);
 for(const [min,entry] of work){
  if(request!==serial||min>=best)break;
  const bytes=await block('hover-',entry,hoverCache,6);
  const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  for(let k=0;k<v.byteLength;k+=16){
   const px=v.getInt32(k),py=v.getInt32(k+4),d=(px-x)**2+(py-y)**2;
   if(d<best){best=d;p={px,py,count:v.getInt32(k+8),value:v.getInt32(k+12)/1000}}
  }
 }
 if(p){const at=map.unproject([p.px,p.py],19);p.lat=at.lat;p.lon=at.lng}
 return p;
}
function probe(p){
 $('title').textContent=fixed?'Узел закреплён':'Ближайший узел';
 $('value').textContent=p&&p.count?fmt(p.value)+' км':'—';
 $('counts').textContent=p?'Достижимых узлов · '+fmt(p.count):'Вблизи нет узлов';
 $('coords').textContent=p?p.lat.toFixed(6)+', '+p.lon.toFixed(6):'';
 if(p)marker.setLatLng([p.lat,p.lon]).addTo(map);else marker.remove();
}
function lookup(ll,pin){
 const request=++serial;clearTimeout(timer);
 timer=setTimeout(async()=>{
  try{const p=await nearest(ll,request);if(request===serial){fixed=pin&&!!p;probe(p)}}
  catch(e){if(request===serial){fixed=false;report(e)}}
 },pin?0:55);
}
map.on('mousemove',e=>{if(!fixed)lookup(e.latlng,false)});
map.on('click',e=>{if(fixed){fixed=false;serial++;clearTimeout(timer);probe(null)}else{fixed=true;lookup(e.latlng,true)}});
map.on('movestart',()=>{if(!fixed){serial++;clearTimeout(timer);probe(null)}});
