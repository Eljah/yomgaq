// Numeric packets are independent of the 8-bit display colours.
const pyramid=@@CATALOG@@;
const byId=new Map(),areas=[],valueJobs=new Map(),pngJobs=new Map(),pngDirectory=new Map();
Object.assign(words,{
 samePairs:['Ике юл да булган парлар','Пары с обоими путями','Pairs with both routes'],
 matchedWalk:['Җәяү','Пешком','On foot'],
 matchedWheel:['Коляска белән','На коляске','By wheelchair'],
 otherMeans:['Барлык юнәлешләр','Все направления','All destinations'],
 wheelDist:['Коляска белән уртача юл','Средний путь на коляске','Mean wheelchair distance'],
 footDist:['Җәяү уртача юл','Средний путь пешком','Mean walking distance'],
 directDist:['Уртача туры ара','Среднее по прямой','Mean direct distance'],
 extraDist:['Уртача өстәмә юл','Средний перепробег','Mean extra distance'],
 bothMissing:['Икесенә дә юл юк','Нет обоих путей','Neither route found'],
 meanNote:['Һәр юлның үз уртачасы бар. Өстәмә юл ике маршрут та булганда гына исәпләнә.','Длины усреднены по доступным маршрутам каждого вида. Перепробег рассчитан только для пар с обоими путями.','Each mean uses its own reachable destinations. Extra distance uses only pairs with both routes.']
});
function indexPositions(){
 if(!pyramid)return;
 for(const o of points){
  byId.set(o.id,o);
  const a=areas[o.part]??={x0:Infinity,y0:Infinity,x1:-Infinity,y1:-Infinity,count:0,points:[]};
  a.x0=Math.min(a.x0,o.x);a.y0=Math.min(a.y0,o.y);a.x1=Math.max(a.x1,o.x);a.y1=Math.max(a.y1,o.y);a.count++;a.points.push(o);
 }
 for(const [k,entries] of Object.entries(pyramid.channels)){
  const lookup=new Map();pngDirectory.set(k,lookup);
  for(const [file,keys] of entries)for(const key of keys)lookup.set(key,file);
 }
}
function missingParts(x0,y0,x1,y1){
 const list=[];
 areas.forEach((a,i)=>{if(!a.ready&&a.x0<=x1&&a.x1>=x0&&a.y0<=y1&&a.y1>=y0&&a.points.some(o=>o.x>=x0&&o.x<=x1&&o.y>=y0&&o.y<=y1))list.push(i)});
 return list;
}
function loadPart(i){
 if(!valueJobs.has(i))valueJobs.set(i,readJSON(pyramid.parts[i]).then(rows=>{
  const ids=new Set();
  for(const o of rows){
   const target=byId.get(o.id);
   if(target?.part!==i||target.lat!==o.lat||target.lon!==o.lon||!o.STRICT||!o.POTENTIAL||!o.ASSISTED)throw Error('Mismatched entrance data');
   ids.add(o.id);Object.assign(target,o);
  }
  if(ids.size!==areas[i].count)throw Error('Incomplete area');
  areas[i].ready=true;
 }).catch(e=>{valueJobs.delete(i);throw e}));
 return valueJobs.get(i);
}
function packet(file){
 if(pngJobs.has(file))return pngJobs.get(file);
 const job=readAsset(file,true).then(bytes=>{
  const view=new DataView(bytes.buffer),images=new Map();
  for(let n=0;n<bytes.length;){
   const key=view.getUint32(n),len=view.getUint32(n+4);n+=8;
   if(n+len>bytes.length||view.getUint32(n)!==0x89504e47)throw Error('Invalid PNG packet');
   images.set(key,bytes.subarray(n,n+len));n+=len;
  }
  return images;
 }).catch(error=>{pngJobs.delete(file);throw error});
 pngJobs.set(file,job);
 if(pngJobs.size>30)pngJobs.delete(pngJobs.keys().next().value);
 return job;
}
async function pngTile({c,p,l,spread,visible},alive){
 const key=(c.z-9)*268435456+c.x*16384+c.y;
 const name=[spread,['STRICT','POTENTIAL','ASSISTED'].indexOf(p),Number(l==='elbow_air')].join('-');
 const images=await Promise.all(['grey','red','purple'].filter(k=>visible.includes(k)).map(async k=>{
  const file=pngDirectory.get(name+'-'+k)?.get(key);
  if(!file)return null;
  const bytes=(await packet(file)).get(key);
  if(!bytes)throw Error('Missing heat image');
  return bytes;
 }));
 if(!alive())return;
 const result=tile(),ctx=result.getContext('2d');
 for(const bytes of images)if(bytes){
  const bitmap=await createImageBitmap(new Blob([bytes],{type:'image/png'}));
  ctx.drawImage(bitmap,0,0);bitmap.close();
 }
 return result;
}
function localSamples({c,p,l,r}){
 const samples=[],scale=2**(c.z-19);
 for(const o of points){
  const x=o.x*scale-c.x*256,y=o.y*scale-c.y*256;
  if(x< -r||y< -r||x>256+r||y>256+r)continue;
  const [v,g,,b]=info(o,p,l);samples.push([x,y,v,g,b,o[p].orderedPairs]);
 }
 return samples;
}
// Keep native pixel resolution at close zoom, where an overview image would blur.
const jobs=[],idle=[];
let workerURL,workerCount=0,workersDisabled=false;
function nextField(){
 while(jobs.length){
  if(!jobs[0].alive()){jobs.shift().resolve();continue}
  let worker=idle.pop();
  if(!worker&&!workersDisabled&&typeof OffscreenCanvas!=='undefined'&&typeof Worker!=='undefined'){
   if(workerCount>=Math.min(4,navigator.hardwareConcurrency||2))return;
   try{
    workerURL??=URL.createObjectURL(new Blob([kernel.toString(),'\n',paintField.toString(),
     '\nonmessage=({data:[spec,samples]})=>{const c=new OffscreenCanvas(256,256);paintField(c,spec,samples);const img=c.transferToImageBitmap();postMessage(img,[img])}'],{type:'text/javascript'}));
    worker=new Worker(workerURL);workerCount++;
   }catch{workersDisabled=true}
  }
  const job=jobs.shift();
  if(!worker){
   try{const out=tile();paintField(out,job.spec,localSamples(job.spec));job.resolve(out)}catch(e){job.reject(e)}
   continue;
  }
  worker.onmessage=e=>{
   worker.onmessage=worker.onerror=null;
   idle.push(worker);job.resolve(e.data);nextField();
  };
  worker.onerror=e=>{e.preventDefault();worker.terminate();workerCount--;workersDisabled=true;jobs.unshift(job);nextField()};
  try{worker.postMessage([job.spec,localSamples(job.spec)])}
  catch(e){idle.push(worker);job.reject(e)}
 }
}
async function renderHeat(canvas,spec,alive){
 if(!alive()||!spec.visible.length)return;
 const {c,p,l,spread,r,visible}=spec;
 const key=[c.z,c.x,c.y,p,l,spread,...visible].join('/');
 let img=recentHeat.get(key);
 if(!img&&pyramid&&c.z<=14&&[55,500].includes(spread)){
  try{img=await pngTile(spec,alive)}
  catch(err){console.warn('Using local heat renderer',err)}
 }
 if(!img&&alive()){
  const s=2**(19-c.z),x=c.x*256,y=c.y*256;
  await Promise.all(missingParts((x-r)*s,(y-r)*s,(x+256+r)*s,(y+256+r)*s).map(loadPart));
  if(!alive())return;
  img=await new Promise((resolve,reject)=>{jobs.push({spec,alive,resolve,reject});nextField()});
 }
 if(!img)return;
 if(alive()){
  canvas.getContext('2d').drawImage(img,0,0);
  recentHeat.set(key,canvas);
  if(recentHeat.size>64)recentHeat.delete(recentHeat.keys().next().value);
 }
 img.close?.();
}
