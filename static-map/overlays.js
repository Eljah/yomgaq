// Data in this file is derived from the same saved graph as the map.
Object.assign(words,{
 graph:['Юл графы','Граф участка','Local graph'],graphKey:['Кызгылт нокталар — ремонт чикләре. Яшел — яңа бәйләнеш.','Рыжим отмечены узлы ремонта, зелёным — добавленные связи.','Orange nodes mark the repair. Green edges are new links.'],
 spread:['Төс таралу радиусы','Радиус заливки','Colour radius'],broad:['500 м','500 м','500 m'],fine:['55 м','55 м','55 m'],
 objects:['Тоташкан объектлар','Подключённые объекты','Connected objects'],
 joined:['Транспорт аша бер челтәргә кушылу','Соединение в единый куст при помощи транспорта','Clusters joined by transit'],
 DIRECT:['Турыдан-туры','Прямое','Direct'],INFERRED:['Фаразланган','Предполагаемое','Inferred'],UNCONNECTED:['Тоташмаган','Нет соединения','Unconnected'],
 linked:['Тоташу','Подключение','Connection'],year:['Тоташу елы','Год подключения','Connection year'],snap:['Челтәр мәгълүматы','Снимок сети','Network snapshot'],
 segment:['Тоташтыру сегменты','Сегмент подключения','Connector ID'],links:['Юл сегментлары','Сегменты пути','Path segments'],building:['Бина','Здание','Building'],
 noData:['Билгесез','Нет данных','Unknown'],length:['Озынлык','Длина связи','Link length'],
 walkingGroup:['Җәяүле төркем','Пеший куст','Walking cluster'],rideGroup:['Транспорт белән','С транспортом','With transit'],
 hub:['Төп төркем','Основная группа','Largest cluster'],satellite:['Транспорт аша гына','Только через транспорт','Transit only'],
 stop:['Утыру нокталары','Остановки','Stops'],joinedCount:['Төркемнәр кушылды','Объединились группы','Merged clusters'],
 noJoins:['Бу профильдә кушылу юк','Для этого профиля объединений нет','No mergers in this profile'],
 firstBus:['Мисал күрсәтү','Показать пример','Show example'],
 before:['Ремонтка кадәр','До ремонта','Before repair'],after:['Ремонттан соң','После ремонта','After repair'],
 both:['Икесен дә күрсәтү','Оба на карте','Show both'],back:['Участокка','К участку','Site'],
 disconnected:['Юл юк','Нет пути','No route'],example:['Бер пар өчен юллар','Маршруты одной пары входов','One example pair'],
 fix:['Сары — ремонт урыны','Жёлтым выделен участок ремонта','Yellow marks the repair'],
 confirmed:['Расталган','Подтверждено','Confirmed'],unknownAccess:['Билгесез','Неизвестна','Unknown'],
 limited:['Чикләнгән','Ограничена','Limited'],blocked:['Ябык','Недоступен','Blocked'],access:['Коляска өчен','Доступность входа','Entrance access'],
 model:['Модель нәтиҗәсе. Урынга барып тикшерергә кирәк.','Данные модели. Нужна проверка на месте.','Modelled links require field checks.']
});
let details,objectLayer,currentRepair;
const objectColors={DIRECT:'#007357',INFERRED:'#bd6505',UNCONNECTED:'#677184',hub:'#207b94',satellite:'#b40970',stop:'#233078'};
const dot=k=>'<i class="dot" style="background:'+objectColors[k]+'"></i>'+t(k);
const routeGroup=L.layerGroup().addTo(map);
const asLL=pair=>[pair[0]/1e6,pair[1]/1e6];
function decodeLine(a){
 let x=0,y=0;const result=[];
 for(let k=0;k<a.length;k+=2)result.push([(x+=a[k])/1e6,(y+=a[k+1])/1e6]);
 return result;
}
function clearRepair(){
 currentRepair=null;routeGroup.clearLayers();el('compare').hidden=true;el('choose').value='';
 if(el('priority').checked&&!map.hasLayer(priorityPins))priorityPins.addTo(map);
}
function graphPane(){
 const {site,network,fix}=currentRepair;
 const cos=Math.cos(site.lat*Math.PI/180);
 const zoom=Math.min(.45,45/Math.max(1,...fix.flat().map(([a,b])=>Math.max(Math.abs(a-site.lat),Math.abs(b-site.lon)*cos)*111320)));
 const xy=([lat,lon])=>[(64+(lon-site.lon)*cos*111320*zoom).toFixed(1),(52+(site.lat-lat)*111320*zoom).toFixed(1)];
 const graphLine=(seg,col,w)=>'<polyline points="'+seg.map(xy).join(' ')+'" fill="none" stroke="'+col+'" stroke-width="'+w+'" stroke-linecap="round"/>';
 const graphNode=v=>{const [x,y]=xy(v);return '<circle cx="'+x+'" cy="'+y+'" r="1.2" fill="#415961"/>'};
 const base=network.map(seg=>graphLine(seg,'#6b8588',.95)+graphNode(seg[0])+graphNode(seg[1])).join('');
 const insert=fix.map(seg=>graphLine(seg,'#009275',3)).join('');
 const ends=fix.flat().map(v=>{const [x,y]=xy(v);return '<circle cx="'+x+'" cy="'+y+'" r="2.1" fill="#bd5024" stroke="white" stroke-width=".5"/>'}).join('');
 const pane=el('compare');pane.hidden=false;
 pane.innerHTML='<div class="routeButtons"><button aria-pressed="true">'+t('graph')+'</button><button id="pairView">'+t('example')+'</button></div><div class="twins">'+['before','after'].map((mode,i)=>'<button data-view="'+mode+'">'+t(mode)+'<svg viewBox="0 0 128 104">'+base+(i?insert:'')+ends+'</svg></button>').join('')+'</div><div class="hint">'+t('graphKey')+'</div><div class="routeButtons"><button data-view="both">'+t('both')+'</button><button data-view="back">'+t('back')+'</button></div>';
 el('pairView').onclick=()=>{chooseRepair(site,true);viewRoutes('both')};
 pane.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>viewGraph(b.dataset.view));
}
function viewGraph(mode){
 const {site,network,fix}=currentRepair;
 if(mode==='back'){map.setView([site.lat,site.lon],17,{animate:false});showSite(site);return}
 priorityPins.remove();map.closePopup();routeGroup.clearLayers();
 el('compare').querySelectorAll('[data-view]').forEach(b=>b.setAttribute('aria-pressed',String(mode===b.dataset.view)));
 const paint=(path,color,weight)=>L.polyline(path,{color,weight,interactive:false}).addTo(routeGroup);
 paint(network,'white',5);paint(network,'#284e5a',2.5);
 const seen=new Set();
 for(const point of network.flat()){
  const key=point.join(',');if(seen.has(key))continue;seen.add(key);
  L.circleMarker(point,{radius:2.5,color:'#fff',fillColor:'#153841',fillOpacity:1,weight:.8,interactive:false}).addTo(routeGroup);
 }
 if(mode!=='before'){paint(fix,'white',9);paint(fix,'#008a66',6)}
 for(const point of fix.flat())L.circleMarker(point,{radius:4,color:'white',fillColor:'#bd5024',fillOpacity:1,weight:1,interactive:false}).addTo(routeGroup);
 if(mobile())fold(true);
 const center=L.latLng(site.lat,site.lon);
 map.fitBounds(center.toBounds(290).extend(L.latLngBounds(fix.flat())),{paddingTopLeft:mobile()?[25,165]:[375,50],paddingBottomRight:[45,45],animate:false});
}
function chooseRepair(site,pair=false){
 if(!details)return;
 clearRepair();
 const r=details.routes[site.id],before=decodeLine(r.before),after=decodeLine(r.after),fix=r.fix.map(decodeLine);
 const endpoints=[after[0],after[after.length-1]];
 const all=before.concat(after),bounds=L.latLngBounds(all);
 currentRepair={site,before,after,fix,endpoints,bounds,network:r.network.map(decodeLine)};
 el('choose').value=site.rank;
 if(!pair){
  graphPane();
  for(const path of fix)L.polyline(path,{color:'#ffb400',weight:8,interactive:false}).addTo(routeGroup);
  if(!mobile())requestAnimationFrame(()=>el('compare').scrollIntoView({block:'nearest'}));
  return;
 }
 const pane=el('compare');pane.hidden=false;
 const mid=bounds.getCenter(),cos=Math.cos(mid.lat*Math.PI/180);
 const k=Math.min(110/((bounds.getEast()-bounds.getWest())*cos||1e-6),80/(bounds.getNorth()-bounds.getSouth()||1e-6));
 const xy=([lat,lon])=>[(64+(lon-mid.lng)*cos*k).toFixed(2),(50+(mid.lat-lat)*k).toFixed(2)];
 const line=(path,col,width)=>'<polyline points="'+path.map(xy).join(' ')+'" fill="none" stroke="'+col+'" stroke-width="'+width+'" stroke-linejoin="round" stroke-linecap="round"/>';
 function preview(mode,path,color,length){
  const old=mode==='before';
  const clipped=old&&length<0;
  return '<button data-view="'+mode+'">'+t(mode)+'<svg viewBox="0 0 128 100">'+
   (clipped?line(after,'#8b9896',2)+fix.map(seg=>line(seg,'#f4f6f3',5)).join(''):line(path,color,2.2))+
   (old?'':fix.map(seg=>line(seg,'#ffac00',4)).join(''))+
   endpoints.map(v=>{const [x,y]=xy(v);return '<circle cx="'+x+'" cy="'+y+'" r="3.4" fill="#163d39" stroke="white"/>'}).join('')+
   '</svg><b>'+(length<0?t('disconnected'):fmt(length)+' '+t('meter'))+'</b></button>';
 }
 pane.innerHTML='<div class="routeButtons"><button id="localView">'+t('graph')+'</button><button aria-pressed="true">'+t('example')+'</button></div><div class="twins">'+preview('before',before,'#b13b32',r.oldM)+preview('after',after,'#007965',r.newM)+'</div><div class="routeButtons"><button data-view="both">'+t('both')+'</button><button data-view="back">'+t('back')+'</button></div><div class="hint">'+t('fix')+'</div>';
 pane.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>viewRoutes(b.dataset.view));
 el('localView').onclick=()=>{graphPane();viewGraph('after')};
 for(const path of fix)L.polyline(path,{color:'#ffb400',weight:8,interactive:false}).addTo(routeGroup);
 if(!mobile())requestAnimationFrame(()=>pane.scrollIntoView({block:'nearest'}));
}
function viewRoutes(mode){
 if(!currentRepair)return;
 const {site,before,after,fix,endpoints,bounds}=currentRepair;
 if(mode==='back'){map.setView([site.lat,site.lon],17,{animate:false});showSite(site);return}
 map.closePopup();priorityPins.remove();routeGroup.clearLayers();
 if(mobile())fold(true);
 el('compare').querySelectorAll('[data-view]').forEach(b=>b.setAttribute('aria-pressed',String(mode===b.dataset.view)));
 const drawPath=(a,color,weight,dashArray)=>L.polyline(a,{color,weight,dashArray,interactive:false}).addTo(routeGroup);
 if(mode!=='after'&&before.length){drawPath(before,'white',9);drawPath(before,'#ab352a',6)}
 if(mode!=='before'){drawPath(after,'white',6,mode==='both'?'10 7':null);drawPath(after,'#007964',4,mode==='both'?'10 7':null)}
 for(const path of fix)drawPath(path,mode==='before'?'#702324':'#ffb400',7,mode==='before'?'3 6':null);
 endpoints.forEach((v,i)=>L.circleMarker(v,{radius:6,color:'#fff',fillColor:'#143e3c',fillOpacity:1,weight:2}).bindTooltip(i?'B':'A',{permanent:true,direction:'top'}).addTo(routeGroup));
 map.fitBounds(bounds,{paddingTopLeft:mobile()?[28,164]:[398,64],paddingBottomRight:[56,50],maxZoom:18,animate:false});
}
function refreshObjects(){
 if(!details||!baseReady)return;
 if(objectLayer)objectLayer.remove();
 const objects=el('objects').checked,joined=el('joined').checked,group=details.transit[el('profile').value];
 el('objKey').hidden=!objects;el('busKey').hidden=!joined;
 el('objKey').innerHTML=fmt(points.length)+' · '+['DIRECT','INFERRED','UNCONNECTED'].map(dot).join(' · ');
 el('busKey').innerHTML=!group.groups?t('noJoins'):t('joinedCount')+' '+group.clusters+' → '+group.groups+'<br>'+dot('satellite')+' · '+fmt(group.gained)+'<br>'+dot('hub')+' · '+dot('stop')+' <button id="exampleBus">'+t('firstBus')+'</button>';
 if(!objects&&!joined)return;
 if(el('exampleBus'))el('exampleBus').onclick=()=>{
   const p=points.filter(o=>group.members[o.id]?.[4]===0).sort((a,b)=>Number(!!details.info[b.id][0])-Number(!!details.info[a.id][0])||group.members[b.id][2]-group.members[a.id][2])[0];
   map.setView([p.lat,p.lon],16,{animate:false});openObject(p);
 };
 const stops=joined?group.stops.map(a=>map.project(asLL(a),19)):[];
 objectLayer=new (L.GridLayer.extend({createTile(c){
  const canvas=tile(),g=canvas.getContext('2d'),scale=2**(c.z-19);
  const draw=(x,y,r,color,square=false)=>{
    g.beginPath();if(square)g.rect(x-r,y-r,r*2,r*2);else g.arc(x,y,r,0,Math.PI*2);
    g.fillStyle=color;g.fill();g.strokeStyle='#fff';g.lineWidth=c.z<14?.45:1.3;g.stroke();
  };
  const prominent=[];
  for(const o of points){
    const x=o.x*scale-c.x*256,y=o.y*scale-c.y*256;
    if(x< -8||y< -8||x>264||y>264)continue;
    const m=joined&&group.members[o.id],type=details.info[o.id][1];
    if(!objects&&!m)continue;
    if(m&&!m[4])prominent.push([x,y]);
    else draw(x,y,c.z>=16?4.6:c.z>=14?2.8:1.6,objectColors[m?'hub':type]);
  }
  for(const a of stops){
    const x=a.x*scale-c.x*256,y=a.y*scale-c.y*256;
    if(x>=-5&&y>=-5&&x<=261&&y<=261)draw(x,y,c.z>=15?4:1.8,objectColors.stop,true);
  }
  for(const [x,y] of prominent)draw(x,y,c.z>=16?6:4.4,objectColors.satellite);
  return canvas;
 }}))({...options,zIndex:6}).addTo(map);
}
function inspectObject(pos){
 if(!details||!(el('objects').checked||el('joined').checked))return false;
 const group=details.transit[el('profile').value];
 let best=null,distance=(mobile()?17:10)*2**(19-map.getZoom());
 for(const o of points){
  if(!el('objects').checked&&!group.members[o.id])continue;
  const d=Math.hypot(o.x-pos.x,o.y-pos.y);
  if(d<distance){distance=d;best=o}
 }
 if(!best)return false;
 openObject(best);return true;
}
function openObject(o){
 if(mobile())fold(true);
 const [addr,type,status,meters,edge,ways,buildings,link,district,association]=details.info[o.id];
 const m=details.transit[el('profile').value].members[o.id];
 const rows=[['doors',o.id.replace('node:','#')],['building',buildings.join(', ')||t('noData')],['linked',t(type)],['year',t('noData')],['snap',details.snapshot.slice(0,10)],['segment',edge<0?'—':'#'+edge],['links',ways.length?'#'+ways.join(', #'):'—'],['length',edge<0?'—':fmt(meters)+' '+t('meter')],['access',t({UNKNOWN:'unknownAccess',CONFIRMED:'confirmed',LIMITED:'limited',BLOCKED:'blocked'}[status])]];
 if(m)rows.push(['walkingGroup','#'+m[0]+' · '+fmt(m[2])],['rideGroup','#'+m[1]+' · '+fmt(m[3])]);
 const html='<b>'+escapeText(addr||t('address')+' · '+t('noData'))+'</b><br>'+escapeText(district)+(m?'<br>'+dot(m[4]?'hub':'satellite')+' · +'+fmt(m[3]-m[2]):'')+
 '<dl class="profileCard">'+rows.map(([k,v])=>'<dt>'+t(k)+'</dt><dd>'+escapeText(v)+'</dd>').join('')+'</dl><small>'+t('model')+'</small>';
 popup([o.lat,o.lon],html);
 if(link.length)L.polyline([[o.lat,o.lon],asLL(link)],{color:'#007357',weight:4,dashArray:type==='INFERRED'?'4 4':null,interactive:false}).addTo(selection);
 L.circleMarker([o.lat,o.lon],{color:'#123d38',radius:8,weight:2,interactive:false}).addTo(selection);
}
for(const name of ['objects','joined'])el(name).onchange=()=>{map.closePopup();refreshObjects()};
el('spread').onchange=refresh;
