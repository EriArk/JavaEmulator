// SPDX-License-Identifier: GPL-3.0-only
// The WebView owns the offline origin. Transfer runtime assets to the worker
// once; the guest JVM can then perform synchronous class and file lookups.
import {handset, resources} from './bundle.js';
import {Jar} from './jvm/zip.js';
export let files, restored, active=true, speed=1;
const epoch=Date.now();
let base=0, anchor=performance.now();
export function clock() { return base+(active ? (performance.now()-anchor)*speed : 0); }
export function wallTime() { return Math.floor(epoch+clock()); }
export function init(message) {
  files=message.files; restored=message.saved; active=message.active; speed=message.speed/100;
}
export function control(message) {
  if(message.type!=='active' && message.type!=='speed')return;
  base=clock(); anchor=performance.now();
  if(message.type==='active') active=message.value;
  if(message.type==='speed') speed=message.value/100;
}
export function raw(path) {
  const bytes=files[path];
  if(!bytes) throw Error('Missing Danger system file: '+path);
  return new Uint8Array(bytes);
}
export async function loadGame() {
  const bytes=raw('game');
  if(bytes[0]===0x42) {
    const id=Array.from(bytes.slice(32,48),b=>b.toString(16).padStart(2,'0')).join('');
    const map=JSON.parse(new TextDecoder().decode(raw('maps/'+id+'.json')));
    globalThis.dangerGame=await handset(bytes,map);
    return globalThis.dangerGame;
  }
  const jar=new Jar(bytes);
  await jar.inflateAll();
  jar.entries.set('application.dat',resources(jar.get('application.dat')));
  return jar;
}
export function attachStorage(vfs) {
  for(const [name,content] of Object.entries(restored)) {
    if(name.startsWith('/state/')) vfs.write(name,new Uint8Array(content));
  }
  vfs.onChange=name=>{
    if(!name.startsWith('/state/')) return;
    // File writes may issue a burst of consecutive changes during a VM slice.
    dirty.add(name);
    if(!scheduled) { scheduled=true; setTimeout(flush,0); }
  };
  const dirty=new Set(); let scheduled=false;
  function flush() {
    for(const name of dirty) {
      const value=vfs.read(name);
      postMessage({type:'save',name,value:value ? new Uint8Array(value) : null});
    }
    dirty.clear(); scheduled=false;
  }
}
