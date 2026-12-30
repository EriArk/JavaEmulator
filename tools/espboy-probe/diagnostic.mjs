// SPDX-License-Identifier: GPL-3.0-only
// Original, in-memory inputs for the ESPboy board ABI. No SDK or ROM services.
const idle = 0xffff06; // Xtensa J to self, relative to PC + 4

function resetElf() {
    // ELF32, EM_XTENSA, one read-only executable segment at the reset vector.
    // The board starts at the flash entry. An unexpected reset cannot draw.
    const elf = new Uint8Array(65536);
    const header = new DataView(elf.buffer);
    const vector = 0x40000080;
    elf.set([0x7f, 69, 76, 70, 1, 1, 1]);
    header.setUint16(16, 2, true);
    header.setUint16(18, 94, true);
    header.setUint32(20, 1, true);
    header.setUint32(24, vector, true);
    header.setUint32(28, 52, true);
    header.setUint16(40, 52, true);
    header.setUint16(42, 32, true);
    header.setUint16(44, 1, true);
    [1, 0x80, vector, vector, 4, 4, 5, 4].forEach((v, i) => header.setUint32(52 + i * 4, v, true));
    header.setUint32(0x80, idle, true);
    return elf;
}

function displayImage() {
    const code = [], literals = [];
    const emit = op => code.push(op & 255, (op >> 8) & 255, (op >> 16) & 255);
    function load(reg, value) {
        // L32R counts backwards from the word-aligned PC. Grow the pool down.
        const back = literals.push(value) + Math.ceil(code.length / 4);
        emit(1 | (reg << 4) | (-back << 8));
    }
    const store = (src, base, offset) => emit(0x6002 | (src << 4) | (base << 8) | (offset / 4 << 16));
    const bnez = (reg, target) => emit(0x56 | (reg << 8) | ((target - code.length - 4) << 12));
    const spi = 2, dc = 3, start = 4, value = 5;
    function write(base, offset, word) {
        load(value, word);
        store(value, base, offset);
    }
    function send() {
        store(start, spi, 0);
        const poll = code.length;
        emit(0x2262); // L32I a6, a2, 0
        bnez(6, poll);
    }
    function transfer(data, bytes) {
        write(dc, 0, data);
        write(spi, 0x20, (bytes.length * 8 - 1) << 17); // USER1 MOSI bit count minus one
        write(spi, 0x40, bytes.reduceRight((word, byte) => word * 256 + byte, 0));
        send();
    }
    load(spi, 0x60000100); // HSPI
    load(dc, 0x60000768); // GPIO16 output
    load(start, 1 << 18); // SPI_USR
    write(dc, 0x0c, 1); // enable GPIO16
    write(spi, 0x1c, 1 << 27); // MOSI only
    transfer(0, [0x2a]); // ST7735 column and row windows include the panel offsets
    transfer(1, [0, 2, 0, 129]);
    transfer(0, [0x2b]);
    transfer(1, [0, 3, 0, 130]);
    transfer(0, [0x2c]); // RAMWR
    write(dc, 0, 1);
    write(spi, 0x20, 511 << 17);
    for (const rgb565 of [0xf800, 0x07e0, 0x001f, 0xffff]) {
        // HSPI sends the low byte first. Queue two big-endian pixels per word.
        const pixel = (rgb565 >> 8) | ((rgb565 & 255) << 8);
        load(value, pixel | (pixel << 16));
        for (let i = 0; i < 16; i++) store(value, spi, 0x40 + i * 4);
        load(7, 128); // 128 transfers of 32 pixels per band
        const repeat = code.length;
        send();
        emit(0xffc772); // ADDI a7, a7, -1
        bnez(7, repeat);
    }
    emit(idle);

    // One ESP8266 E9 segment in instruction RAM, then padding and XOR checksum.
    const entry = literals.length * 4;
    const size = entry + Math.ceil(code.length / 4) * 4;
    const image = new Uint8Array(Math.ceil((16 + size + 1) / 16) * 16);
    const view = new DataView(image.buffer);
    image.set([0xe9, 1, 0, 0x40]);
    view.setUint32(4, 0x40100000 + entry, true);
    view.setUint32(8, 0x40100000, true);
    view.setUint32(12, size, true);
    literals.reverse().forEach((v, i) => view.setUint32(16 + i * 4, v, true));
    image.set(code, 16 + entry);
    image[image.length - 1] = image.subarray(16, 16 + size).reduce((xor, b) => xor ^ b, 0xef);
    return image;
}

export function espDiagnostic() {
    // Independent RGBA8 reference, 128 x 128 in row order from the top left.
    const rgba = new Uint8Array(128 * 128 * 4);
    const bands = [[255, 0, 0, 255], [0, 255, 0, 255], [0, 0, 255, 255], [255, 255, 255, 255]];
    for (let i = 0; i < 128 * 128; i++) rgba.set(bands[Math.floor(i / (128 * 32))], 4 * i);
    return {game: displayImage(), rom: resetElf(), rgba};
}

// Run directly with Node 24. Imports also work in a browser without Node modules.
if (import.meta.main) {
    const {default: assert} = await import('node:assert/strict');
    const {readFileSync} = await import('node:fs');
    const {createRequire} = await import('node:module');
    const {resolve} = await import('node:path');
    const dir = process.argv[2] ?? 'build/espboy/assets/boards/esp';
    const factory = createRequire(import.meta.url)(resolve(dir, 'core.js'));
    const core = await factory({wasmBinary: readFileSync(resolve(dir, 'core.wasm'))});
    const {game, rom, rgba} = espDiagnostic();
    const flash = core._malloc(game.length), system = core._malloc(rom.length);
    assert.ok(flash && system);
    core.HEAPU8.set(game, flash);
    core.HEAPU8.set(rom, system);
    assert.equal(core._board_open(flash, game.length, 0, 0), 0, 'missing system input accepted');
    assert.equal(core._board_open(flash, game.length, system, rom.length), 1, 'board open failed');
    core._free(flash);
    core._free(system);
    assert.equal(core._board_generation(), 0);
    let slices = 0;
    while (core._board_generation() < 128 * 128 && slices < 64) {
        assert.equal(core._board_step(8192), 1, 'guest stopped');
        slices++;
    }
    assert.equal(core._board_generation(), 128 * 128, 'incomplete frame or extra writes');
    assert.equal(core._board_step(8192), 1);
    assert.equal(core._board_generation(), 128 * 128, 'unexpected redraw');
    const ptr = core._board_pixels();
    const frame = core.HEAPU8.subarray(ptr, ptr + rgba.length);
    const mismatch = rgba.findIndex((byte, i) => frame[i] !== byte);
    assert.equal(mismatch, -1, 'first mismatched ST7735 RGBA byte');
    console.log(`Node ${process.version}, ${game.length} + ${rom.length} bytes, ${slices} slices, 16384 RGBA pixels OK`);
}
