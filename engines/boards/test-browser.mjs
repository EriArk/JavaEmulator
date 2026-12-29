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

async function launch(board, saved, {earlyTap, rejectImage, refuseSector, storage = {},
        indexes = [...saved.keys()], romSize, pauseOnOpen} = {}) {
    const esp = board === 'esp';
    const first = esp ? 'esp-frame' : 'color-frame';
    const flash = 131072;
    const heap = new Uint8Array(flash + (esp ? 4 : 16) * 1048576);
    const toWorker = [], toScreen = [], samples = [], events = [], frames = [];
    let timer, host = 100, guest = 0, keys = 0, terminated = false, source, port, failure;
    // Under load one step takes longer than the worker's entire time slice.
    // Record only the levels actually visible to the emulated CPU.
    const core = {
        HEAPU8: heap, _malloc: () => 65536, _free() {}, _board_open: () => rejectImage ? 0 : 1,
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
        while (!terminated && (toWorker.length || toScreen.length)) {
            while (!terminated && toWorker.length) await worker.onmessage({data:toWorker.shift()});
            while (!terminated && toScreen.length) port.onmessage({data:toScreen.shift()});
        }
    }
    const assets = new Map([
        ['/core.js', '// Stand-in module'], ['/worker.js', runner],
        ['/game.bin', new Uint8Array(1)], ['/core.wasm', new Uint8Array(1)],
        ['/system.bin', new Uint8Array(romSize ?? (esp ? 65536 : 0))],
        ['/sectors.json', JSON.stringify(indexes)]
    ]);
    for (const [index, bytes] of saved) assets.set('/sector/' + index, bytes);
    class Storage {
        setItem(k, v) { this[k] = String(v); }
        getItem(k) { return this[k] ?? null; }
        removeItem(k) { delete this[k]; }
        clear() { for (const k of Object.keys(this)) delete this[k]; }
    }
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
            if (name === 'abyss-webos-restore') return JSON.stringify(storage);
            if (name === 'abyss-webos-save') { storage = JSON.parse(text); return 'ok'; }
            if (name === 'abyss-webos-error') { failure = text; return ''; }
            if (name === first) { events.push('ready'); return ''; }
            assert.equal(name, 'board-sector', text);
            const [index, data] = text.split(':');
            const bytes = Buffer.from(data, 'base64');
            events.push('sector-' + index);
            if (Number(index) === refuseSector || Number(index) >= (esp ? 1024 : 4096)) return '';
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
    if (pauseOnOpen) hostWindow.abyssWebActive(false);
    await drain();
    return {
        key, samples, frames, events, drain, memory:heap.subarray(flash),
        get failure() { return failure; },
        get storage() { return storage; },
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

async function open(board, saved, options) {
    const page = await launch(board, saved, options);
    assert.equal(page.failure, undefined);
    assert.deepEqual(page.events, ['ready']);
    return page;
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
        const cold = await open(board, saved, {earlyTap:true});
        assert.equal(cold.memory[address], 7, 'cold restore');
        assert.equal(cold.samples[0], 16, 'lost tap during asset fetch');
        cold.memory[address] = 0;
        cold.active(false);
        cold.hide();
        await cold.drain();
        assert.deepEqual(cold.events, ['ready', 'sector-' + sector, 'terminate']);
        assert.equal(saved.size, 0, 'restore of original bytes must delete the old page');
    });

    const last = board === 'esp' ? 1023 : 4095;
    const key = 'sector.' + last;
    const legacy = {note:'preserved', 'sector.0':Buffer.alloc(4096, 11).toString('base64'),
        [key]:Buffer.alloc(4096, 37).toString('base64')};

    test(board + ' rejects a corrupt legacy sector before writing any part of the save', async () => {
        for (const bad of [{[key]:''}, {[key]:'!'}, {[key]:'AQ=='}, {'sector.00':legacy[key]},
                {['sector.' + (last + 1)]:legacy[key]}]) {
            const saved = new Map();
            const storage = {...legacy, ...bad};
            const page = await launch(board, saved, {storage});
            assert.match(page.failure ?? '', /flash/i);
            assert.deepEqual(page.events, []);
            assert.deepEqual(page.storage, storage);
            assert.equal(saved.size, 0);
            assert.equal(page.samples.length, 0);
        }
    });

    test(board + ' leaves legacy storage intact when the image cannot start', async () => {
        const saved = new Map();
        const page = await launch(board, saved, {storage:legacy, rejectImage:true});
        assert.match(page.failure, /Unsupported board image/);
        assert.deepEqual(page.events, ['terminate']);
        assert.deepEqual(page.storage, legacy);
        assert.equal(saved.size, 0);
    });

    test(board + ' retries an interrupted legacy save without overwriting newer flash', async () => {
        const saved = new Map();
        const failed = await launch(board, saved, {storage:legacy, refuseSector:last});
        assert.match(failed.failure, /Cannot migrate/);
        assert.deepEqual(failed.events, ['sector-0', 'sector-' + last, 'terminate']);
        assert.equal(failed.samples.length, 0);
        assert.deepEqual(failed.storage, legacy);
        assert.equal(saved.get(0)[23], 11);
        saved.get(0)[23] = 42;
        const retry = await launch(board, saved, {storage:failed.storage, earlyTap:true});
        await retry.tick();
        assert.deepEqual(retry.events, ['sector-' + last, 'ready']);
        assert.equal(retry.samples[0], 16);
        assert.equal(retry.memory[23], 42);
        assert.equal(retry.memory[last * 4096 + 23], 37);
        assert.deepEqual(retry.storage, {note:'preserved'});
        retry.hide();
        await retry.drain();
        const cold = await open(board, saved, {storage:retry.storage});
        assert.deepEqual(cold.events, ['ready']);
        assert.equal(cold.memory[23], 42);
        assert.deepEqual(cold.memory.slice(last * 4096), new Uint8Array(4096).fill(37));
    });

    test(board + ' rejects a bad flash index before consuming legacy data', async () => {
        for (const indexes of [[last, last], [last + 1], ['0'], [-1], {}]) {
            const saved = new Map([[last, Buffer.alloc(4096, 83)]]);
            const page = await launch(board, saved, {indexes, storage:legacy});
            assert.match(page.failure ?? '', /flash/i);
            assert.deepEqual(page.events, []);
            assert.deepEqual(page.storage, legacy);
            assert.equal(saved.size, 1);
            assert.equal(saved.get(last)[23], 83);
        }
    });

    test(board + ' respects a pause while opening legacy flash', async () => {
        const saved = new Map([[last, Buffer.alloc(4096, 83)]]);
        const page = await launch(board, saved, {storage:legacy, earlyTap:true, pauseOnOpen:true});
        await page.tick();
        assert.deepEqual(page.events, ['sector-0']);
        assert.deepEqual(page.storage, {note:'preserved'});
        assert.equal(page.samples.length, 0);
        page.active(true);
        await page.tick();
        assert.equal(page.samples[0], 0);
        assert.equal(page.memory[last * 4096 + 23], 83);
        assert.deepEqual(page.events, ['sector-0', 'ready']);
    });
}

test('esp rejects a short system image before legacy migration', async () => {
    const storage = {'sector.1':Buffer.alloc(4096, 19).toString('base64')};
    const saved = new Map();
    const page = await launch('esp', saved, {storage, romSize:65535});
    assert.match(page.failure ?? '', /ESP8266/);
    assert.equal(saved.size, 0);
    assert.deepEqual(page.storage, storage);
    assert.equal(page.samples.length, 0);
});
