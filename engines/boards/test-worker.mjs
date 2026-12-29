// SPDX-License-Identifier: GPL-3.0-only
// Node 22+. Use local, unmodified Formula 1 v1.0 inputs. No Android or network.
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {readFileSync} from 'node:fs';
import {join} from 'node:path';
import vm from 'node:vm';
import {fileURLToPath} from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const [fixtures, selection, mode, scripts] = process.argv.slice(2);
assert(fixtures && (!selection || ['esp', 'pico'].includes(selection)) && (!mode || mode === '--tap'),
    'Usage: node engines/boards/test-worker.mjs <firmware directory> [esp|pico [--tap [script directory]]]');
const runner = readFileSync(join(scripts ?? join(root, 'app/src/main/assets/boards/common'), 'worker.js'), 'utf8');
const hash = bytes => createHash('sha256').update(bytes).digest('hex');
function input(name, expected) {
    const data = readFileSync(join(fixtures, name));
    assert.equal(hash(data), expected, name);
    return data;
}

// Formula 1 has two right-aligned counters on the top row of the 128px LCD.
// Compare the black digit strokes on screen, independent of background colour.
function digits(frame, column) {
    let mask = '';
    for (let row = 0; row < 8; row++) {
        for (let x = column; x < column + 40; x++) {
            const pos = (128 * row + x) * 4;
            mask += frame[pos] < 32 && frame[pos+1] < 32 && frame[pos+2] < 32 ? '#' : '.';
        }
    }
    return mask;
}

async function play(board) {
    const esp = board === 'esp';
    const path = join(root, 'build', esp ? 'espboy' : 'thumby-color', 'assets/boards', board);
    const source = readFileSync(join(path, 'core.js'), 'utf8') + '\n' + runner;
    const wasm = readFileSync(join(path, 'core.wasm'));
    const game = esp
        ? input('ESPboy_Formula1.bin', '0c9f0241b17bf094cb194a65a2518b2d6c078a5bb35556b09f46b16bf401747d')
        : input('ThumbyColor_Formula1.uf2', '3bf377eccf459dbe1c05dd75eb36a0cd603d06cd368a052ce98a281ea7c940fb');
    const rom = esp
        ? input('esp8266.rom', '32f199bf10da9a08c6c4e1b556b29c7606656b8a6d04e4f17d5afa74e5d98c68')
        : new Uint8Array();
    const sector = esp ? 1019 : 4094;
    const saved = new Map(), frames = new Set();
    let audio = false, zero, high;
    for (const cold of [false, true]) {
        let next, screen, now = 10, lastChange = 0, longestGap = 0;
        // screen.js starts an offline blob worker. Run that same concatenated
        // script, advancing host time explicitly instead of using wall time.
        const worker = vm.createContext({
            WorkerGlobalScope: class {}, location: {href: 'blob:abyssme'},
            TextEncoder, TextDecoder, URL, performance: {now: () => now},
            setTimeout(callback) { next = callback; },
            postMessage({error, frame, pcm, changes}) {
                assert(!error, error);
                if (frame) {
                    const update = Buffer.from(frame);
                    assert.equal(update.length, 128 * 128 * 4);
                    if (!screen || !update.equals(screen)) lastChange = now;
                    screen = update;
                    frames.add(hash(screen));
                }
                if (pcm && pcm.some(value => value !== pcm[0])) audio = true;
                for (const [index, bytes] of changes ?? []) {
                    if (!bytes) saved.delete(index);
                    else {
                        assert.equal(bytes.length, 4096);
                        saved.set(index, Buffer.from(bytes));
                    }
                }
            }
        });
        worker.self = worker;
        vm.runInContext(source, worker, {filename: board + '-worker.js'});
        const send = (data) => worker.onmessage({data: {keys: 0, active: true, speed: 100, ...data}});
        await send({game, rom, wasm, saved: [...saved], active: !mode});
        const core = vm.runInContext('core', worker);
        if (mode === '--tap') {
            const step = core._board_step, drive = core._board_keys;
            let mask = 0, pressed = 0;
            core._board_keys = keys => { mask = keys; drive(keys); };
            // Charge an entire slice for each block from the start of input.
            // This also stops the boot slice on the first block past 4 guest seconds.
            core._board_step = count => {
                if (mask & 16) pressed++;
                const result = step(count);
                if (core._board_time_ms() >= 4000) now += 26;
                return result;
            };
            const control = keys => send({keys, speed:200});
            await control(0);
            for (let i = 0; core._board_time_ms() < 4000 && i < 200; i++) {
                now += 48;
                next();
            }
            assert(core._board_time_ms() >= 4000 && screen, 'missing startup display');
            frames.clear();
            await control(16);
            await control(0);
            // Only the final character in each five-digit field is lit. A
            // blank intro or the all-segments display must not pass as zero.
            const edge = '.'.repeat(34) + '#####.';
            const middle = '.'.repeat(34) + '#...#.';
            const expected = edge + middle.repeat(6) + edge;
            for (let i = 0; i < 1200 && core._board_time_ms() < 5400; i++) {
                now += 10;
                next();
                if (!mask && digits(screen, 16) === expected && digits(screen, 72) === expected) break;
            }
            assert(pressed && !mask, 'expected a sampled and released A tap');
            assert(frames.size > 1, 'static LCD after tap');
            assert.equal(digits(screen, 16), expected, 'high score');
            assert.equal(digits(screen, 72), expected, 'new race score');
            console.log(board, {pressedBlocks:pressed, distinctFrames:frames.size, guest:core._board_time_ms()});
            return;
        }
        if (cold) {
            const restored = vm.runInContext(`core.HEAPU8.slice(flash + ${sector * 4096},
                flash + ${(sector + 1) * 4096})`, worker);
            assert.deepEqual(Buffer.from(restored), saved.get(sector), 'restored flash page');
        }
        let started = false;
        // A long timeout masked repeated stalls in the Color timer handler.
        // Bound the first race in simulated time, independent of host load.
        const limit = cold ? 12000 : esp ? 180000 : 24000;
        while (now < limit) {
            now += 48;
            await send({keys: now > 4000 && now < 4400 ? 16 : 0});
            next();
            if (!cold && zero) longestGap = Math.max(longestGap, now - lastChange);
            if (screen && now > 4500 && now < 7500) {
                const left = digits(screen, 16), right = digits(screen, 72);
                if (!cold && left === right && left.includes('#') && !zero) zero = left;
                if (cold && left === high && right === zero) { started = true; break; }
            }
            if (!cold && saved.has(sector)) break;
        }
        await send({active: false});
        const before = core._board_time_ms();
        next();
        assert.equal(core._board_time_ms(), before, 'paused CPU');
        if (cold) {
            assert(started, 'cold race did not show the restored high score and a new score of zero');
            console.log(board, 'fresh worker restored the flash and displayed both counters', {guest: before});
            continue;
        }
        assert(frames.size > 8 && audio && zero, 'expected LCD updates, sound and initial score');
        const data = saved.get(sector);
        assert(data, `missing high score sector at ${before} guest ms`);
        assert.equal(data.readUInt16LE(0), 0xdbdb);
        const score = data.readInt32LE(2);
        assert(score > 0);
        let crc = 0;
        for (const byte of data.subarray(0, 6)) {
            crc ^= byte;
            for (let n = 0; n < 8; n++) crc = ((crc << 1) ^ ((crc & 128) ? 7 : 0)) & 255;
        }
        assert.equal(data[6], crc, 'Formula 1 save CRC');
        high = digits(screen, 16);
        assert.notEqual(high, zero);
        console.log(board, {distinctFrames: frames.size, longestGap, audio, sector, score, crc, guest: before});
    }
}
for (const board of selection ? [selection] : ['pico', 'esp']) await play(board);
