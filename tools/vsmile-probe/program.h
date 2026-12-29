// SPDX-License-Identifier: GPL-3.0-only
// Original unSP programs. No external images, assembler or SDK are used.
#pragma once
#include <cassert>
#include <cstdint>
#include <vector>

namespace probe {
using Bytes = std::vector<uint8_t>;

struct Program {
    Bytes bytes;
    unsigned here = 0x4000;

    explicit Program(unsigned size = 0x20000) : bytes(size, 0xff) { put(0xfff7, here); }
    void put(unsigned word, uint16_t value) {
        assert(2 * word + 1 < bytes.size());
        bytes[2 * word] = value;
        bytes[2 * word + 1] = value >> 8;
    }
    void emit(uint16_t value) { put(here++, value); }
    void literal(unsigned reg, uint16_t value) { emit(0x9108 | (reg << 9)); emit(value); }
    void load(unsigned reg, uint16_t addr) { emit(0x9110 | (reg << 9)); emit(addr); }
    void save(unsigned reg, uint16_t addr) { emit(0xd118 | reg | (reg << 9)); emit(addr); }
    void set(uint16_t addr, uint16_t value) { literal(1, value); save(1, addr); }
    void jump(unsigned addr) { emit(0xfe80); emit(addr); }
    void dma(uint16_t from, uint16_t to, uint16_t length) {
        set(0x3e00, from);
        set(0x3e03, to);
        set(0x3e02, length);
    }
};

inline Program systemProgram() {
    Program p(2u << 20);
    // An RGB555 bitmap line wraps from x=510 back to x=0.
    p.set(0x200, 0x6000);
    p.set(0x2814, 0x200);
    p.set(0x2815, 0x300);
    p.set(0x2810, 510);
    p.set(0x2813, 0x89);
    p.emit(0xee41); // jump to self
    p.put(0x61fe, 0x03e0);
    p.put(0x61ff, 0x001f);
    p.put(0x6000, 0x7c00);
    // The cartridge calls this routine through CSB3.
    p.here = 0x4200;
    p.set(0x2b00, 0x8000);
    p.set(0x2b01, 0x7fff);
    p.set(0x2b02, 0x001f);
    p.emit(0x9a90); // retf
    return p;
}

inline Program cartridgeProgram() {
    Program p;
    p.literal(0, 0x27f0);
    p.set(0x3d23, 0x80);
    p.emit(0xf070); p.emit(0x4200); // far call to the system palette routine
    p.set(0x2820, 0x6000 / 64);
    p.set(0x2822, 0x6000 / 64);
    p.set(0x2814, 0x400);
    p.set(0x400, 2);
    p.set(0x2813, 14); // repeat tile 2 across background 1
    p.dma(0x5000, 0x440, 4);
    p.set(0x2870, 0x440);
    p.set(0x2872, 4);
    p.set(0x2842, 1);
    p.put(0x5000, 1);
    p.put(0x5001, 0);
    p.put(0x5002, 0);
    p.put(0x5003, 0x1000);
    for (unsigned row = 0; row < 8; ++row) {
        p.put(0x6008 + row, row ? 0x5555 : 0x5500);
        p.put(0x6010 + row, 0xaaaa);
    }
    // Color lookup by the controller's four-bit combination.
    for (unsigned key = 0; key < 16; ++key) {
        const unsigned rgb = ((key & 12) ? 0x7c00 : 0) | ((key & 5) ? 0x03e0 : 0) |
                             ((key & 2) ? 31 : 0);
        p.put(0x6200 + key, key ? rgb : 0x7fff);
    }
    // A looping two-level 16-bit PCM wave with manual gain.
    for (unsigned i = 0; i < 32; ++i) p.put(0x6400 + i, i < 16 ? 0x2000 : 0xe000);
    p.put(0x6420, 0xffff);
    p.set(0x3000, 0x6400);
    p.set(0x3001, 0x6000);
    p.set(0x3002, 0x6400);
    p.set(0x3003, 0x407f);
    p.set(0x3005, 127);
    p.set(0x3204, 0x2000);
    p.set(0x3415, 1);
    p.set(0x3401, 127);
    p.set(0x3400, 1);
    // Select controller 1 and send a probe at approximately 9600 baud.
    p.set(0x3d0e, 256);
    p.set(0x3d0d, 256);
    p.set(0x3d0c, 256);
    p.set(0x3d33, 0x50);
    p.set(0x3d34, 0xff);
    p.set(0x3d30, 0xc1);
    p.set(0x3d35, 0x75);
    p.set(0x2862, 1);
    p.emit(0xf141); // IRQ on

    const unsigned poll = p.here;
    p.load(1, 0x3d31);
    p.emit(0xc309); p.emit(0x80); // test r1, 0x80
    p.emit(0x5e45); // branch back to poll if empty
    p.set(0x3d31, 1);
    p.load(1, 0x3d36);
    p.emit(0x9579); // r2 = r1 lsr 4
    p.emit(0x0460); // r2 += 32
    p.emit(0xd2c2); // [r2] = r1
    p.emit(0x4469); // cmp r2, 41 (color report)
    p.emit(0x4e05); // skip color lookup unless equal
    p.emit(0x0309); p.emit(0x6200 - 0x90);
    p.emit(0x92c1); // r1 = [r1]
    p.save(1, 0x2b01);
    p.jump(poll);

    // Apply held directions on each vertical blank and count interrupts.
    p.put(0xfff8, 0x4800);
    p.here = 0x4800;
    p.emit(0xd490); // push r1..r2
    p.set(0x2863, 1);
    p.load(1, 0x30);
    p.emit(0x0241);
    p.save(1, 0x30);
    for (unsigned axis = 0; axis < 2; ++axis) {
        p.load(1, axis ? 0x28 : 0x2c);
        p.load(2, 0x2c01 + axis);
        p.emit(0x4309); p.emit(axis ? 0x87 : 0xc7);
        p.emit(0x4e01); p.emit(0x0441); // increment for up or right
        p.emit(0x4309); p.emit(axis ? 0x8f : 0xcf);
        p.emit(0x4e01); p.emit(0x2441); // decrement for down or left
        p.save(2, 0x2c01 + axis);
    }
    p.emit(0x9090); // pop r1..r2
    p.emit(0x9a98); // reti
    return p;
}
} // namespace probe
