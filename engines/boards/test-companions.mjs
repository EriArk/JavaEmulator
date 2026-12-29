// SPDX-License-Identifier: GPL-3.0-only
// Exercise the other launch paths on the same shelves with synthetic programs.
import assert from 'node:assert/strict';
import {readFileSync, mkdtempSync, rmSync, copyFileSync} from 'node:fs';
import {join} from 'node:path';
import {fileURLToPath, pathToFileURL} from 'node:url';
import {setImmediate as yieldTick} from 'node:timers/promises';
import vm from 'node:vm';

const root = fileURLToPath(new URL('../../', import.meta.url));
const staged = join(root, 'build');

async function lge(storage, restore) {
    const host = join(root, 'engines/espboy/assets/espboy');
    const sdk = join(staged, 'espboy/assets/espboy');
    // Write a short A tap to EEPROM, or read it back. Draw the saved
    // button value as the x coordinate on row 1. HLT keeps the LCD alive.
    const program = Uint8Array.from([0x11, 128, 0x12, 1,
        ...(restore ? [0x57, 0x01, 0x11, 128, 0x20, 0x31] :
                      [0xd2, 0x13, 0x40, 0x13, 0x58, 0x12]),
        0xd3, 0x32, 0x50, 0]);
    let lcd, event;
    const listeners = {};
    const canvas = {
        createImageData: (x, y) => ({data: new Uint8ClampedArray(x * y * 4)}),
        putImageData: ({data}) => { lcd = data; }
    };
    const window = {AudioContext: class { suspend() {} resume() {} }};
    const frame = vm.createContext({
        window, document: {
            querySelector: () => ({getContext: () => canvas}),
            addEventListener: (name, callback) => { listeners[name] = callback; }
        },
        fetch: async url => ({ok: url === 'program.bin', arrayBuffer: () => program.buffer}),
        prompt: (key, value) => { event = [key, value]; },
        localStorage: {
            setItem: (name, value) => storage.set(name, value),
            getItem: name => storage.get(name)
        },
        setTimeout() {}, clearTimeout() {}
    });
    const html = readFileSync(join(host, 'index.html'), 'utf8');
    for (const [, name] of html.matchAll(/<script src="(\w+\.js)"/g)) {
        const dir = ['font.js', 'sound.js', 'cpu.js'].includes(name) ? sdk : host;
        vm.runInContext(readFileSync(join(dir, name), 'utf8'), frame, {filename:name});
    }
    if (!restore) {
        window.espKey(16, true);
        window.espKey(16, false);
    }
    await yieldTick();
    assert.deepEqual(event, ['esp-frame', '']);
    assert.equal(storage.get('default'), '16');
    assert.equal(lcd.length, 128 * 128 * 4);
    assert.equal(lcd[(128 + 16) * 4], 0xed);
    listeners['mojo-deactivate']();
    listeners['mojo-activate']();
}

async function color(saved) {
    const host = join(root, 'engines/thumby/color/assets/color');
    const assets = join(staged, 'thumby-color/assets/color');
    const work = mkdtempSync(join(staged, 'color-check-'));
    const program = `import engine_main
import engine, engine_draw, engine_audio, engine_io
from engine_resources import ToneSoundResource
tone = ToneSoundResource()
tone.frequency = 440
engine_audio.play(tone, 0, True)
try:
    with open("saved", "r") as f:
        first = int(f.read())
except OSError:
    first = 0
engine_draw.set_background_color(0x07e0 if first else 0xf800)
n = 0
while n < 15:
    if engine.tick():
        if engine_io.A.is_pressed:
            with open("saved", "w") as f:
                f.write("1")
        n += 1
`;
    let frames = 0, audible = false, last = 0, save = saved;
    const result = Promise.withResolvers();
    const timeout = setTimeout(() => result.reject(new Error('Color worker timeout')), 20000);
    const proc = process;
    try {
        for (const file of ['worker.js', 'guest-fs.js']) copyFileSync(join(host,file), join(work,file));
        copyFileSync(join(assets,'micropython.js'), join(work,'micropython.js'));
        globalThis.self = globalThis;
        globalThis.importScripts = () => {};
        globalThis.location = {href: 'https://localhost/worker.js'};
        globalThis.process = undefined;
        globalThis.fetch = async path => {
            let data;
            if (path === '/game.json') data = JSON.stringify({title:'Check', main:'main.py', files:['main.py']});
            else if (path === '/saved.json') data = JSON.stringify(saved);
            else if (path === '/file/0') data = program;
            else data = readFileSync(join(assets, path));
            return new Response(data,{headers:{'Content-Type':path.endsWith('.wasm') ? 'application/wasm':'application/octet-stream'}});
        };
        self.postMessage = message => {
            if (message.frame) {
                frames++;
                assert.equal(message.frame.length, 128 * 128);
                last = message.frame[0];
                if (!saved['/Games/Check/saved'] && frames === 2)
                    self.onmessage({data:{mask:1,down:true}});
            }
            if (message.pcm?.some(v => v !== 0 && Number.isFinite(v))) audible = true;
            if (message.save) save = JSON.parse(message.save);
            if (message.error) result.reject(new Error(message.error));
            if (message.exit) result.resolve();
        };
        await import(pathToFileURL(join(work,'worker.js')));
        await result.promise;
        assert(frames >= 12 && audible);
        assert.equal(last, saved['/Games/Check/saved'] ? 0x07e0 : 0xf800);
        assert.equal(atob(save['/Games/Check/saved']), '1');
        return save;
    } finally {
        globalThis.process = proc;
        clearTimeout(timeout);
        rmSync(work, {recursive:true,force:true});
    }
}

const storage = new Map();
await lge(storage, false);
await lge(storage, true);
console.log('LGE short press, LCD, pause, resume and EEPROM restore passed');
await color(await color({}));
console.log('Color Python display, input, tone and guest file restore passed');
