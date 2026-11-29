// SPDX-License-Identifier: GPL-3.0-only
import {loadMicroPython} from './pico-vm.js';
import {mkdirFor, watch} from './guest-fs.js';

async function get(path, type) {
    const response = await fetch(path);
    if (!response.ok) throw Error('Cannot load '+path);
    return response[type]();
}
async function run() {
    const game = await get('/game.json', 'json'), overlay = await get('/saved.json','json');
    const root = '/Games/'+game.title;
    const mp = await loadMicroPython({url:'/pico-vm.wasm'});
    const fs = mp.FS;
    fs.mkdirTree('/boardlib');
    const modules = await get('/support.json','json');
    await Promise.all(modules.map(async name => {
        fs.writeFile('/boardlib/'+name,new Uint8Array(await get('/support/'+name,'arrayBuffer')));
    }));
    for (const [i,name] of game.files.entries()) {
        const path = root+'/'+name;
        mkdirFor(fs,path);
        fs.writeFile(path,new Uint8Array(await get('/file/'+i,'arrayBuffer')));
    }
    function remove(path) {
        if (!fs.analyzePath(path).exists) return;
        if (!fs.isDir(fs.stat(path).mode)) { fs.unlink(path); return; }
        for (const child of fs.readdir(path)) if (child!=='.' && child!=='..') remove(path+'/'+child);
        fs.rmdir(path);
    }
    for (const path of Object.keys(overlay)) {
        if (!path.startsWith(root+'/') || path.split('/').includes('..')) throw Error('Invalid saved path');
        remove(path);
    }
    for (const [path, entry] of Object.entries(overlay)) {
        if (entry === true) fs.mkdirTree(path);
        else if (entry !== null) { mkdirFor(fs,path); fs.writeFile(path,Uint8Array.from(atob(entry),c=>c.charCodeAt(0))); }
    }
    const flush = watch(mp,fs,overlay,root,false);
    let mask=0, scale=1, elapsed=0, mark=performance.now(), ptr;
    function now() { return elapsed+(performance.now()-mark)*scale; }
    function present() {
        flush();
        const frame=new Uint16Array(mp._module.HEAPU16.buffer,ptr,320*240).slice();
        self.postMessage({frame},[frame.buffer]);
        const req=new XMLHttpRequest();
        req.open('GET','/controls',false); req.send();
        if (req.status!==200) throw Error('Input session closed');
        const [keys, percent, pausedMs]=req.responseText.split(' ').map(Number);
        elapsed=now()-pausedMs*scale; mark=performance.now();
        scale=percent/100; mask=keys;
    }
    mp.registerJsModule('bridge',{
        down: index => (mask >> index) & 1, present,
        millis: () => Math.floor(now()) & 0x1fffffff, speed: () => scale,
        sfx: name => self.postMessage({sfx:name}),
        beep: (hz,ms,volume) => self.postMessage({beep:[hz,ms,volume]})
    });
    mp.runPython('import os, sys\nos.chdir('+JSON.stringify(root)+')\nsys.path.insert(0,'+JSON.stringify(root)+')\nsys.path.append('+JSON.stringify(root+'/lib')+')\nsys.path.append("/boardlib")');
    mp.runPython(await get('/board.py','text'));
    ptr=mp.globals.get('_host').ptr;
    try { await mp.runPythonAsyncify('exec(open('+JSON.stringify(game.main)+').read(), {"__name__":"__main__"})'); }
    finally { flush(); }
    self.postMessage({exit:true});
}
run().catch(e=>self.postMessage({error:String(e)}));
