// SPDX-License-Identifier: GPL-3.0-only
// Node 22+. Exercise the board ABI without a game, ROM, assembler or emulator offsets.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {createRequire} from 'node:module';
import {resolve} from 'node:path';
import {fileURLToPath} from 'node:url';

function alarmImage() {
    const uf2 = Buffer.alloc(512);
    const base = 0x10000000;
    [0x0a324655, 0x9e5d5157, 0x2000, base, 256, 0, 1, 0xe48bff59]
        .forEach((word, i) => uf2.writeUInt32LE(word, i * 4));
    uf2.writeUInt32LE(0x0ab16f30, 508);
    const flash = uf2.subarray(32, 288);
    flash.writeUInt32LE(0x20081000, 0);
    flash.writeUInt32LE(base + 0x51, 4);
    flash.writeUInt32LE(base + 0x9f, 19 * 4);

    // Original Thumb program. r4 points at a shared handshake word, initially zero.
    // The two cores must use different D8 values even when interleaved per instruction.
    const code = [
        // Reset at +0x50. Launch core 1 via FIFO with 0, 0, 1, VTOR, SP, PC.
        0x4c23, 0x2000, 0x4923, 0x6008, 0x6008, 0x2001, 0x6008,
        0xf04f, 0x5080, 0x6008, 0x4820, 0x6008, 0x4820, 0x6008,
        // Enable IRQ 3 and TIMER0 alarm 3, arm it 64 us ahead, wait for state 3.
        0x4d20, 0x2008, 0x4920, 0x6008, 0x6428, 0x6aa8, 0x3040, 0x61e8,
        0x6820, 0x2803, 0xd1fc,
        // After exception return, send RAMWR to SPI0, raise GPIO16 and copy
        // 16 bytes starting at r4 + 8 to the LCD as eight RGB565 pixels.
        0x491d, 0x202c, 0x6008, 0x4a1c, 0x2001, 0x0400, 0x6010,
        0x2310, 0x7a20, 0x6008, 0x3401, 0x3b01, 0xd1fa, 0xe7fe,
        // IRQ at +0x9e. VLDR D8, -1 (cancelled deadline). Clear INTR, signal 1,
        // wait for 2, VSTR D8 to r4 + 8, signal 3, BX LR.
        0xed9f, 0x8b0c, 0x2008, 0x63e8, 0x2001, 0x6020, 0x6820, 0x2802, 0xd1fc,
        0xed84, 0x8b02, 0x2003, 0x6020, 0x4770,
        // Core 1 at +0xba. Wait for 1, VLDR a different D8, VSTR to r4 + 16, signal 2.
        0x4c09, 0x6820, 0x2801, 0xd1fc, 0xed9f, 0x8b05, 0xed84, 0x8b04,
        0x2002, 0x6020, 0xe7fe
    ];
    assert.equal(0x50 + code.length * 2, 0xd0);
    code.forEach((halfword, i) => flash.writeUInt16LE(halfword, 0x50 + i * 2));
    [0xffffffff, 0xffffffff, 0x12345678, 0xabcdef01,
        0x20001000, 0xd0000054, 0x20080000, base + 0xbb,
        0x400b0000, 0xe000e100, 0x40080008, 0xd0000014]
        .forEach((word, i) => flash.writeUInt32LE(word, 0xd0 + i * 4));
    return uf2;
}

const path = process.argv[2] ??
    fileURLToPath(new URL('../../build/thumby-color/assets/boards/pico/', import.meta.url));
const factory = createRequire(import.meta.url)(resolve(path, 'core.js'));
const core = await factory({wasmBinary: readFileSync(resolve(path, 'core.wasm')), print() {}, printErr() {}});
const image = alarmImage();
const ptr = core._malloc(image.length);
core.HEAPU8.set(image, ptr);
assert.equal(core._board_open(ptr, image.length, 0, 0), 1);
core._free(ptr);
assert.equal(core._board_step(8192), 1, 'guest halted');
assert.equal(core._board_generation(), 8, 'alarm, peer handshake or exception return stalled');
const data = Buffer.alloc(16);
for (let i = 0; i < 8; ++i) {
    const offset = core._board_pixels() + i * 4;
    const [r, g, b] = core.HEAPU8.subarray(offset, offset + 3);
    data.writeUInt16BE((r >> 3) << 11 | (g >> 2) << 5 | (b >> 3), i * 2);
}
assert.equal(data.toString('hex'), 'ffffffffffffffff7856341201efcdab', 'D8 across dual-core steps');
console.log('TIMER0 IRQ 3 returned with both D8 values intact');
