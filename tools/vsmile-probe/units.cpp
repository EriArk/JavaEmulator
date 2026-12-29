// SPDX-License-Identifier: GPL-3.0-only
#include "program.h"
#include "spg.h"
#include <array>
#include <cstdio>

using namespace pocket::spg;
using namespace probe;

namespace {
// A bounded decode pass with fixed registers. It checks that every first
// word can either retire or report a fault without escaping its budget.
void decodeTests() {
    Program p;
    p.put(0x4001, 0x123);
    Machine machine{};
    machine.cart = {p.bytes.data(), uint32_t(p.bytes.size())};
    assert(machine.reset());
    for (unsigned op = 0; op <= 0xffff; ++op) {
        auto &cpu = machine.s.cpu;
        cpu = {};
        cpu.r[sp] = 0x2000;
        cpu.r[1] = 0x8000;
        cpu.r[2] = 0xffff;
        cpu.r[pc] = 0x4000;
        p.put(0x4000, op);
        const unsigned cycles = machine.step();
        assert(cycles >= 2 && cycles <= 166 && cpu.address() <= addressMask);
        if (cpu.halted) assert(cpu.faultPC == 0x4000 && cpu.faultOp == op);
    }
}

void cpuTests() {
    Program p(0x40000);
    p.literal(0, 0x200);
    p.literal(1, 0x7fff);
    p.emit(0x0241); // signed overflow
    p.emit(0xde01); // jvs
    p.emit(0xffff);
    p.emit(0x2241); // positive result, signed borrow
    p.emit(0x1240); // adc
    p.emit(0x3240); // sbc
    p.emit(0x9579); // r2 = r1 lsr 4
    p.emit(0x9742); // r3 = r2 lsl 1
    p.emit(0x9983); // r4 = r3 rol 1
    p.emit(0x99a4); // r4 = r4 ror 1
    p.emit(0xd490); // push r1 and r2
    p.emit(0x9490); // pop into r3 and r4
    p.literal(2, 0xffff);
    p.emit(0x92f2); // r1 = ds:[r2++]
    p.emit(0x92ea); // r1 = ds:[r2--]
    p.emit(0xf20a); // r4:r3 = r1 unsigned * r2 signed
    p.emit(0xf091); // two-tap unsigned by signed FIR [sp], [r1]
    p.put(0xffff, 0x1234);
    p.put(0x10000, 0x5678);
    p.put(0xfff6, 0x4300);
    p.put(0x4300, 0x9a98);
    p.put(0xfffa, 0x4400);
    p.put(0x4400, 0x9a98);
    Machine machine{};
    machine.cart = {p.bytes.data(), uint32_t(p.bytes.size())};
    assert(machine.reset());
    auto &s = machine.s;
    auto &r = s.cpu.r;
    auto flags = [&] { return r[sr] & 0x3c0; };
    assert(machine.step() == 4 && machine.step() == 4);
    machine.step();
    assert(r[1] == 0x8000 && flags() == 0x200);
    assert(machine.step() == 4);
    machine.step();
    assert(r[1] == 0x7fff && flags() == 0xc0);
    machine.step();
    assert(r[1] == 0x8000 && flags() == 0x200);
    machine.step();
    assert(r[1] == 0x7fff && flags() == 0xc0);
    machine.step();
    assert(r[2] == 0x7ff && s.cpu.shift[0] == 15);
    machine.step();
    assert(r[3] == 0xffe && s.cpu.shift[0] == 14);
    machine.step();
    assert(r[4] == 0x1ffd && s.cpu.shift[0] == 12);
    machine.step();
    assert(r[4] == 0xffe && s.cpu.shift[0] == 14);
    machine.step();
    assert(r[0] == 0x1fe);
    machine.step();
    assert(r[3] == 0x7fff && r[4] == 0x7ff && r[0] == 0x200);
    machine.step();
    machine.step();
    assert(r[1] == 0x1234 && r[2] == 0 && machine.read(0x3d2f) == 1);
    machine.step();
    assert(r[1] == 0x5678 && r[2] == 0xffff && machine.read(0x3d2f) == 0);
    machine.step();
    assert(r[3] == 0xa988 && r[4] == 0xffff);
    r[1] = 0x300;
    s.m[0x200] = 2;
    s.m[0x201] = 3;
    s.m[0x300] = 4;
    s.m[0x301] = 5;
    assert(machine.step() == 26);
    assert(r[3] == 23 && r[4] == 0 && r[0] == 0x202 && r[1] == 0x302 && s.m[0x201] == 2);
    const unsigned resume = s.cpu.address();
    s.cpu.enabled = 3;
    machine.write(0x3d21, 0x400);
    machine.write(0x3d16, 0xffff);
    machine.write(0x3d17, 2);
    machine.write(0x3d18, 1);
    for (unsigned i = 0; i < 10; ++i) machine.tick(96);
    machine.step();
    assert(s.cpu.address() == 0x4400 && s.cpu.active == 1);
    machine.write(0x3d2e, 3);
    machine.step();
    assert(s.cpu.address() == 0x4300 && s.cpu.active == 3);
    machine.write(0x3d19, 1);
    machine.step();
    assert(s.cpu.address() == 0x4400 && s.cpu.active == 1);
    machine.step();
    assert(s.cpu.address() == resume && s.cpu.active == 0 && r[0] == 0x202);
    s.cpu.jump(0x1ffff);
    machine.write(0x3d2f, 63);
    p.put(0x1ffff, 0xf165);
    machine.step();
    assert(s.cpu.address() == 0x20000 && machine.read(0x3d2f) == 63 && !s.cpu.halted);
}

void busTests() {
    Program p(16u << 20);
    p.put(0x4000, 0x1234);
    p.put(0x404000, 0xbeef);
    p.put(0x7fffff, 0xabcd);
    Machine machine{};
    machine.cart = {p.bytes.data(), uint32_t(p.bytes.size())};
    assert(machine.reset());
    machine.write(0x4000, 0);
    assert(machine.read(0x4000) == 0x1234);
    machine.write(0x3d09, 2);
    machine.write(0x3d08, 2);
    assert(machine.read(0x4000) == 0xbeef && machine.read(0x3fffff) == 0xabcd);
    machine.write(0x3d06, 2);
    assert(machine.read(0x4000) == 0x1234);
    machine.cart.bytes = 0x20000;
    assert(machine.read(0x10000) == 0xffff);
    machine.write(0x3d25, 0x1211);
    machine.tick(32);
    assert(machine.read(0x3d27) == 0x83ff && (machine.read(0x3d22) & 0x2000));
    machine.write(0x3e00, 0x4000);
    machine.write(0x3e03, 0x3e02);
    machine.write(0x3e02, 1);
    assert(machine.s.busy == 2 && machine.read(0x3e02) == 0);
    machine.write(0x3e03, 0x3fff);
    machine.write(0x3e02, 2);
    assert(machine.read(0x3e03) == 1 && machine.read(0) == 0xffff);
    machine.write(0x2862, 4);
    machine.write(0x2870, 0);
    machine.write(0x2871, 1023);
    machine.write(0x2872, 2);
    assert(machine.read(0x2871) == 1 && machine.read(0x2fff) == 0xffff);
    assert(machine.interrupts() & 1);
    machine.write(0x2863, 4);
    assert(!(machine.interrupts() & 1));
}

void rasterTests() {
    Machine machine{};
    auto &m = machine.s.m;
    std::array<uint32_t, width> row;
    m[0x2812] = 2; // 6 bits per pixel
    m[0x2813] = 12;
    m[0x2814] = 0x100;
    m[0x2815] = 0x200;
    m[0x100] = 1;
    // Pack indices 1..8 independently, including both word crossings.
    for (unsigned i = 0; i < 8; ++i) {
        m[0x2b00 + i + 1] = i + 1;
        for (unsigned b = 0; b < 6; ++b) {
            const unsigned bit = i * 6 + b;
            if ((i + 1) & (32 >> b)) m[24 + bit / 16] |= 1u << ((bit % 16) ^ 7);
        }
    }
    machine.draw(row.data());
    assert(row[0] == 8 && row[2] == 24 && row[5] == 49 && row[7] == 66);
    m[0x200] = 0x10;
    machine.draw(row.data());
    assert(row[0] == 66 && row[7] == 8);
    m[0x2818] = 0x1000;
    m[0x2819] = 0x189;
    m[0x281a] = 0x400;
    m[0x281b] = 0x500;
    m[0x400] = 0x800;
    m[0x800] = 0x7c00;
    m[0x801] = 0x8000;
    m[0x282a] = 1;
    machine.draw(row.data());
    assert(row[0] == 0x7b0021 && row[1] == 57);
}

void audioTests() {
    Machine machine{};
    auto &m = machine.s.m;
    machine.write(0x3401, 64);
    m[0x3410] = 0xf000;
    m[0x3411] = 0x1000;
    machine.mix();
    assert(m[0x3412] == 0xb800 && m[0x3413] == 0x4800);
    m[0x3410] = m[0x3411] = 0x8000;
    m[0x3000] = 0x800;
    m[0x3001] = 0x1000;
    m[0x3003] = 127;
    m[0x3005] = 127;
    m[0x3200] = 4;
    m[0x340d] = 512;
    m[0x3415] = 1;
    m[0x800] = 0xe020;
    m[0x801] = 0xffff;
    machine.write(0x3400, 1);
    machine.mix(); machine.mix();
    assert(m[0x300b] == 0x2020 && m[0x3412] < 32768 && m[0x3413] == 32768);
    machine.mix(); machine.mix();
    assert(m[0x300b] == 0xe0e0 && m[0x3412] > 32768);
    machine.mix(); machine.mix();
    assert(m[0x340b] == 1 && machine.read(0x340f) == 0);
    machine.write(0x3000, 0x800);
    m[0x3001] = 0x9000;
    m[0x800] = 0x7777;
    machine.write(0x340b, 1);
    machine.mix(); machine.mix();
    assert(m[0x300b] == 0x800b && machine.s.voice[0].index == 8);
    machine.write(0x3404, 1);
    machine.write(0x3405, 0x8001);
    machine.envelope();
    assert(machine.interrupts() & 16);
    machine.write(0x3405, 0x4000);
    assert(!(machine.interrupts() & 16));
}
} // namespace

void units() {
    decodeTests();
    cpuTests();
    busTests();
    rasterTests();
    audioTests();
    std::puts("65,536 decode inputs, CPU, nested IRQ/FIQ, bank limits, DMA, 6 bpp, blending, PCM8 and ADPCM passed");
}
