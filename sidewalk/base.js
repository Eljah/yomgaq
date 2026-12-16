function baseFeatures(bytes){
 const view=new DataView(bytes.buffer);let at=0;
 function u32(){at+=4;return view.getUint32(at-4)}
 function delta(){let v=0,s=0,b;do{b=bytes[at++];v|=(b&127)<<s;s+=7}while(b&128);return(v>>>1)^-(v&1)}
 const groups=Array.from({length:9},()=>[]);
 while(at<bytes.length){
  const flag=bytes[at++],n=view.getUint16(at);at+=2;
  const label=n?decoder.decode(bytes.subarray(at,at+n)):'';at+=n;
  let left=Infinity,right=-Infinity,top=Infinity,bottom=-Infinity;
  const rings=[];
  for(let count=u32();count>0;count--){
   let x=0,y=0;const line=new Int32Array(u32()*2);
   for(let i=0;i<line.length;i+=2){x+=delta();y+=delta();line[i]=x;line[i+1]=y;left=Math.min(x,left);right=Math.max(x,right);top=Math.min(y,top);bottom=Math.max(y,bottom)}
   rings.push(line);
  }
  groups[flag&15].push({left,right,top,bottom,rings,label,area:flag&16});
 }
 return groups;
}
const colors=['','#d4e5d0','#a7d0df','#d2d2ca','#9a9995','#bdbbb2','#c7c6bf','#fff','#ffffff'];
function paintBase(canvas,c,groups){
 const g=canvas.getContext('2d'),s=2**(19-c.z),x=c.x*256*s,y=c.y*256*s,margin=90*s;
 g.fillStyle='#f3f4ee';g.fillRect(0,0,canvas.width,canvas.height);g.lineJoin='round';g.lineCap='round';

 for(let k=1;k<9;k++){
  if((k===3&&c.z<13)||(k===5&&c.z<15)||(k===6&&c.z<13))continue;
  g.fillStyle=g.strokeStyle=colors[k];g.lineWidth=k===8?Math.max(2,c.z-10):k===7?Math.max(1,c.z-12):k===2?2:1;
  for(const o of groups[k]){
   if(o.left>x+canvas.width*s+margin||o.right<x-margin||o.top>y+canvas.height*s+margin||o.bottom<y-margin)continue;
   if(o.area&&(o.right-o.left)*(o.bottom-o.top)<s*s)continue;
   g.beginPath();
   for(const a of o.rings){g.moveTo((a[0]-x)/s,(a[1]-y)/s);for(let i=2;i<a.length;i+=2)g.lineTo((a[i]-x)/s,(a[i+1]-y)/s);if(o.area)g.closePath()}
   if(o.area)g.fill('evenodd');else g.stroke();

  }
 }
}
function pointAt(line,dist){
 let lo=0,hi=line.length-1;
 while(hi-lo>1){const mid=(lo+hi)>>1;if(line[mid][2]<dist)lo=mid;else hi=mid}
 const a=line[lo],b=line[hi],u=(dist-a[2])/(b[2]-a[2]||1);
 return [a[0]+(b[0]-a[0])*u,a[1]+(b[1]-a[1])*u];
}
function decorate([rank,label,coords]){
 const line=[];let total=0,x0=Infinity,y0=Infinity,x1=-Infinity,y1=-Infinity;
 for(let i=0;i<coords.length;i+=2){
  const x=coords[i],y=coords[i+1];
  if(i)total+=Math.hypot(x-coords[i-2],y-coords[i-1]);
  line.push([x,y,total]);x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);
 }
 return {rank,names:label.split('\n').filter(Boolean),line,total,x0,y0,x1,y1};
}
function paintLabels(){
 if(!canvasLabels)return;
 const z=map.getZoom(),s=2**(19-z),box=map.getPixelBounds(),w=map.getSize().x,h=map.getSize().y;
 const ratio=Math.min(devicePixelRatio||1,2),c=canvasLabels;
 c.width=w*ratio;c.height=h*ratio;c.style.width=w+'px';c.style.height=h+'px';
 L.DomUtil.setPosition(c,map.containerPointToLayerPoint([0,0]));
 const g=c.getContext('2d');g.scale(ratio,ratio);g.textAlign='center';g.textBaseline='middle';g.lineJoin='round';g.strokeStyle='#ffffffef';
 placeCount=houseCount=0;labelsShown=[];
 const used=new Set(),shown=new Map();
 function reserve(x,y,a,width,height){
  let slots=[];
  for(let i=-width/2;i<=width/2+3;i+=6)for(let j=-height/2;j<=height/2+3;j+=6){
   const px=x+i*Math.cos(a)-j*Math.sin(a),py=y+i*Math.sin(a)+j*Math.cos(a);
   if(px<0||py<0||px>w||py>h)return false;
   const k=Math.floor(px/8)*10000+Math.floor(py/8);if(used.has(k))return false;slots.push(k);
  }
  slots.forEach(k=>used.add(k));return true;
 }
 function txt(str,x,y,color){g.fillStyle=color;g.strokeText(str,x,y);g.fillText(str,x,y)}
 for(const r of roads){
  if(z<12+2*r.rank||r.x1/s<box.min.x||r.x0/s>box.max.x||r.y1/s<box.min.y||r.y0/s>box.max.y)continue;
  const names=lang==='ru'?[...r.names].reverse():r.names;
  const fs=z<14?11:r.rank?12:13;g.font='600 '+fs+'px Arial,sans-serif';g.lineWidth=3.4;
  const width=Math.max(...names.map(n=>g.measureText(n).width))+8;
  if(r.total/s<width)continue;
  const step=Math.max(48,width/2);
  for(let d=width/2;d<=r.total/s-width/2;d+=step){
   const [cx,cy]=pointAt(r.line,d*s),x=cx/s-box.min.x,y=cy/s-box.min.y;
   if(x<0||y<0||x>w||y>h)continue;
   const prev=shown.get(names[0])||[];
   if(prev.some(([a,b])=>Math.hypot(a-x,b-y)<Math.max(width*2,360)))continue;
   const a=pointAt(r.line,(d-width/2)*s),b=pointAt(r.line,(d+width/2)*s);
   if(Math.hypot(b[0]-a[0],b[1]-a[1])<.97*width*s)continue;
   let angle=Math.atan2(b[1]-a[1],b[0]-a[0]);
   if(Math.abs(angle)>Math.PI/2)angle+=angle>0?-Math.PI:Math.PI;
   if(Math.abs((cx-a[0])*Math.sin(angle)-(cy-a[1])*Math.cos(angle))>s*6)continue;
   if(!reserve(x,y,angle,width,names.length*(fs+2)))continue;
   g.save();g.translate(x,y);g.rotate(angle);
   names.forEach((n,i)=>txt(n,0,(i-(names.length-1)/2)*(fs+2),i?'#335954':'#203d45'));g.restore();
   prev.push([x,y]);shown.set(names[0],prev);placeCount++;labelsShown.push([names,angle]);
  }
 }
 if(z>=16){
  g.font=(z>=18?'bold 12':'11')+'px Arial,sans-serif';g.lineWidth=3;
  for(const [px,py,n] of addresses){
   const x=px/s-box.min.x,y=py/s-box.min.y;
   if(x<0||y<0||x>w||y>h||!reserve(x,y,0,g.measureText(n).width+2,11))continue;
   txt(n,x,y,'#38444b');houseCount++;
  }
 }
}
