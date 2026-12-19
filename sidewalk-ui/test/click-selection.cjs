const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict'),path=require('node:path');
const file=process.argv[2]||path.join(__dirname,'../site/map.js');
const src=fs.readFileSync(file,'utf8');
const P=2**27;
function project({lat,lng}){return{x:(lng+180)/360*P,y:(1-Math.asinh(Math.tan(lat*Math.PI/180))/Math.PI)/2*P}}
function unproject([x,y]){return{lat:Math.atan(Math.sinh(Math.PI*(1-2*y/P)))*180/Math.PI,lng:x/P*360-180}}
function distance(a,b){return Math.hypot((a.lng-b.lng)*111195*Math.cos(a.lat*Math.PI/180),(a.lat-b.lat)*111195)}
const i=20851,j=10230,baseX=i*4096,baseY=j*4096,ay=1940,ax=790,bx=850;
const a=unproject([baseX+ax,baseY+ay]),b=unproject([baseX+bx,baseY+ay]),mid=unproject([baseX+(ax+bx)/2,baseY+ay]);
const records=Buffer.alloc(96);
for(const [n,x] of [[0,ax],[1,bx]]){
 const offset=n*48;records.writeUInt16BE(x,offset);records.writeUInt16BE(ay,offset+2);records.writeUInt32BE(10000,offset+4);
 for(let k=0;k<4;k++){records.writeUInt16BE(10000,offset+8+k*10);records.writeUInt16BE(1000,offset+10+k*10);records.writeUInt16BE(1500,offset+12+k*10)}
}
const handlers={},map={getZoom:()=>19,project,unproject,distance,latLngToContainerPoint(v){const q=project(Array.isArray(v)?{lat:v[0],lng:v[1]}:v);return{...q,distanceTo(r){return Math.hypot(q.x-r.x,q.y-r.y)}}},on(k,fn){handlers[k]=fn}};
const c={map,legacy:false,profile:()=>0,family:q=>q===4?'w15c-':'w15h-',S:55.5569494,W:48.7235616,N:55.9538704,E:49.4521040,serial:0,loadRestricted:async()=>{},restrictedAt:()=>null,index:async()=>({[i+'/'+j]:[0,0,records.length]}),block:async()=>records,memo:async(cache,key,n,fn)=>fn(),hoverBlocks:new Map(),hoverCache:new Map(),unpack:async d=>d,profiles:['all','road','soil','paved','cars'],fixed:false,current:null,probe(p){c.current=p},save(){},report(e){throw e},setTimeout,clearTimeout,timer:undefined};
vm.createContext(c);vm.runInContext(src.slice(src.indexOf('async function nearest('),src.indexOf('function probe(')),c);
vm.runInContext(src.slice(src.indexOf('function lookup('),src.indexOf("$('language').onchange")),c);
(async()=>{
 assert(await c.nearest(mid,0),'middle of sampled edge is selectable at z19');
 assert.equal(await c.nearest(mid,0,12),undefined,'explicit strict rematch radius preserved');
 const wait=()=>new Promise(r=>setTimeout(r,30));
 handlers.click({latlng:a});await wait();assert(c.fixed&&c.current);
 handlers.click({latlng:b});await wait();assert(c.fixed&&c.current&&distance(b,{lat:c.current.lat,lng:c.current.lon})<1);
 handlers.click({latlng:b});await wait();assert(!c.fixed&&!c.current);
 handlers.click({latlng:a});handlers.click({latlng:b});await wait();assert(c.fixed&&c.current&&distance(b,{lat:c.current.lat,lng:c.current.lon})<1);
 console.log('Sidewalk selection regression passed');
})().catch(e=>{console.error(e);process.exitCode=1});
