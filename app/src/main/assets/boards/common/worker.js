// SPDX-License-Identifier: GPL-3.0-only
let core, flash, original, previous, generation = 0, lastFrame = 0, lastSave = 0;
let audible = false;
let lastHost = 0, targetGuest = 0;
let active = true, speed = 100, keys = 0;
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
        if (!active) { setTimeout(run, 50); return; }
        const start = performance.now(), slice = Math.min(30, Math.max(1, 12 * speed / 100));
        const guest = core._board_time_ms();
        const elapsed = lastHost ? Math.min(50, start - lastHost) : 16;
        lastHost = start;
        targetGuest = Math.max(guest, Math.min(guest + 80, targetGuest + elapsed * speed / 100));
        while (core._board_time_ms() < targetGuest && performance.now() - start < slice) {
            if (!core._board_step(8192)) throw Error('Guest CPU stopped');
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
    const wasActive = active;
    ({active, keys, speed} = data);
    if (!data.game) {
        if (core && previous) {
            core._board_keys(keys);
            if (wasActive && !active) { saveChanges(); lastHost = 0; }
        }
        return;
    }
    try {
        core = await BoardModule({wasmBinary:data.wasm, print(){}, printErr(){}});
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
            if (Number.isInteger(sector) && sector >= 0 && sector < original.length / 4096 && bytes.length === 4096)
                core.HEAPU8.set(bytes, flash + sector * 4096);
        }
        previous = new Int32Array(core.HEAPU8.slice(flash, flash + original.length).buffer);
        core._board_keys(keys);
        run();
    } catch (e) { postMessage({error:String(e)}); }
};
