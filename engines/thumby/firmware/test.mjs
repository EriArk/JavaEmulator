// SPDX-License-Identifier: GPL-3.0-only
// Run from the repository root after staging the two guests and the JS runtime.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';

globalThis.window = {addEventListener() {}};
const runtime = new URL('../../../build/thumby/assets/thumby/rp2040/', import.meta.url);
const {RP2040} = await import(new URL('rp2040.js', runtime));
const {USBCDC} = await import(new URL('usb/cdc.js', runtime));
const {MockClock} = await import(new URL('../../../test/mock-clock.mjs', runtime));
const clock = new MockClock();
const board = new RP2040(clock);
board.logger = {debug() {}, info() {}, warn() {}, error() {}};

const rom = readFileSync('build/rp2040-boot/assets/rp2040/thumby.rom');
board.loadBootrom(new Uint32Array(rom.buffer, rom.byteOffset, rom.length / 4));
const image = readFileSync('build/thumby/assets/thumby/firmware/micropython.uf2');
for (let i = 0; i < image.length; i += 512) {
    const address = image.readUInt32LE(i + 12) - 0x10000000;
    board.flash.set(image.subarray(i + 32, i + 32 + image.readUInt32LE(i + 16)), address);
}

const events = [];
board.onScreenAddr = addr => events.push(['framebuffer', addr]);
board.onAudioFreq = hz => events.push(['tone', hz]);
board.onBrightness = value => events.push(['brightness', value]);
const handleTrap = board.onBreak;
board.onBreak = code => {
    if (code !== 31) return handleTrap(code);
    if (board.PC < 0x4000) {
        const [start, length] = board.registers;
        board.flash.fill(255, start, start + length);
    } else {
        events.push(['refresh']);
    }
    board.PC = board.LR & ~1;
};
const serial = new USBCDC(board.usbCtrl);
const command = ['import emulator as e', 'e.screen_breakpoint(0x20001000)',
    'e.audio_breakpoint(440)', 'e.brightness_breakpoint(63)', 'e.update_breakpoint()',
    'print("guest", 7*8)'].join('; ');
let output = '';
serial.onDeviceConnected = () => {
    for (const byte of Buffer.from('\r' + command + '\r')) serial.sendSerialByte(byte);
};
serial.onSerialData = chunk => { output += Buffer.from(chunk).toString(); };
board.PC = 0x10000000;
board.stopped = false;
for (let tick = 0; tick < 16000 && !board.stopped && !output.includes('guest 56'); tick++) {
    for (let i = 0; i < 1000 && !board.waiting && !board.stopped; i++) board.executeInstruction();
    clock.advance(200);
}
assert.match(output, /guest 56/);
assert.deepEqual(events, [['framebuffer', 0x20001000], ['tone', 440], ['brightness', 63], ['refresh']]);
console.log('MicroPython executed all four Thumby emulator callbacks and returned to the REPL command.');
