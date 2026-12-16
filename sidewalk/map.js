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
if(pos.length===3&&pos[0]>=55.39&&pos[0]<=56.18&&pos[1]>=48.38&&pos[1]<=49.82&&pos[2]>=9&&pos[2]<=19)map.setView(pos.slice(0,2),Math.round(pos[2]));else go('archive');
const NAME=['linear','log','dots','dotslog'];
let mode=NAME.includes(params.get('mode'))?params.get('mode'):'log',overlay,base,canvasLabels,placeCount,houseCount,labelsShown,roads=[],addresses=[],busy=0,failed=false;
const preserved=p=>p===2||p===3;
const profiles=['all','road','soil','paved','cars'],metrics=['length','elbow','reach','extra'];
const descriptions=['Пешеход пойдёт по тротуару, по правому краю автодорог и по грунту.','Пешеход пойдёт по тротуару и по правому краю автодорог, избегая грунта.','Пешеход пойдёт по тротуару и по грунту, избегая края автодорог.','Пешеход пойдёт только по тротуару и другим пешеходным дорожкам.','Только правый край проезжих автодорог по направлению линии OSM. Без тротуаров, троп и отдельных пешеходных дорожек.'];
let legacy=params.get('walk')==='archive'||!params.has('walk')&&params.has('mode');
if(params.get('walk')==='cars'&&!params.has('metric'))$('metric').value='reach';
if(profiles.includes(params.get('walk')))$('walk').value=params.get('walk');
if(metrics.includes(params.get('metric')))$('metric').value=params.get('metric');
const profile=()=>$('walk').selectedIndex,metric=()=>$('metric').selectedIndex;
let fixed=false,serial=0,timer,current;
const fmt=n=>n.toLocaleString('ru-RU',{maximumFractionDigits:3});
function save(){
 const p=map.getCenter();history.replaceState(null,'','?walk='+(legacy?'archive':$('walk').value)+'&metric='+$('metric').value+'&mode='+mode+'&view='+p.lat.toFixed(6)+','+p.lng.toFixed(6)+','+map.getZoom()+'&alpha='+$('alpha').value+'&base='+Number($('under').checked)+'&names='+Number($('labels').checked)+(fixed&&current?'&pin='+current.lat.toFixed(7)+','+current.lon.toFixed(7):''));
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
 const m=metric(),p=profile(),old=legacy;
 const name=old?'xyz-'+kind:(preserved(p)?'w6':'w9')+p+(kind.startsWith('dots')?'p':'l')+(p===0&&m===3?0:m)+'-';
 const headerId=m*2+Number(kind.endsWith('log'));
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
    let parts=[bytes];
    if(!old){
     const palette=await memo(packs,'w9palette.bin',10,()=>read('w9palette.bin'));
     if(overlay!==this){img.src=TRANSPARENT;return}
     const len=palette.byteLength/8;
     const header=new Uint8Array(palette,len*headerId,len);
     parts=[p===0&&m===3?await memo(packs,'w9zero.bin',10,()=>read('w9zero.bin')):header,bytes];
    }
    url=URL.createObjectURL(new Blob(parts,{type:'image/png'}));img.src=url;
   })().catch(e=>{report(e);done(e,img)});
   return img;
 }}))({...opts,tileSize:512,maxNativeZoom:16,zIndex:320,bounds:old?[[S,W],[N,E]]:[[55.39,48.38],[56.18,49.82]]});
 return layer;
}
function opacity(){const a=$('alpha').value;$('pct').textContent=a+'%';overlay?.setOpacity(a/100);save()}
function select(kind){
 if(overlay)overlay.remove();mode=kind;
 const log=kind==='log'||kind==='dotslog';
 const tab=kind.startsWith('dots')?'points':'lines';
 document.querySelectorAll('[data-id]').forEach(b=>b.setAttribute('aria-pressed',String(tab===b.dataset.id)));
 lastLog=log;
 $('logScale').checked=log;
 $('source').textContent=tab==='lines'?'Исходные PNG · 20 000 × 20 000':'Журнал · 250 285 узлов';
 $('ticks').innerHTML=(log?['0,3','0,53','0,95','1,69','3']:['0,3','0,98','1,65','2,33','3']).map(n=>'<span>'+n+'</span>').join('');
 $('note').textContent=(log?'Логарифмическая':'Линейная')+' шкала · пределы по умолчанию. Синий — короче, красный — длиннее.';
 $('fresh').setAttribute('aria-pressed',String(!legacy));$('old').setAttribute('aria-pressed',String(legacy));
 $('choices').hidden=$('method').hidden=legacy;$('archiveInfo').hidden=!legacy;
 $('stamp').textContent=legacy?'КАЗАНЬ · 09 / 2025':'КАЗАНЬ · 13.12.2026';
 $('what').textContent=legacy?'Средняя длина пути':$('metric').selectedOptions[0].textContent;
 $('unit').textContent=legacy?'км':['км','×','%','м'][metric()];
 if(!legacy){
  const p=profile(),m=metric();
  $('who').textContent=descriptions[p];
  $('source').textContent='В границах архива · '+fmt([7714,6190,2910,1450,4550][p])+' км · круг 1 км';
  const lo=[.3,1,0,0][m],hi=[3,5,100,1000][m],offset=[0,0,1,10][m];
  const ticks=Array.from({length:5},(_,i)=>{
   const a=i/4,v=log?(lo+offset)*((hi+offset)/(lo+offset))**a-offset:lo+(hi-lo)*a;
   return fmt(Number((m===2?100-v:v).toFixed(m===3?0:m===2?1:2)));
  });
  $('ticks').innerHTML=ticks.map(n=>'<span>'+n+'</span>').join('');
  $('note').textContent=['Среднее по доступным целям. Красный — длиннее путь.','Путь по сети / по прямой. Чем краснее, тем больше обход.','Доля сети первого профиля, до которой можно дойти. Красный — ниже доступность.','Лишний путь к общим целям относительно первого профиля.'][m];
  if(preserved(p)&&(m===2||m===3))$('note').textContent+=' Сохранена исходная база сравнения до изменения обочин.';
  if(p===4&&m===0)$('note').textContent='Среднее только по доступным целям. Короткий путь может означать, что участок изолирован. Проверьте долю достижимой сети.';
  if(p===0&&m===3)$('note').textContent='Это исходный профиль. Дополнительный путь равен нулю.';
 }
 overlay=pngLayer(kind);
 overlay.addTo(map);opacity();
}
let lastLog=true;
function paired(lines){return lines?(lastLog?'log':'linear'):(lastLog?'dotslog':'dots')}
$('logScale').onchange=()=>{lastLog=$('logScale').checked;select(paired(!mode.startsWith('dots')))};
document.querySelectorAll('[data-id]').forEach(b=>b.onclick=()=>{
 select(paired(b.dataset.id==='lines'));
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
function refresh(reset=false){
 serial++;clearTimeout(timer);
 if(reset){fixed=false;current=null}
 
 select(mode);probe(current);
 if(!legacy&&current&&current.restored!==preserved(profile())){
   const prev=current,ticket=serial;
   nearest(L.latLng(prev.lat,prev.lon),ticket,true).then(hit=>{
    if(ticket!==serial)return;
    if(hit){prev.vals=prev.vals.map((v,i)=>preserved(i)===hit.restored?hit.vals[i]:v);probe(prev)}
   }).catch(report)
 }
}
$('old').onclick=()=>{legacy=true;refresh(true)};
$('fresh').onclick=()=>{legacy=false;refresh(true)};
$('walk').onchange=()=>refresh();
$('metric').onchange=()=>refresh();

const marker=L.circleMarker([0,0],{radius:6,fillColor:'#fff',fillOpacity:.85,color:'#112930',weight:2,interactive:false});
async function nearest(ll,request,match=false){
 const z=map.getZoom(),{x,y}=map.project(ll,19),r=match?1.5:18*2**(19-z);
 const old=legacy,selected=profile(),restored=preserved(selected);
 const name=old?'hover-':restored?'w6h-':'w9h-',idx=await index(name);
 const fields=restored?[0,1,2,3]:[0,1,4],stride=8+fields.length*8;
 let best=r*r,p;const work=[];
 for(let i=Math.floor((x-r)/4096);i<=Math.floor((x+r)/4096);i++)for(let j=Math.floor((y-r)/4096);j<=Math.floor((y+r)/4096);j++){
  const entry=idx[i+'/'+j];if(!entry)continue;
  const dx=Math.max(0,Math.abs(x-(i+.5)*4096)-2048),dy=Math.max(0,Math.abs(y-(j+.5)*4096)-2048);
  if(dx*dx+dy*dy<best)work.push([dx*dx+dy*dy,entry,i,j])
 }
 work.sort((a,b)=>a[0]-b[0]);
 for(const [min,entry,i,j] of work){
  if(request!==serial||min>=best)break;
  const bytes=await block(name,entry,hoverCache,6);
  const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  if(!old){
   for(let k=0;k<v.byteLength;k+=stride){
    const px=i*4096+v.getUint16(k),py=j*4096+v.getUint16(k+2),d=(px-x)**2+(py-y)**2;
    if(d>=best||v.getUint16(k+8+8*fields.indexOf(selected))===65535)continue;
    best=d;
    const vals=profiles.map((_,q)=>{
     if(restored!==preserved(q))return null;
     const h=k+8+fields.indexOf(q)*8,c=v.getUint16(h);
     return c===65535?null:[v.getUint16(h+2)/1000,ratio(v.getUint16(h+4)),c===65534?null:c/100,v.getUint16(h+6)];
    });
    p={px,py,vals,restored,total:v.getUint32(k+4)};
   }
   continue;
  }
  for(let k=0;k<v.byteLength;k+=16){
   const px=v.getInt32(k),py=v.getInt32(k+4),d=(px-x)**2+(py-y)**2;
   if(d<best){best=d;p={px,py,count:v.getInt32(k+8),value:v.getInt32(k+12)/1000}}
  }
 }
 if(p){const at=map.unproject([p.px,p.py],19);p.lat=at.lat;p.lon=at.lng}
 return p;
}
function ratio(code){return code<60000?code/1000:60+(code-60000)/10}
function probe(p){
 current=p;
 $('title').textContent=fixed?'Узел закреплён':'Ближайший узел';
 $('value').textContent=p&&p.count?fmt(p.value)+' км':'—';
 $('counts').textContent=legacy&&p?'Достижимых узлов · '+fmt(p.count):'Вблизи нет узлов';
 if(!legacy){
  const vals=p?.vals[profile()],m=metric();
  $('value').textContent='—';
  $('counts').textContent=p?'Точка вне сети этого профиля':'Наведите курсор или нажмите на карту';
  if(vals){
   const [km,k,c,extra]=vals;
   const labels=[fmt(km)+' км',fmt(k)+' ×',c==null?'—':fmt(c)+' %','+'+fmt(extra)+' м'];
   $('value').textContent=km||m===2?labels[m]:'—';
   $('counts').textContent=km?'Путь '+labels[0]+' · индекс '+fmt(k)+'\nДоступно '+labels[2]+' · обход '+labels[3]:'Нет достижимых целей';
  }
 }
 $('coords').textContent=p?p.lat.toFixed(6)+', '+p.lon.toFixed(6):'';
 if(p)marker.setLatLng([p.lat,p.lon]).addTo(map);else marker.remove();
}
function lookup(ll,pin){
 const request=++serial;clearTimeout(timer);
 timer=setTimeout(async()=>{
  try{const p=await nearest(ll,request);if(request===serial){fixed=pin&&!!p;probe(p);if(pin)save()}}
  catch(e){if(request===serial){fixed=false;report(e)}}
 },pin?0:55);
}
map.on('mousemove',e=>{if(!fixed)lookup(e.latlng,false)});
map.on('click',e=>{if(fixed){fixed=false;serial++;clearTimeout(timer);probe(null);save()}else{fixed=true;lookup(e.latlng,true)}});
map.on('movestart',()=>{if(!fixed){serial++;clearTimeout(timer);probe(null)}});

refresh(true);toggles();
const pin=(params.get('pin')||'').split(',').map(Number);
if(pin.length===2&&pin[0]>=55.39&&pin[0]<=56.18&&pin[1]>=48.38&&pin[1]<=49.82){
 fixed=true;lookup(L.latLng(pin[0],pin[1]),true)
}
