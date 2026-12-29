// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "leapster/hardware.h"
#include <cassert>

// Emit the small ARC programs used by the tests. No assembler, SDK, emulator
// libraries, player data or reference binaries are needed.
namespace diagnostic {
using namespace pocket::leap;
struct Program {
    std::vector<Byte> &data;
    unsigned pos = 0;
    void half(unsigned v) {
        assert(pos + 2 <= data.size());
        data[pos++] = Byte(v);
        data[pos++] = Byte(v >> 8);
    }
    void word(Word op) { half(op >> 16); half(op); }
    static Word b(unsigned reg) { return ((reg & 7) << 24) | ((reg >> 3) << 12); }
    void mov(unsigned reg, Word value) { word(0x200a0f80 | b(reg)); word(value); }
    void jump(Word address) { word(0x20200f80); word(address); }
    void read(Word reg, Word addr) { word(0x16007000 | reg); word(addr); }
    void store(Word reg, Word addr, bool byte = false) {
        word(0x1e007000 | (reg << 6) | (byte ? 2 : 0));
        word(addr);
    }
    void io(Word addr, Word val) { mov(15, val); store(15, ioBase + addr); }
    void sleep() { word(0x216f003f); }
    void resume() { word(0x20208740); } // J.F [ilink1]
    void shift(unsigned reg, unsigned n) { word(0x28410000 | b(reg) | (n << 6) | reg); }
};

inline void boot(std::vector<Byte> &bytes) {
    Program p{bytes};
    p.jump(resetVector + 0x200);
    for (unsigned i = 3; i < 32; ++i) {
        p.pos = i * 8;
        if (i == 16 || i == 26) p.jump(cartBase + (i == 16 ? 0x500 : 0x400));
        else p.resume();
    }
    p.pos = 0x200;
    p.read(0, ioBase + 0x9004);
    p.word(0x20518680); // BTST r0,26 (slot empty)
    p.word(0x20e00f81); // J.EQ [limm]
    p.word(cartBase);
    p.io(0x808c, panel);
    p.io(0x8090, 0x80000003);
    p.mov(1, 0x1ce003ff);
    p.store(1, videoBase);
    p.sleep();
}

inline void cartridge(std::vector<Byte> &bytes, bool second) {
    Program p{bytes};
    p.io(0x808c, panel);
    p.io(0x8090, 0x80000003);
    p.io(0x8804, cartBase + 0x2000);
    p.io(0x8808, 40);
    p.io(0x880c, panel);
    p.io(0x8800, 0x1b);
    for (unsigned y = 0; y < panel; ++y)
        for (unsigned x = 0; x < panel; ++x)
            bytes[0x2000 + y * panel + x] = Byte((x / 20) * 32 + (y / 20) * 4 + ((x ^ y) & 3));
    // Display the pre-boot cartridge count and advance it. A second pixel
    // uses the shared system EEPROM only on the original console.
    for (unsigned i = 0; i < (second ? 1u : 2u); ++i) {
        Word cmd = 0x400000 | (i == 0 ? 0x2500 : 0x2600);
        p.io(0x30, cmd);
        p.read(0, ioBase + 0x38);
        p.store(0, videoBase + 16 + i, true);
        p.half(0xe001); // ADD_S r0,r0,1
        p.word(0x20050f80); // OR r0,r0,limm
        p.word(cmd);
        p.store(0, ioBase + 0x30);
        p.io(0x34, 2);
    }
    // Loop a generated 32-byte waveform on voice 0.
    for (unsigned i = 0; i < 32; ++i) bytes[0x1000 + i] = i < 16 ? 0x2a : 0xaa;
    p.io(0x40c4, 0x8000);
    p.io(0x40c8, 0x1000);
    p.io(0x4104, 0x1020);
    p.io(0x4108, 0x1000);
    p.io(0x413c, 0x4000);
    p.io(0x415c, 0x8000);
    p.io(0x2070, 0x80);
    p.mov(4, videoBase + 80 * panel + 75);
    p.mov(5, panel);
    if (second) p.io(0x48, 5u << 20);
    p.io(0x90, second ? 0x8001 : 0x8000);
    p.io(0xd408, 100000);
    p.io(0xd400, 0);
    p.io(0xd404, 1);
    p.word(0x20690080); // FLAG 2
    if (p.pos & 2) p.half(0x78e0); // align the sleep loop to PCL
    assert(p.pos < 0x400 && !(p.pos & 3));
    p.sleep();
    p.half(0xf1fe); // B_S -4
    p.pos = 0x400;
    p.read(2, ioBase + 0x4c);
    p.store(2, videoBase);
    p.half(0xe301); // ADD_S r3,r3,1
    p.store(3, videoBase + 8, true);
    // A four-pixel cursor moves one row or column per timer tick. Press
    // A to turn it blue. Run the entire input path on the guest CPU.
    auto stamp = [&] {
        for (unsigned offset : {0u, 1u, panel, panel + 1})
            p.word(0x1c000002 | (offset << 16)); // STB r0,[r4,offset]
    };
    p.mov(0, 0);
    stamp();
    p.word(0x225187c0); // BTST r2,31
    p.word(0x24c20141); // SUB.EQ r4,r4,r5
    p.word(0x22518200); // BTST r2,8
    p.word(0x24c00141); // ADD.EQ r4,r4,r5
    p.word(0x22518240); // BTST r2,9
    p.word(0x24c20061); // SUB.EQ r4,r4,1
    p.word(0x225181c0); // BTST r2,7
    p.word(0x24c00061); // ADD.EQ r4,r4,1
    p.word(0x240c8f80); p.word(videoBase + panel);
    p.word(0x24ca0f85); p.word(videoBase + 80 * panel + 75); // MOV.LO
    p.word(0x240c8f80); p.word(videoBase + (panel - 1) * panel - 1);
    p.word(0x24ca0f86); p.word(videoBase + 80 * panel + 75); // MOV.HS
    p.mov(0, 255);
    p.word(0x22518380); // BTST r2,14
    p.word(0x20ca00e1); // MOV.EQ r0,3
    stamp();
    p.resume();
    assert(p.pos <= 0x500);
    p.pos = 0x500;
    if (!second) {
        p.read(1, ioBase + 0xa0);
        p.read(1, ioBase + 0xa0);
    }
    p.read(1, ioBase + 0xa0);
    p.shift(1, 8);
    p.store(1, videoBase + 4, true);
    if (!second) {
        p.read(1, ioBase + 0xa0);
        p.shift(1, 8);
        p.store(1, videoBase + 5, true);
        for (unsigned i = 0; i < 13; ++i) p.read(1, ioBase + 0xa0);
    }
    p.io(0x80, 0x100);
    p.resume();
}
} // namespace diagnostic
