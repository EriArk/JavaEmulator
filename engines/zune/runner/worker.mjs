// SPDX-License-Identifier: GPL-3.0-only
import { blitter } from './blit.mjs';
import { dotnet } from './_framework/dotnet.js';

function files(fs, dir, result) {
    for (const name of fs.readdir(dir)) {
        if (name === '.' || name === '..') continue;
        const path = dir + '/' + name;
        if (fs.isDir(fs.stat(path).mode)) files(fs, path, result);
        else {
            const bytes = fs.readFile(path);
            let text = '';
            for (let i = 0; i < bytes.length; i += 8192)
                text += String.fromCharCode(...bytes.subarray(i, i + 8192));
            result[path.slice('/saves/'.length)] = btoa(text);
        }
    }
}
self.onmessage = async () => {
    try {
        const runtime = await dotnet.create();
        const fs = runtime.Module.FS;
        const cabinet = await (await fetch('game', {cache: 'no-store'})).arrayBuffer();
        const saved = await (await fetch('saved')).json();
        fs.mkdirTree('/saves');
        for (const [name, value] of Object.entries(saved)) {
            if (name.split('/').some(n => !n || n === '.' || n === '..')) continue;
            const path = '/saves/' + name;
            fs.mkdirTree(path.slice(0, path.lastIndexOf('/')));
            fs.writeFile(path, Uint8Array.from(atob(value), ch => ch.charCodeAt(0)));
        }
        let previous = JSON.stringify(saved), lastSave = 0;
        function save() {
            const entries = {};
            files(fs, '/saves', entries);
            const json = JSON.stringify(entries);
            if (json !== previous) { self.postMessage({save: json}); previous = json; }
            lastSave = performance.now();
        }
        let state = [];
        function poll() {
            const req = new XMLHttpRequest();
            req.open('GET', 'input', false);
            req.send();
            if (req.status !== 200) throw Error('Game session closed');
            state = JSON.parse(req.responseText);
        }
        runtime.setModuleImports('handheld', {
            blit: blitter(runtime.Module),
            input: index => state[index] || 0,
            poll() {
                poll();
                if (state[7]) save();
                while (state[7]) poll();
                if (performance.now() - lastSave >= 500) save();
            },
            present(pointer, width, height, rotation) {
                const rgba = runtime.Module.HEAPU8.slice(pointer >>> 0, (pointer >>> 0) + width * height * 4);
                self.postMessage({width, height, rotation, pixels: rgba.buffer}, [rgba.buffer]);
            },
            sound(id, format, pcm, volume, pitch, pan, loop) {
                self.postMessage({sound: {id, format, pcm, volume, pitch, pan, loop}});
            },
            control(id, action) { self.postMessage({id, action}); }
        });
        const app = await runtime.getAssemblyExports('GameHost.dll');
        app.Program.Play(new Uint8Array(cabinet));
        save();
        self.postMessage({ended: true});
    } catch (error) { self.postMessage({error: String(error.stack || error)}); }
};
