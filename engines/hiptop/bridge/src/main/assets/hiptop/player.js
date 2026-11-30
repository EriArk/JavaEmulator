// SPDX-License-Identifier: GPL-3.0-only
const canvas=document.querySelector('canvas'), ctx=canvas.getContext('2d'), statusLine=document.querySelector('small');
let worker, image, frames=0, active=true, speed=100, audio;
const clips=new Map();
function message(m){worker?.postMessage(m);}
function report(error) {
  statusLine.hidden=false; statusLine.textContent=String(error);
  prompt('abyss-webos-error',String(error));
}
window.hiptopKey=(code,down)=>message({type:'key',id:(code<0?501:401)+(down?0:1),code:Math.abs(code),ch:65535,mods:0});
function sound(m) {
  audio ??= new AudioContext();
  let clip=clips.get(m.id);
  const event=(name,details={})=>message({type:'audio-event',id:m.id,event:name,...details});
  if(m.op==='load') {
    clip={gain:audio.createGain(),buffer:audio.decodeAudioData(m.data.slice().buffer),sequence:0};
    clip.gain.connect(audio.destination); clips.set(m.id,clip);
    clip.buffer.catch(()=>event('error')); return;
  }
  if(!clip)return;
  if(m.op==='volume'){clip.gain.gain.value=m.volume/100;return;}
  const sequence=++clip.sequence;
  if(clip.node){clip.node.onended=null;clip.node.stop();clip.node=null;}
  if(m.op==='free'){clip.gain.disconnect();clips.delete(m.id);return;}
  if(m.op==='play')clip.buffer.then(buffer=>{
    if(sequence!==clip.sequence || clips.get(m.id)!==clip)return;
    const src=audio.createBufferSource(); src.buffer=buffer;src.loop=!!m.loop;
    src.connect(clip.gain);clip.node=src;src.onended=()=>{clip.node=null;event('ended');};
    const time=(m.offsetMs||0)/1000 % buffer.duration;
    src.start(0,time);event('playing',{lenMs:Math.round(buffer.duration*1000),offsetMs:Math.round(time*1000)});
  }).catch(()=>event('error'));
}
const setActive=window.abyssWebActive;
window.abyssWebActive=value=>{
  active=value;setActive?.(value);message({type:'active',value});
  if(audio) (value?audio.resume():audio.suspend()).catch(()=>{});
};
window.abyssWebSpeed=value=>{speed=value;message({type:'speed',value});};
async function read(path){const r=await fetch(path);if(!r.ok)throw Error('Missing '+path);return r;}
async function boot() {
  const manifest=await (await read('/system/hiptop.json')).json();
  const script=await (await read('/system/worker.js')).blob();
  const files={game:await (await read('/game')).arrayBuffer()}, header=new Uint8Array(files.game);
  const map='maps/'+Array.from(header.slice(32,48),b=>b.toString(16).padStart(2,'0')).join('')+'.json';
  if(header[0]===66 && !manifest.files.includes(map)) throw Error('Install the link map matching this handset game');
  for(const name of manifest.files) {
    if(!name.startsWith('maps/') || name===map)files[name]=await (await read('/system/'+name)).arrayBuffer();
  }
  const saved={};
  for(const name of Object.keys(localStorage)) if(name.startsWith('/state/'))
    saved[name]=Uint8Array.from(atob(localStorage.getItem(name)),c=>c.charCodeAt(0));
  const url=URL.createObjectURL(new Blob([script],{type:'application/javascript'}));
  worker=new Worker(url);URL.revokeObjectURL(url);
  worker.onerror=e=>report(e.message);
  worker.onmessage=({data:m})=>{
    if(m.type==='error')report(m.text);
    else if(m.type==='frame'){
      statusLine.hidden=true;
      if(!image || image.width!==m.width || image.height!==m.height){
        canvas.width=m.width;canvas.height=m.height;image=ctx.createImageData(m.width,m.height);
      }
      const d=image.data;
      for(let i=0,j=0;i<m.pixels.length;i++,j+=4){const x=m.pixels[i];d[j]=(x>>16)&255;d[j+1]=(x>>8)&255;d[j+2]=x&255;d[j+3]=255;}
      ctx.putImageData(image,0,0);frames++;
      if(frames===1)prompt("hiptop-frames","1");
    } else if(m.type==='audio')sound(m);
    else if(m.type==='save'){
      if(!m.value)localStorage.removeItem(m.name);
      else{let s='';for(let p=0;p<m.value.length;p+=8192)s+=String.fromCharCode(...m.value.subarray(p,p+8192));localStorage.setItem(m.name,btoa(s));}
    } else if(m.type==='log' && /Exception|Error/i.test(m.text)) console.error(m.text);
  };
  worker.postMessage({type:'init',files,saved,active,speed,autoboot:new URLSearchParams(location.search).get('bundle')},Object.values(files));
  message({type:'active',value:active});message({type:'speed',value:speed});
}
setInterval(()=>prompt('hiptop-frames',String(frames)),500);
boot().catch(report);
// Android gamepads use the shared mapping; the slide-out QWERTY keyboard also
// accepts printable characters from an attached keyboard or the text dialog.
window.hiptopText=text=>{
  for(const ch of text){
    const value=ch.charCodeAt(0), code=ch==='\n'?10:ch.toUpperCase().charCodeAt(0);
    for(const id of [401,402])message({type:'key',id,code,ch:value,mods:/[A-Z]/.test(ch)?1:0});
  }
};
window.hiptopCharacter=(id,ch,mods)=>message({type:'key',id,ch,mods,code:String.fromCharCode(ch).toUpperCase().charCodeAt(0)});
