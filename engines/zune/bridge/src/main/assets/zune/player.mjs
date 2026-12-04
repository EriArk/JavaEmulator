// SPDX-License-Identifier: GPL-3.0-only
const ctx = document.querySelector('canvas').getContext('2d', {alpha: false});
const worker = new Worker('worker.mjs', {type: 'module'});
const audio = new AudioContext(), voices = new Map();
window.pauseAudio = paused => paused ? audio.suspend() : audio.resume();
function wave(format, pcm) {
    const offset = 20 + format.length + (format.length % 2);
    const bytes = new Uint8Array(offset + 8 + pcm.length);
    const view = new DataView(bytes.buffer);
    function tag(index, text) { for (let i=0;i<4;i++) bytes[index+i]=text.charCodeAt(i); }
    tag(0,'RIFF'); view.setUint32(4,bytes.length-8,true); tag(8,'WAVE'); tag(12,'fmt ');
    view.setUint32(16,format.length,true); bytes.set(format,20);
    tag(offset,'data'); view.setUint32(offset+4,pcm.length,true); bytes.set(pcm,offset+8);
    return bytes.buffer;
}
function start(v) {
    const source = audio.createBufferSource();
    v.source=source; source.buffer=v.buffer; source.loop=v.loop;
    source.playbackRate.value=Math.pow(2,v.pitch);
    source.connect(v.gain);
    v.start=audio.currentTime;
    source.onended=()=>{ if (v.source===source) voices.delete(v.id); };
    source.start(0,v.offset % v.buffer.duration);
}
function control(id,action) {
    const v=voices.get(id);
    if (!v) return;
    if (action==='resume') { v.paused=false; if (v.buffer && !v.source) start(v); return; }
    v.paused=true;
    if (v.source) {
        v.offset+=(audio.currentTime-v.start)*v.source.playbackRate.value;
        const s=v.source; v.source=null; s.stop();
    }
    if (action==='stop') voices.delete(id);
}
async function sound(v) {
    control(v.id,'stop'); voices.set(v.id,v);
    v.gain=audio.createGain(); v.gain.gain.value=v.volume;
    const panner=audio.createStereoPanner(); panner.pan.value=Math.max(-1,Math.min(1,v.pan));
    v.gain.connect(panner).connect(audio.destination);
    v.offset=0;
    try {
        v.buffer=await audio.decodeAudioData(wave(v.format,v.pcm));
        if (voices.get(v.id)===v && !v.paused) start(v);
    } catch (error) { voices.delete(v.id); console.warn('Zune audio',error); }
}
let orientation=0;
worker.onmessage=({data:d})=>{
    if (d.pixels) {
        if (orientation!==d.rotation) { orientation=d.rotation; prompt('rotation',String(orientation)); }
        ctx.putImageData(new ImageData(new Uint8ClampedArray(d.pixels),d.width,d.height),0,0);
    }
    else if (d.sound) sound(d.sound);
    else if (d.action) control(d.id,d.action);
    else if (d.save) prompt('save',d.save);
    else if (d.error) prompt('error',d.error);
    else if (d.ended) prompt('exit','');
};
worker.onerror=e=>prompt('error',e.message);
worker.postMessage({});
