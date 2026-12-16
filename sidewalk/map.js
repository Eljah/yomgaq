'use strict';
const $=id=>document.getElementById(id),params=new URLSearchParams(location.search),decoder=new TextDecoder(),lang='ru';
const S=55.5569494,W=48.7235616,N=55.9538704,E=49.4521040;
const map=L.map('map',{minZoom:9,maxZoom:19,zoomControl:false,maxBounds:[[55.39,48.38],[56.18,49.82]],maxBoundsViscosity:1});
map.attributionControl.setPrefix('<a href="https://leafletjs.com">Leaflet</a>');
map.attributionControl.addAttribution('<a href="https://www.openstreetmap.org/copyright">© OpenStreetMap contributors</a>');
L.control.zoom({position:'topright',zoomInTitle:'Приблизить',zoomOutTitle:'Отдалить'}).addTo(map);
L.control.scale({imperial:false,position:'bottomleft'}).addTo(map);
const mobile=()=>innerWidth<=720,locations={center:[55.791,49.12,15],north:[55.827,49.081,15]};
function go(k){
 if(k==='city')map.fitBounds([[S,W],[N,E]],{paddingTopLeft:mobile()?[12,80]:[350,30],paddingBottomRight:[15,35],animate:false});
 else {const [lat,lon,z]=locations[k];map.setView([lat,lon],z,{animate:false});if(!mobile())map.panBy([-145,0],{animate:false})}
}
function fold(hide){$('panel').hidden=hide;$('fold').textContent=hide?'+':'−';$('fold').setAttribute('aria-expanded',String(!hide))}
$('fold').onclick=()=>fold(!$('panel').hidden);fold(mobile());
document.querySelectorAll('[data-place]').forEach(b=>b.onclick=()=>{go(b.dataset.place);if(mobile())fold(true)});
const pos=(params.get('view')||'').split(',').map(Number);
if(pos.length===3&&pos[0]>=S&&pos[0]<=N&&pos[1]>=W&&pos[1]<=E&&pos[2]>=9&&pos[2]<=19)map.setView(pos.slice(0,2),Math.round(pos[2]));else go('center');
const NAME=['linear','log','chart','dots','dotslog','auto'];
let mode=NAME.includes(params.get('mode'))?params.get('mode'):'linear',overlay,base,canvasLabels,placeCount,houseCount,labelsShown,roads=[],addresses=[],busy=0,failed=false;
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
const packs=new Map(),images=new Map(),indexes=new Map();
function memo(cache,key,n,create){
 if(cache.has(key)){const p=cache.get(key);cache.delete(key);cache.set(key,p);return p}
 const p=create().catch(e=>{cache.delete(key);throw e});cache.set(key,p);
 if(cache.size>n)cache.delete(cache.keys().next().value);return p;
}
function rawTile(kind,key,entry){
 return memo(images,kind+key,52,async()=>{
   const [id,start,size]=entry,url=kind+id+'.bin';
   const bytes=await memo(packs,url,26,()=>read(url));
   const raw=await unpack(new Uint8Array(bytes,start,size),'deflate');
   const pixels=new ImageData(512,512),a=pixels.data;
   for(let i=0,idx=-1;i<raw.length;){
     let delta=0,shift=0,b;
     do{b=raw[i++];delta|=(b&127)<<shift;shift+=7}while(b&128);
     idx+=delta;const j=idx*4;
     if(j>=a.length||i+3>raw.length)throw Error('Damaged tile');
     a[j]=raw[i++];a[j+1]=raw[i++];a[j+2]=raw[i++];a[j+3]=255;
   }
   const c=tile(512);c.getContext('2d').putImageData(pixels,0,0);return c;
 });
}
function tile(n=256){let c=document.createElement('canvas');c.width=c.height=n;return c}
const opts={minZoom:9,maxZoom:19,noWrap:true,updateWhenIdle:true,keepBuffer:1};
async function draw(canvas,c,kind,owner){
 const data=await memo(indexes,kind,6,async()=>JSON.parse(decoder.decode(await read(kind+'.json'))));
 if(owner!==overlay)return;
 const rect=map.project([N,W],c.z),end=map.project([S,E],c.z),dx=end.x-rect.x,dy=end.y-rect.y;
 const line=kind==='linear'||kind==='log';
 const ux=(c.x*256-rect.x)/dx,uy=(c.y*256-rect.y)/dy;
 const level=Math.max(0,Math.min(6,Math.ceil(Math.log2(data.w/dx)))),step=2**level;
 const tx=512*step/data.w,ty=512*step/data.h;
 const g=canvas.getContext('2d');g.imageSmoothingEnabled=false;
 const inv=y=>line?(N-map.unproject([0,y],c.z).lat)/(N-S):(y-rect.y)/dy;
 const y0=inv(c.y*256),y1=inv(c.y*256+256);
 const screenY=v=>line?map.project([N-v*(N-S),W],c.z).y-c.y*256:(v-uy)*dy;
 const jobs=[];
 for(let j=Math.max(0,Math.floor(y0/ty));j*ty<Math.min(1,y1);j++){
  for(let i=Math.max(0,Math.floor(ux/tx));i*tx<Math.min(1,ux+256/dx);i++){
   const key=level+'/'+i+'/'+j,entry=data.tiles[key];if(!entry)continue;
   jobs.push(rawTile(kind,key,entry).then(img=>{
    if(owner!==overlay)return;
    const left=(i*tx-ux)*dx;
    // Latitude is linear on the archived ways PNG, Mercator on node grids.
    const rows=line?32:512;
    for(let k=0;k<512;k+=rows){
     const top=screenY((j+k/512)*ty),bottom=screenY((j+(k+rows)/512)*ty);
     g.drawImage(img,0,k,512,rows,left,top,tx*dx,bottom-top);
    }
   }));
  }
 }
 await Promise.all(jobs);
}
function opacity(){const a=$('alpha').value;$('pct').textContent=a+'%';overlay?.setOpacity(a/100);save()}
function select(kind){
 if(overlay)overlay.remove();mode=kind;
 document.querySelectorAll('[data-id]').forEach(b=>b.setAttribute('aria-pressed',String(kind===b.dataset.id)));
 const auto=kind==='auto'||kind==='chart',log=kind==='log'||kind==='dotslog'||auto;
 $('ticks').innerHTML=(auto?['0,011','0,078','0,55','3,86','27,27']:log?['0,3','0,53','0,95','1,69','3']:['0,3','0,98','1,65','2,33','3']).map(n=>'<span>'+n+'</span>').join('');
 $('note').textContent=(log?'Логарифмическая':'Линейная')+' шкала'+(auto?' · диапазон по журналу':' · пределы по умолчанию')+'. Синий — короче, красный — длиннее.';
 overlay=new (L.GridLayer.extend({createTile(c,done){
  const canvas=tile();draw(canvas,c,kind,this).then(()=>done(null,canvas)).catch(e=>{report(e);done(e,canvas)});return canvas;
 }}))({...opts,zIndex:320,bounds:[[S,W],[N,E]]});
 overlay.addTo(map);opacity();
}
document.querySelectorAll('[data-id]').forEach(b=>b.onclick=()=>{select(b.dataset.id);if(mobile())fold(true)});
$('alpha').value=params.get('alpha')||82;$('alpha').oninput=opacity;
$('under').checked=params.get('base')!=='0';$('labels').checked=params.get('names')!=='0';
function toggles(){
 const visible=$('under').checked;
 $('map').classList.toggle('black',!visible);
 if(base){if(visible)base.addTo(map);else base.remove()}
 if(canvasLabels){canvasLabels.hidden=!$('labels').checked;paintLabels()}
 save();
}
$('under').onchange=$('labels').onchange=toggles;
map.on('moveend resize',()=>{paintLabels();save()});
select(mode);toggles();
const backdrop='https://eljah.github.io/yomgaq/';
const asset=async name=>unpack(await read(backdrop+name+'.bin'));
async function basemap(){
 const groups=baseFeatures(await asset('base-51ebb071-92e9-3ead-abe0-7ef3da04fcaf'));
 base=new (L.GridLayer.extend({createTile(c){const t=tile();paintBase(t,c,groups);return t}}))({...opts,zIndex:1});
 const pane=map.createPane('letters');pane.style.zIndex=430;pane.style.pointerEvents='none';
 canvasLabels=L.DomUtil.create('canvas','leaflet-zoom-hide',pane);toggles();
 const extra=JSON.parse(decoder.decode(await asset('metrics-b7b9c6f6-a646-3152-8fe3-341b949c753c')));
 roads=extra.streets.map(decorate).sort((a,b)=>a.rank-b.rank);paintLabels();
 const paths=baseFeatures(await asset('paths-027ee3f8-d61c-35fa-8304-d042265fbec5'));
 groups[5]=paths[5];base.redraw();
 addresses=JSON.parse(decoder.decode(await asset('addresses-721930c3-4c46-330a-80d4-c772ffc7f055')));paintLabels();
}
basemap().catch(report);
const buckets=new Map(),fmt=n=>n.toLocaleString('ru-RU'),bucket=(x,y)=>Math.floor(y/2048)*100000+Math.floor(x/2048);
let ready=false,fixed=false;
const marker=L.circleMarker([0,0],{radius:6,fillColor:'#fff',fillOpacity:.85,color:'#112930',weight:2,interactive:false});
async function nodes(){
 const bytes=await unpack(await read('nodes.bin')),v=new DataView(bytes.buffer);
 for(let i=0;i<v.byteLength;i+=16){
  let lat=v.getInt32(i)/1e7,lon=v.getInt32(i+4)/1e7;
  const {x,y}=map.project([lat,lon],19),key=bucket(x,y);
  if(!buckets.has(key))buckets.set(key,[]);
  buckets.get(key).push({lat,lon,x,y,count:v.getInt32(i+8),value:v.getInt32(i+12)/1000});
 }
 ready=true;
}
nodes().catch(report);
function nearest(ll){
 const z=map.getZoom(),{x,y}=map.project(ll,19),r=18*2**(19-z);
 let best=r*r,p;
 for(let i=Math.floor((x-r)/2048);i<=Math.floor((x+r)/2048);i++)for(let j=Math.floor((y-r)/2048);j<=Math.floor((y+r)/2048);j++){
  const list=buckets.get(j*100000+i);if(!list)continue;
  for(const a of list){let d=(a.x-x)**2+(a.y-y)**2;if(d<best){best=d;p=a}}
 }
 return p;
}
function probe(p){
 $('title').textContent=fixed?'Узел закреплён':'Ближайший узел';
 $('value').textContent=p&&p.count?fmt(p.value)+' км':'—';
 $('counts').textContent=p?'Достижимых узлов · '+fmt(p.count):ready?'Вблизи нет узлов':'Загрузка значений…';
 $('coords').textContent=p?p.lat.toFixed(6)+', '+p.lon.toFixed(6):'';
 if(p)marker.setLatLng([p.lat,p.lon]).addTo(map);else marker.remove();
}
map.on('mousemove',e=>{if(!fixed)probe(nearest(e.latlng))});
map.on('click',e=>{const p=nearest(e.latlng);fixed=!fixed&&!!p;probe(p)});
map.on('movestart',()=>{if(!fixed)probe(null)});
