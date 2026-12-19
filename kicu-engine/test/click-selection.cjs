const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict'),path=require('node:path');
const s=fs.readFileSync(process.argv[2]||path.join(__dirname,'../site/map.js'),'utf8');
let canvas=0,svg=0;const pane={style:{}};
const c={map:{createPane:()=>pane},L:{canvas:()=>{canvas++;return{}},svg:()=>{svg++;return{}},layerGroup:()=>({})}};
vm.createContext(c);vm.runInContext(s.slice(s.indexOf("const proposalPane="),s.indexOf("let priorityData=")),c);
assert.equal(svg,1,'proposal markers must use SVG, not a canvas covering underlying roads');assert.equal(canvas,0);assert.equal(pane.style.pointerEvents,'none');
console.log('КИЧҮ proposal renderer regression passed');
