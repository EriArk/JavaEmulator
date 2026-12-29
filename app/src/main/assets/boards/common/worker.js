// SPDX-License-Identifier: GPL-3.0-only
let core, flash, original, previous, generation = 0, lastFrame = 0, lastSave = 0;
let audible = false;
let lastHost = 0, targetGuest = 0;
let active = true, speed = 100, keys = 0;
let pending = 0, driven = 0, closed = false;
const releaseAt = new Float64Array(9);

// A press and its release can both arrive between two CPU slices. Give each
// pin its own sampling window in guest time, even when host timers are late.
function driveKeys(guest) {
    if (!pending && keys === driven) return;
    let mask = keys;
    for (let i = 0; i < releaseAt.length; i++) {
        const bit = 1 << i;
        if (pending & bit) releaseAt[i] = guest + 64;
        if (guest < releaseAt[i]) mask |= bit;
    }
    pending = 0;
    if (driven !== mask) {
        driven = mask;
        core._board_keys(mask);
    }
}
function saveChanges() {
    const view = core.HEAPU8.subarray(flash, flash + original.length);
    const words = new Int32Array(view.buffer, view.byteOffset, view.length / 4);
    const changes = [];
    for (let i = 0; i < words.length; i++) {
        if (words[i] === previous[i]) continue;
        const sector = Math.floor(i / 1024), start = sector * 1024;
        previous.set(words.subarray(start, start + 1024), start);
        const offset = start * 4, data = view.slice(offset, offset + 4096);
        changes.push([sector, data.some((b, j) => b !== original[offset+j]) ? data : null]);
        i = start + 1023;
    }
    if (changes.length) postMessage({changes});
}
function run() {
    try {
        if (closed) return;
        if (!active) { setTimeout(run, 50); return; }
        const start = performance.now(), slice = Math.min(30, Math.max(1, 12 * speed / 100));
        const guest = core._board_time_ms();
        const elapsed = lastHost ? Math.min(50, start - lastHost) : 16;
        lastHost = start;
        targetGuest = Math.max(guest, Math.min(guest + 80, targetGuest + elapsed * speed / 100));
        let time = guest;
        for (let steps = 0; time < targetGuest && steps < 128; steps++) {
            driveKeys(time);
            if (!core._board_step(8192)) throw Error('Guest CPU stopped');
            if (performance.now() - start >= slice) break;
            time = core._board_time_ms();
        }
        const now = performance.now(), current = core._board_generation();
        if (current !== generation && now-lastFrame >= 32) {
            generation = current;
            lastFrame = now;
            const ptr = core._board_pixels(), frame = core.HEAPU8.slice(ptr, ptr + 65536).buffer;
            postMessage({frame}, [frame]);
        }
        const count = core._board_audio_take();
        if (count) {
            const ptr = core._board_audio(), pcm = core.HEAPU8.slice(ptr, ptr + count);
            if (audible || pcm.some(value => value !== 0)) {
                audible = pcm[count - 1] !== 0;
                postMessage({pcm}, [pcm.buffer]);
            }
        }
        if (now-lastSave > 1500) { saveChanges(); lastSave = now; }
        setTimeout(run, Math.max(0, 16 - slice));
    } catch (e) { postMessage({error:String(e)}); }
}
onmessage = async ({data}) => {
    if (closed) return;
    const wasActive = active;
    pending |= (data.keys & ~keys) | (data.pending || 0);
    ({active, keys, speed} = data);
    if (!active) {
        pending = driven = keys = 0;
        releaseAt.fill(0);
    }
    if (!data.game) {
        if (core && previous && wasActive && !active) {
            core._board_keys(0);
            saveChanges();
            lastHost = 0;
            targetGuest = core._board_time_ms();
        }
        if (data.close) {
            closed = true;
            postMessage({closed:true});
        }
        return;
    }
    try {
        core = await BoardModule({wasmBinary:data.wasm, print(){}, printErr(){}});
        if (closed) return;
        function copy(bytes) {
            if (!bytes.byteLength) return 0;
            const ptr = core._malloc(bytes.byteLength);
            if (!ptr) throw Error('Insufficient board memory');
            core.HEAPU8.set(new Uint8Array(bytes), ptr);
            return ptr;
        }
        const game = copy(data.game), rom = copy(data.rom);
        if (!core._board_open(game, data.game.byteLength, rom, data.rom.byteLength))
            throw Error('Unsupported board image or reset vector');
        core._free(game);
        core._free(rom);
        flash = core._board_flash();
        original = core.HEAPU8.slice(flash, flash + (data.rom.byteLength ? 4 : 16) * 1048576);
        for (const [sector, bytes] of data.saved) {
            if (!Number.isInteger(sector) || sector < 0 || sector >= original.length / 4096 || bytes.length !== 4096)
                throw Error('Invalid board flash sector');
            core.HEAPU8.set(bytes, flash + sector * 4096);
        }
        previous = new Int32Array(core.HEAPU8.slice(flash, flash + original.length).buffer);
        core._board_keys(0);
        if (data.migrate) postMessage({opened:true});
        run();
    } catch (e) { postMessage({error:String(e)}); }
};
