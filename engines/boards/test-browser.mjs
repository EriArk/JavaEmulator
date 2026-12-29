// SPDX-License-Identifier: GPL-3.0-only
// Node 22+. Run the offline page and its worker in separate contexts. No HTTP,
// renderer, wall clock, ROM, game or Android dependency is required.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {test} from 'node:test';
import vm from 'node:vm';

const root = fileURLToPath(new URL('../../', import.meta.url));
const common = process.argv[2] ?? join(root, 'app/src/main/assets/boards/common');
const session = readFileSync(join(root, 'engines/webgames/assets/webgames/session.js'), 'utf8');
const screen = readFileSync(join(common, 'screen.js'), 'utf8');
const runner = readFileSync(join(common, 'worker.js'), 'utf8');

async function open(board, saved, earlyTap = false) {
    const esp = board === 'esp';
    const first = esp ? 'esp-frame' : 'color-frame';
    const flash = 131072;
    const heap = new Uint8Array(flash + (esp ? 4 : 16) * 1048576);
    const toWorker = [], toScreen = [], samples = [], events = [], frames = [];
    let timer, host = 100, guest = 0, keys = 0, terminated = false, source, port;
    // Under load one step takes longer than the worker's entire time slice.
    // Record only the levels actually visible to the emulated CPU.
    const core = {
        HEAPU8: heap, _malloc: () => 65536, _free() {}, _board_open: () => 1,
        _board_flash: () => flash, _board_pixels: () => 0, _board_audio_take: () => 0,
        _board_generation: () => samples.length, _board_time_ms: () => guest,
        _board_keys(mask) { keys = mask; },
        _board_step() {
            samples.push(keys);
            heap[0] = keys;
            host += 27;
            guest += 8;
            return 1;
        }
    };
    const worker = vm.createContext({
        BoardModule: async () => core, performance: {now: () => host},
        setTimeout(fn) { timer = fn; },
        postMessage(data) { toScreen.push(structuredClone(data)); }
    });
    // Keep messages asynchronous in both directions. Termination discards any
    // pending writes, just as it would in a browser.
    async function drain() {
        while (!terminated && toWorker.length) await worker.onmessage({data:toWorker.shift()});
        while (!terminated && toScreen.length) port.onmessage({data:toScreen.shift()});
    }
    const assets = new Map([
        ['/core.js', '// Stand-in module'], ['/worker.js', runner],
        ['/game.bin', new Uint8Array(1)], ['/core.wasm', new Uint8Array(1)],
        ['/system.bin', new Uint8Array(esp ? 65536 : 0)],
        ['/sectors.json', JSON.stringify([...saved.keys()])]
    ]);
    for (const [index, bytes] of saved) assets.set('/sector/' + index, bytes);
    class Storage { setItem(k, v) { this[k] = v; } removeItem(k) { delete this[k]; } clear() {} }
    const document = new EventTarget();
    document.hidden = false;
    document.querySelector = () => ({getContext: () => ({
        fillText() {}, putImageData(image) { frames.push(image.data[0]); }
    })});
    const page = new EventTarget();
    const hostWindow = vm.createContext({
        Event, document, Storage, localStorage:new Storage(), atob, btoa,
        addEventListener: page.addEventListener.bind(page), setTimeout() {}, setInterval() {},
        ImageData: class { constructor(data) { this.data = data; } },
        Blob: class { constructor(parts) { source = parts.join(''); } },
        URL: {createObjectURL: () => 'blob:board', revokeObjectURL() {}},
        Worker: class {
            constructor() { port = this; vm.runInContext(source, worker, {filename:'worker.js'}); }
            postMessage(data) { toWorker.push(structuredClone(data)); }
            terminate() { events.push('terminate'); terminated = true; }
        },
        async fetch(path) {
            const data = assets.get(path);
            return {ok:assets.has(path), text: () => data, arrayBuffer: () => Uint8Array.from(data).buffer};
        },
        prompt(name, text) {
            if (name === 'abyss-webos-restore') return '{}';
            if (name === 'abyss-webos-save') return 'ok';
            if (name === first) { events.push('ready'); return ''; }
            assert.equal(name, 'board-sector', text);
            const [index, data] = text.split(':');
            const bytes = Buffer.from(data, 'base64');
            events.push('sector-' + index);
            if (!bytes.length) saved.delete(Number(index));
            else {
                assert.equal(bytes.length, 4096);
                saved.set(Number(index), bytes);
            }
            return 'ok';
        }
    });
    hostWindow.window = hostWindow.top = hostWindow;
    vm.runInContext(session, hostWindow, {filename:'session.js'});
    const boot = vm.runInContext(screen, hostWindow, {filename:'screen.js'});
    const key = hostWindow.boardKey;
    if (earlyTap) { key(16, true); key(16, false); }
    await boot;
    await drain();
    assert.deepEqual(events, ['ready']);
    return {
        key, samples, frames, events, drain, memory:heap.subarray(flash),
        active:hostWindow.abyssWebActive, speed:hostWindow.abyssWebSpeed,
        hide() { page.dispatchEvent(new Event('pagehide')); },
        visible(value) {
            document.hidden = !value;
            document.dispatchEvent(new Event('visibilitychange'));
        },
        async tick(count = 1) {
            await drain();
            for (let i = 0; i < count; i++) {
                host += 20;
                timer();
                await drain();
            }
        }
    };
}

for (const board of ['esp', 'pico']) {
    const sector = board === 'esp' ? 1019 : 4094;
    const address = sector * 4096 + 23;
    test(board + ' sees a short action with a held direction and clears both at pause', async () => {
        const page = await open(board, new Map());
        page.speed(200);
        page.key(1, true);
        page.key(16, true);
        page.key(16, false);
        await page.tick(9);
        assert.deepEqual(page.samples.slice(1), [...Array(8).fill(17), 1], 'lost tap or stuck action');
        assert(page.frames.includes(17), 'the tap reached no displayed frame');
        page.key(1, false);
        page.key(8, true);
        await page.tick();
        assert.equal(page.samples.at(-1), 8);
        page.key(16, true);
        page.active(false);
        page.key(16, false);
        const paused = page.samples.length;
        page.visible(false);
        page.visible(true);
        await page.tick(2);
        assert.equal(page.samples.length, paused, 'visibility must not cancel a menu pause');
        page.active(true);
        await page.tick();
        assert.equal(page.samples.at(-1), 0, 'stale input after resume');
    });

    test(board + ' flushes on visibility loss before the first periodic save', async () => {
        const saved = new Map();
        const page = await open(board, saved);
        page.memory[address] = 3;
        page.visible(false);
        await page.drain();
        assert.equal(saved.get(sector)?.[23], 3, 'hidden page lost its last change');
        page.visible(true);
        await page.tick();
        page.hide();
        await page.drain();
        assert.deepEqual(page.events, ['ready', 'sector-' + sector, 'terminate']);
    });

    test(board + ' drains writes before termination and restores the page on a fresh boot', async () => {
        const saved = new Map();
        const page = await open(board, saved);
        page.memory[address] = 7;
        page.hide();
        await page.drain();
        assert.deepEqual(page.events, ['ready', 'sector-' + sector, 'terminate']);
        assert.equal(saved.get(sector)[23], 7, 'terminated before the last sector arrived');
        const cold = await open(board, saved, true);
        assert.equal(cold.memory[address], 7, 'cold restore');
        assert.equal(cold.samples[0], 16, 'lost tap during asset fetch');
        cold.memory[address] = 0;
        cold.active(false);
        cold.hide();
        await cold.drain();
        assert.deepEqual(cold.events, ['ready', 'sector-' + sector, 'terminate']);
        assert.equal(saved.size, 0, 'restore of original bytes must delete the old page');
    });
}
