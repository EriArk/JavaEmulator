// Exercise the guest's public ROM tables using the Thumby CPU implementation.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';

globalThis.window = {addEventListener() {}};
const [image, engine] = process.argv.slice(2);
const {RP2040} = await import(pathToFileURL(resolve(engine)));
const rom = readFileSync(image);
const cpu = new RP2040();
cpu.loadBootrom(new Uint32Array(rom.buffer, rom.byteOffset, rom.length / 4));
const endian = new DataView(new ArrayBuffer(8));
function words(value, double) {
    if (double) endian.setFloat64(0, value, true);
    else endian.setFloat32(0, value, true);
    return double ? [endian.getUint32(0, true), endian.getUint32(4, true)] : [endian.getUint32(0, true)];
}
function call(pc, ...args) {
    assert.ok(pc & 1);
    cpu.SP = 0x20020000;
    cpu.LR = 0x20000001;
    cpu.PC = pc & ~1;
    cpu.registers.set(args);
    for (let i = 0; cpu.PC !== 0x20000000; i++) {
        assert.ok(i < 20000, 'ROM function failed to return');
        cpu.executeInstruction();
    }
    assert.equal(cpu.SP, 0x20020000);
    return Array.from(cpu.registers.slice(0, 4));
}
function table(name) {
    const [addr] = call(rom.readUInt16LE(0x18), rom.readUInt16LE(0x16),
        name.charCodeAt(0) | name.charCodeAt(1) << 8);
    assert.ok(addr > 0 && addr < rom.length);
    return index => rom.readUInt32LE(addr + 4 * index);
}
for (const double of [false, true]) {
    const entry = table(double ? 'SD' : 'SF');
    const count = double ? 2 : 1;
    const w = v => words(v, double);
    assert.deepEqual(call(entry(2), ...w(2.5), ...w(-4)).slice(0, count), w(-10));
    assert.equal(call(entry(21), ...w(-2), ...w(1))[0], 0xffffffff);
    const pair = [...w(0), ...w(1)];
    assert.deepEqual(call(entry(18), ...w(0)).slice(0, pair.length), pair);
}
console.log('Both ROM lookup tables passed multiply, comparison and paired sine/cosine.');
