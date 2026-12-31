"use strict";
const $ = id => document.getElementById(id);
const tabs = [...document.querySelectorAll('.tabs button')];
const rooms = [
  {goal:[7,8.5], boxes:[]},
  {goal:[5,11], boxes:[[5,6,3,2]]},
  {goal:[5,11], boxes:[[3.5,4,6,1],[6.5,8,6,1]]}
];
const rad = Math.PI/180, radius = .25;
let level, x, z, heading, steps, boxes, gx, gz, trail, arrived, hidden = false;
let audio, lastPing, lastClick, warning = false, timer, pulse = 0, animation;
function reset(n) {
  level=n;
  ({goal:[gx,gz],boxes}=rooms[n]);
  x=5; z=1; heading=steps=0; arrived=false; trail=[[x,z]];
  tabs.forEach((t,i)=>t.setAttribute('aria-pressed',i===level));
  $('room').textContent = 'ROOM 0'+(level+1);
  refresh();
  if(audio) ping();
}
const distance=()=>Math.hypot(gx-x,gz-z);
const bearing=()=> (Math.atan2(gx-x,gz-z)/rad-heading+540)%360-180;

// Follow the same swept disk as Room.java, including the four round corners.
function clearance(sign=1) {
  const dx=sign*Math.sin(heading*rad), dz=sign*Math.cos(heading*rad);
  const wall=(p,d,w)=>!d?Infinity:((d>0?w-radius:radius)-p)/d;
  let hit=Math.min(wall(x,dx,10),wall(z,dz,12));
  for(const [cx,cz,w,d] of boxes) {
    const side=(p,v,q,u,c,b,extent,breadth)=>{
      if(!v)return;
      const t=(c-Math.sign(v)*(extent/2+radius)-p)/v;
      if(t>=0 && Math.abs(q+t*u-b)<=breadth/2)hit=Math.min(hit,t);
    };
    side(x,dx,z,dz,cx,cz,w,d);
    side(z,dz,x,dx,cz,cx,d,w);
    for(const a of [cx-w/2,cx+w/2])for(const b of [cz-d/2,cz+d/2]) {
      const along=(a-x)*dx+(b-z)*dz;
      const disc=radius**2-((a-x)*dz-(b-z)*dx)**2;
      if(along>0 && disc>=-1e-12)hit=Math.min(hit,along-Math.sqrt(Math.max(0,disc)));
    }
  }
  return hit;
}
function move(key) {
  if(arrived)return;
  let message='';
  if(key==='left'||key==='right')heading=(heading+(key==='left'?345:15))%360;
  else {
    const sign=key==='up'?1:-1;
    if(clearance(sign)<=.5+1e-10)message=sign>0?'Blocked ahead. Turn or back up.':'Blocked behind. Turn or move forward.';
    else {
      x+=.5*sign*Math.sin(heading*rad);z+=.5*sign*Math.cos(heading*rad);
      trail.push([x,z]);steps++;arrived=distance()<=.6+1e-10;
      if(arrived){ hidden=false; ping(); }
    }
  }
  refresh(message);
}
function refresh(message='') {
  const angle=bearing(), gap=clearance();
  $('steps').textContent=steps+(steps===1?' step':' steps');
  $('bearing').textContent=arrived?'You made it':hidden?'Listen closely':Math.abs(angle)<3?'Straight ahead':Math.round(Math.abs(angle))+'° '+(angle<0?'left':'right');
  $('meters').textContent=arrived?steps+' steps  ·  '+steps*.5+' m traveled':hidden?'Listening only':distance().toFixed(1)+' m to beacon  ·  '+gap.toFixed(1)+' m clear ahead';
  $('hint').textContent=message||(arrived?(level===2?'Switchback complete. Try a room again with the map hidden.':'Beacon reached. Ready for the next room?'):
    hidden?'Listen for the beacon. A pair of lower pings means it’s behind you.':
    gap<1.5?'Barrier ahead. Turn until the clicks stop, then move around it.':
    !audio?'Start audio and turn toward the louder ear. Follow the gold beacon.':
    Math.abs(angle)>90?'Two low pings mean the beacon is behind you. Keep turning.':
    Math.abs(angle)<8?'The ping is centered. Step forward and listen for clicks.':'Turn toward the louder ear. Faster pings mean you’re closer.');
  $('hide').textContent=hidden?'Show map':'Hide map';
  $('hide').disabled=arrived;
  $('map').setAttribute('aria-label',hidden?'Listening mode. Map hidden.':'Overhead map with '+boxes.length+' barriers. '+$('bearing').textContent+'.');
  $('audio').querySelector('span').textContent=audio?'Mute audio':'Start audio';
  $('pad').hidden=arrived;$('next').hidden=!arrived;
  $('next').textContent=level===2?'Start again ↻':'Next room →';
  document.querySelector('small').hidden=arrived;
  draw();
}

// Short synthesized cues relative to the virtual heading, independent of the camera.
function tone(at,hz,end,duration,pan,volume) {
  const wave=audio.createOscillator(), gain=audio.createGain(), stereo=audio.createStereoPanner();
  stereo.pan.value=pan;
  wave.frequency.setValueAtTime(hz,at);
  wave.frequency.linearRampToValueAtTime(end,at+duration);
  gain.gain.setValueAtTime(0,at);
  gain.gain.linearRampToValueAtTime(volume,at+.003);
  gain.gain.exponentialRampToValueAtTime(.0001,at+duration);
  wave.connect(gain).connect(stereo).connect(audio.destination);
  wave.start(at);wave.stop(at+duration);
}
function ping() {
  pulse=performance.now();draw();
  if(!audio)return;
  const a=bearing(), pan=Math.sin(a*rad);
  lastPing=audio.currentTime;
  if(arrived)tone(lastPing,550,1470,.54,0,.21);
  else if(Math.abs(a)>90)for(const delay of [0,.145])tone(lastPing+delay,490,425,.105,pan,.22);
  else tone(lastPing,860,770,.18,pan,.22);
}
function tick(){
  if(arrived||!audio)return;
  const t=audio.currentTime,gap=clearance();
  if(t-lastPing>=.34+.1*Math.min(distance(),8))ping();
  if(gap<1.5 && (!warning||t-lastClick>=.16+.31*gap)){
    tone(t,2000,650,.023,0,.16);lastClick=t;
  }
  warning=gap<1.5;
}
function mute(message=''){
  clearInterval(timer);audio?.close();audio=null;hidden=false;warning=false;refresh(message);
}
async function start(){
  if(audio)return;
  try{
    const context=new AudioContext();
    audio=context;
    await context.resume();
    if(context!==audio)return;
    ping();timer=setInterval(tick,25);refresh();
  }catch{mute('Audio unavailable. Check browser permissions or try another browser.')}
}
$('audio').onclick=()=>audio?mute():start();
$('ping').onclick=()=>audio?ping():start();
$('hide').onclick=async()=>{
  if(!audio)await start();
  if(audio){hidden=!hidden;refresh()}
};
$('reset').onclick=()=>reset(level);
$('next').onclick=()=>reset((level+1)%3);
$('help').onclick=()=>document.querySelector('dialog').showModal();
document.addEventListener('visibilitychange',()=>{if(document.hidden&&audio)mute()});
tabs.forEach((el,i)=>el.onclick=()=>{if(i!==level)reset(i)});
for(const key of ['left','right','up','down'])$(key).onclick=()=>move(key);
const keys={arrowup:'up',arrowdown:'down',arrowleft:'left',arrowright:'right',h:'hide',p:'ping',m:'audio',r:'reset'};
document.addEventListener('keydown',e=>{
  const id=keys[e.key.toLowerCase()];
  if(!id||e.altKey||e.metaKey||e.ctrlKey||document.querySelector('dialog').open)return;
  e.preventDefault();
  if(!e.repeat)$(id).click();
});

const ctx=$('map').getContext('2d'), tau=2*Math.PI;
function draw(){
  cancelAnimationFrame(animation);
  const c=ctx, s=38, X=a=>110+a*s, Y=b=>508-b*s;
  const mint='#75ffe3', amber='#ffc369';
  c.setTransform(2,0,0,2,0,0);c.clearRect(0,0,600,560);
  function line(coords,color,width=1) {
    c.beginPath();for(let i=0;i<coords.length;i+=2)c.lineTo(coords[i],coords[i+1]);
    c.lineWidth=width;c.strokeStyle=color;c.stroke();
  }
  function circle(a,b,r,color,width=0){
    c.beginPath();c.arc(a,b,r,0,tau);
    if(width){c.lineWidth=width;c.strokeStyle=color;c.stroke()}else{c.fillStyle=color;c.fill()}
  }
  function bloom(a,b,r,color) {
    const g=c.createRadialGradient(a,b,0,a,b,r);g.addColorStop(0,color);g.addColorStop(1,color.slice(0,7)+'00');
    circle(a,b,r,g);
  }
  // Sonar contours outside the room boundary.
  c.save();
  for(const [a,b] of [[14,142],[571,409]]){
    for(let i=0;i<31;i++){
      let coords=[];
      for(let j=0;j<=140;j++){
        const q=tau*j/140, r=(32+i*8)*(1+.09*Math.sin(q*3+i*.1)+.1*Math.cos(q*5));
        coords.push(a+r*Math.cos(q),b+r*1.12*Math.sin(q));
      }
      line(coords,'#21506570',.85);
    }
  }
  c.restore();
  if(hidden){
    for(let i=1;i<=7;i++)circle(300,275,31*i,'#64dcc533',1.5);
    bloom(300,275,210,'#37d5ac45');
    for(let i=-14;i<=14;i++){
      const a=Math.exp(-Math.abs(i)/6)*(17+60*Math.abs(Math.cos(i*1.23)));
      line([300+9*i,275-a,300+9*i,275+a],mint,4);
    }
    return;
  }
  c.fillStyle='#0b2938';c.fillRect(X(0),Y(12),10*s,12*s);
  for(let i=0;i<=12;i++){
    line([X(0),Y(i),X(10),Y(i)],'#204451');
    if(i<=10)line([X(i),Y(0),X(i),Y(12)],'#204451');
    for(let j=0;j<=10;j++)circle(X(j),Y(i),1.45,'#43717b');
  }
  c.strokeStyle='#65909d';c.lineWidth=1.5;c.strokeRect(X(0),Y(12),10*s,12*s);
  for(const a of [0,10])for(const b of [0,12])
    line([X(a),Y(b)+(b?14:-14),X(a),Y(b),X(a)+(a?-14:14),Y(b)],'#99c6cb',3);
  c.save();c.beginPath();c.rect(X(0),Y(12),10*s,12*s);c.clip();
  const u=X(x), v=Y(z), g=X(gx), h=Y(gz);
  bloom(g,h,144,'#ffab3938');
  const age=(performance.now()-pulse)/1000;
  for(let i=1;i<=6;i++)circle(g,h,23*i,'#fbbb5c'+['ba','80','65','4a','30','1b'][i-1],1.3);
  if(pulse&&age<.8&&!matchMedia('(prefers-reduced-motion: reduce)').matches){
    circle(g,h,15+145*age,'rgba(255,220,140,'+(.8-age)+')',2);
    animation=requestAnimationFrame(draw);
  }
  bloom(u,v,92,'#47f5c93e');
  c.save();c.translate(u,v);c.rotate(heading*rad);
  const cone=c.createLinearGradient(0,0,0,-175);
  cone.addColorStop(0,'#71ffe570');cone.addColorStop(1,'#71ffe500');
  c.fillStyle=cone;c.beginPath();c.moveTo(0,0);c.lineTo(-65,-175);c.lineTo(65,-175);c.fill();c.restore();
  c.setLineDash([4,6]);line(trail.flatMap(([a,b])=>[X(a),Y(b)]),mint,2);c.setLineDash([]);
  for(const [a,b,w,d] of boxes){
    const left=X(a-w/2),top=Y(b+d/2);
    c.fillStyle='#40597f';c.fillRect(left,top,w*s,d*s);
    for(let k=10;k<w*s;k+=12)line([left+k-8,top+d*s-3,left+k,top+3],'#6285ae',2);
    c.strokeStyle='#93ace0';c.lineWidth=2;c.strokeRect(left,top,w*s,d*s);
  }
  c.restore();
  c.shadowColor=amber;c.shadowBlur=24;circle(g,h,10,amber);c.shadowBlur=0;
  circle(g,h,4,'#fff5ce');
  c.save();c.translate(u,v);c.rotate(heading*rad);
  circle(0,0,21,'#071b29');circle(0,0,21,mint,1.5);
  c.fillStyle=mint;c.beginPath();c.moveTo(0,-14);c.lineTo(11,12);c.lineTo(0,7);c.lineTo(-11,12);c.fill();c.restore();
}
reset(0);
