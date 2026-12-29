// SPDX-License-Identifier: GPL-3.0-only
// Run the actual application runtime and unchanged Archive game in two fresh
// processes. Only the small browser/asset interfaces below are simulated.
import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {cpSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync} from 'node:fs';
import {join, resolve} from 'node:path';
import {setImmediate as yieldTick} from 'node:timers/promises';
import {fileURLToPath, pathToFileURL} from 'node:url';

const here = fileURLToPath(new URL('.', import.meta.url));
const root = resolve(here, '../..');
const [previous, current, saves, phase] = process.argv.slice(2);
assert(previous && current, 'Usage: node engines/thumby/test-donut.mjs <RC11 assets> <staged assets>');
if (!phase) {
    const build = join(root, 'build');
    mkdirSync(build, {recursive: true});
    const temp = mkdtempSync(join(build, 'thumby-round-trip-'));
    try {
        const staged = join(temp, 'assets');
        cpSync(join(current, 'thumby'), join(staged, 'thumby'), {recursive: true});
        cpSync(join(here, 'bridge/src/main/assets/thumby/runtime.js'), join(staged, 'thumby/runtime.js'));
        for (const action of ['create', 'restore']) {
            execFileSync(process.execPath, [process.argv[1], previous, staged, join(temp, 'disk'), action],
                {stdio: 'inherit', timeout: 600000});
        }
    } finally {
        rmSync(temp, {recursive: true});
    }
    process.exit(0);
}

const create = phase === 'create';
const dir = resolve(create ? previous : current, 'thumby');
const rom = resolve(previous, 'rp2040/thumby.rom');
const game = join(root, 'archive/games/donut-clicker/DonutClicker.py');
const font = readFileSync(join(dir, 'lib/font5x7.bin'));
mkdirSync(saves, {recursive: true});
const sectors = readdirSync(saves).map(Number);
assert.equal(sectors.length === 0, create);
let now = 0, zero = 0, one = 0, frames = 0, writes = 0, savedAt = 0;
const handlers = {}, timers = new Set(), messages = [], errors = [];
globalThis.window = globalThis;
window.abyssWebSpeed = () => {};
window.addEventListener = (event, fn) => { handlers[event] = fn; };
window.postMessage = data => messages.push(() =>
    handlers.message({data, source: window, stopPropagation() {}}));
globalThis.setTimeout = (fn, delta = 0) => {
    const timer = {fn, at: now + Math.max(0, delta)};
    timers.add(timer);
    return timer;
};
globalThis.clearTimeout = timer => timers.delete(timer);
globalThis.performance = {now: () => now};
globalThis.localStorage = {getItem: () => null};
globalThis.AudioContext = class {
    createGain() { return {gain: {}, connect() {}}; }
    createOscillator() { return {frequency: {}, connect() {}, start() {}}; }
    suspend() {}
    resume() {}
};
const canvas = {
    createImageData(w, h) { return {data: new Uint8ClampedArray(w * h * 4)}; },
    fillText() {},
    putImageData({data}) {
        // Donut Clicker renders the count with the 5x7 font at (28, 0).
        const glyph = Buffer.alloc(5);
        for (let x = 0; x < 5; x++) for (let y = 0; y < 7; y++) {
            if (data[4 * (72 * y + x + 28)]) glyph[x] |= 1 << y;
        }
        if (glyph.equals(font.subarray(80, 85)) && !zero) zero = now;
        if (glyph.equals(font.subarray(85, 90)) && !one) one = now;
        if (!frames++) assert(create ? zero : one, 'unexpected first displayed count');
    }
};
globalThis.document = {addEventListener, querySelector: () => ({getContext: () => canvas})};
globalThis.fetch = async path => {
    const main = 'DonutClicker.py';
    if (path === '/game.json') return Response.json({files: [main], title: 'DonutClicker', main, sectors});
    const files = {'/bootrom.bin': rom, '/emulator-firmware.uf2': join(dir, 'firmware/micropython.uf2'),
        '/file/0': game};
    const target = /^\/disk\/\d+$/.test(path) ? join(saves, path.slice(6)) : files[path] ?? join(dir, path);
    return new Response(readFileSync(target));
};
globalThis.prompt = (what, value) => {
    if (what === 'thumby-write') {
        const [id, encoded] = value.split(':');
        assert.match(id, /^\d+$/);
        const bytes = Buffer.from(encoded, 'base64');
        assert.equal(bytes.length, 4096);
        writeFileSync(join(saves, id), bytes);
        writes++;
        if (bytes.includes('"donuts": 1') && !savedAt) savedAt = now;
    } else if (what !== 'thumby-frame') errors.push([what, value]);
    return 'ok';
};
await import(pathToFileURL(join(dir, 'runtime.js')));
let pressed = false;
for (now = 0; now < 40000 && !errors.length; now += 4) {
    if (!messages.length) await yieldTick();
    for (const timer of [...timers]) {
        if (timer.at <= now) { timers.delete(timer); timer.fn(); }
    }
    if (create && zero) {
        const down = now > zero + 200 && now < zero + 520;
        if (down !== pressed) { window.thumbyKey(27, down); pressed = down; }
    }
    if (messages.length) messages.shift()();
    if (create ? savedAt && now > savedAt + 500 : one && now > one + 500) break;
}
assert.deepEqual(errors, []);
assert(one && (create ? zero && savedAt : !zero));
console.log(phase, {frames, writes, zero, one, savedAt});
