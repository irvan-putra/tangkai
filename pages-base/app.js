import {profile,areas} from './data.js';
const $=s=>document.querySelector(s), NS='http://www.w3.org/2000/svg';
const viewport=$('#viewport'),svg=$('#map'),scene=$('#scene'),nodes=[],connections=[];
const center={x:1800,y:1650},W=200,H=92;
function el(tag,attrs={},text){const e=document.createElementNS(NS,tag);for(const [k,v] of Object.entries(attrs))e.setAttribute(k,v);if(text!==undefined)e.textContent=text;return e}
function polar(deg,rx,ry){const a=deg*Math.PI/180;return {x:center.x+Math.cos(a)*rx,y:center.y+Math.sin(a)*ry}}
function node(id,title,icon,desc,pos,area,kind='piece'){const n={id,title,icon,desc,...pos,area,kind,w:kind==='profile'?250:W,h:kind==='profile'?116:H};nodes.push(n);return n}
const root=node('profile',profile.name,profile.icon,profile.description,center,null,'profile');
areas.forEach(area=>{
 const main=node(area.id,area.title,area.icon,area.description,polar(area.angle,490,450),area,'area');connections.push([root,main]);
 const step=area.threads.length===5?14:18;
 area.threads.forEach((t,i)=>{
  const angle=area.angle+(i-(area.threads.length-1)/2)*step;
  const thread=node(`${area.id}-${i}`,t[0],t[1],t[2],polar(angle,1000,920),area,'thread');connections.push([main,thread]);
  t.slice(3).forEach((p,j,a)=>{const pa=angle+(j-(a.length-1)/2)*9.4;const piece=node(`${area.id}-${i}-${j}`,p[0],'',p[1],polar(pa,1570,1430),area);connections.push([thread,piece])});
 });
});
const defs=el('defs');defs.innerHTML='<filter id="shadow" x="-10%" y="-15%" width="120%" height="135%"><feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="#655c4f" flood-opacity=".04"/></filter>';svg.prepend(defs);
function boundary(n,other){const dx=other.x-n.x,dy=other.y-n.y;const f=Math.min((n.w/2)/Math.abs(dx||.001),(n.h/2)/Math.abs(dy||.001));return {x:n.x+dx*f,y:n.y+dy*f}}
for(const [a,b] of connections){const s=boundary(a,b),e=boundary(b,a);const dx=e.x-s.x,dy=e.y-s.y;$('#edges').append(el('path',{d:`M ${s.x} ${s.y} C ${s.x+dx*.5} ${s.y+dy*.12}, ${e.x-dx*.5} ${e.y-dy*.12}, ${e.x} ${e.y}`,stroke:b.area.color,class:'edge'}))}
function wrap(text,max=27){const words=text.split(' '),lines=[''];for(const word of words){const i=lines.length-1;if((lines[i]+' '+word).trim().length>max)lines.push(word);else lines[i]=(lines[i]+' '+word).trim()}return lines}
for(const n of nodes){const g=el('g',{class:'node',transform:`translate(${n.x-n.w/2} ${n.y-n.h/2})`,'data-id':n.id});g.append(el('rect',{width:n.w,height:n.h,rx:7,fill:n.area?.tint||'#e7efeb',stroke:n.area?.color||'#99ada0'}));let top=19;
 if(n.icon){g.append(el('text',{x:n.w/2,y:26,'text-anchor':'middle',class:'node-icon'},n.icon));top=48}else top=29;
 const title=el('text',{x:n.w/2,y:top,'text-anchor':'middle',class:'node-title'});title.textContent=n.title;g.append(title);
 wrap(n.desc,n.kind==='profile'?31:29).forEach((line,i)=>g.append(el('text',{x:n.w/2,y:top+18+i*15,'text-anchor':'middle',class:'node-desc'},line)));$('#nodes').append(g);
}
let x=0,y=0,scale=1,minScale=.04;const pointers=new Map();let lastGesture=null;
function render(){scene.setAttribute('transform',`translate(${x} ${y}) scale(${scale})`);$('#zoom').textContent=`${Math.round(scale*100)}%`;viewport.dataset.scale=scale;viewport.dataset.x=x;viewport.dataset.y=y}
function bounds(list){return {left:Math.min(...list.map(n=>n.x-n.w/2)),right:Math.max(...list.map(n=>n.x+n.w/2)),top:Math.min(...list.map(n=>n.y-n.h/2)),bottom:Math.max(...list.map(n=>n.y+n.h/2))}}
function fit(list=nodes){const b=bounds(list),padding=38;scale=Math.min((viewport.clientWidth-padding)/(b.right-b.left),(viewport.clientHeight-padding)/(b.bottom-b.top),1);if(list===nodes)minScale=scale*.65;x=viewport.clientWidth/2-(b.left+b.right)/2*scale;y=viewport.clientHeight/2-(b.top+b.bottom)/2*scale;render()}
function zoom(factor,cx=viewport.clientWidth/2,cy=viewport.clientHeight/2){const next=Math.max(minScale,Math.min(2.5,scale*factor)),ratio=next/scale;x=cx-(cx-x)*ratio;y=cy-(cy-y)*ratio;scale=next;render()}
function focus(id){$('#branch').value=id;if(id==='all'){fit();return}fit(nodes.filter(n=>n.area?.id===id))}
$('#zoom-in').onclick=()=>zoom(1.4);$('#zoom-out').onclick=()=>zoom(1/1.4);$('#fit').onclick=()=>focus('all');$('#read-size').onclick=()=>{x=viewport.clientWidth/2-center.x;y=viewport.clientHeight/2-center.y;scale=1;render()};$('#branch').onchange=e=>focus(e.target.value);
viewport.addEventListener('wheel',e=>{e.preventDefault();const r=viewport.getBoundingClientRect();zoom(Math.exp(-e.deltaY*.002),e.clientX-r.left,e.clientY-r.top)},{passive:false});
function gesture(){const p=[...pointers.values()];return {cx:p.reduce((s,p)=>s+p.x,0)/p.length,cy:p.reduce((s,p)=>s+p.y,0)/p.length,d:p.length>1?Math.hypot(p[1].x-p[0].x,p[1].y-p[0].y):0}}
viewport.addEventListener('pointerdown',e=>{if(e.pointerType==='mouse'&&e.button!==0)return;viewport.setPointerCapture(e.pointerId);const r=viewport.getBoundingClientRect();pointers.set(e.pointerId,{x:e.clientX-r.left,y:e.clientY-r.top});lastGesture=gesture()});
viewport.addEventListener('pointermove',e=>{if(!pointers.has(e.pointerId))return;const r=viewport.getBoundingClientRect();pointers.set(e.pointerId,{x:e.clientX-r.left,y:e.clientY-r.top});const g=gesture();x+=g.cx-lastGesture.cx;y+=g.cy-lastGesture.cy;if(g.d&&lastGesture.d)zoom(g.d/lastGesture.d,g.cx,g.cy);else render();lastGesture=g});
for(const type of ['pointerup','pointercancel','lostpointercapture'])viewport.addEventListener(type,e=>{pointers.delete(e.pointerId);lastGesture=pointers.size?gesture():null});
viewport.addEventListener('keydown',e=>{const moves={ArrowLeft:[60,0],ArrowRight:[-60,0],ArrowUp:[0,60],ArrowDown:[0,-60]};if(moves[e.key]){e.preventDefault();x+=moves[e.key][0];y+=moves[e.key][1];render()}else if(['+','=','-','0'].includes(e.key)){e.preventDefault();if(e.key==='0')focus('all');else zoom(e.key==='-'?1/1.4:1.4)}});
for(const a of areas){const option=document.createElement('option');option.value=a.id;option.textContent=a.title;$('#branch').append(option);const button=document.createElement('button');button.className='branch-card';button.style.setProperty('--tint',a.tint);button.style.setProperty('--line',a.color);const icon=document.createElement('span');icon.textContent=a.icon;const title=document.createElement('strong');title.textContent=a.title;const desc=document.createElement('small');desc.textContent=a.description;button.append(icon,title,desc);button.onclick=()=>{focus(a.id);viewport.scrollIntoView({behavior:matchMedia('(prefers-reduced-motion:reduce)').matches?'instant':'smooth',block:'center'})};$('#branch-cards').append(button);
 const section=document.createElement('section'),heading=document.createElement('h3'),ul=document.createElement('ul');heading.textContent=`${a.icon} ${a.title}`;for(const t of a.threads){const li=document.createElement('li'),strong=document.createElement('strong'),desc=document.createElement('span');strong.textContent=t[0];desc.textContent=t[2];li.append(strong,desc);for(const p of t.slice(3)){const s=document.createElement('span');s.textContent=`${p[0]}: ${p[1]}`;li.append(s)}ul.append(li)}section.append(heading,ul);$('#outline').append(section);
}
$('#count').textContent=`5 areas · 21 threads · ${nodes.length-27} details`;
new ResizeObserver(()=>focus($('#branch').value)).observe(viewport);fit();
// A small read-only state surface supports interaction regression tests.
window.mapState=()=>({scale,x,y,nodes:nodes.map(({id,x,y,w,h})=>({id,x,y,w,h})),connections:connections.length});
