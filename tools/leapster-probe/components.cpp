// SPDX-License-Identifier: GPL-3.0-only
#include "program.h"
#include <cstdio>
#include <zlib.h>

using namespace diagnostic;
using namespace pocket;

namespace {
void dispatch(Machine &m, Word opcode, Word literal = 0) {
    Program p{m.bios};
    m.s.cpu.pc = resetVector;
    p.word(opcode);
    p.word(literal);
    m.step();
    assert(m.s.fault == LeapsterFault::None);
}

void cpu(Machine &m) {
    auto &c = m.s.cpu;
    auto &r = c.reg;
    m.reset();
    r[0] = 0xffffffff;
    dispatch(m, 0x20408041); // ADD.F r1,r0,1
    assert(r[1] == 0 && c.status == 0xa00);
    dispatch(m, 0x21018042); // ADC.F r2,r1,r1
    assert(r[2] == 1 && c.status == 0);
    dispatch(m, 0x21428041); // SUB.F r1,r1,1
    assert(r[1] == 0xffffffff && c.status == 0x600);
    r[0] = 0x7fffffff;
    dispatch(m, 0x20408041);
    assert(r[1] == 0x80000000 && c.status == 0x500);
    dispatch(m, 0x20ca0f81, 0x4422); // false MOV.EQ consumes the literal
    assert(r[0] == 0x7fffffff && c.pc == resetVector + 8);
    dispatch(m, 0x20ca0f82, 0x4422);
    assert(r[0] == 0x4422);
    dispatch(m, 0x28030f82, 32); // ROR r2,r0,32
    assert(r[2] == 0x4422);
    dispatch(m, 0x20200000); // J [r0]
    assert(c.pc == 0x4422);
    r[0] = 0x80000001;
    dispatch(m, 0x280400be); // MUL64 r0,r2
    assert(r[57] == 0x4422 && r[58] == 0x4422 && r[59] == Word(-0x2211));

    // Check a complete short loop, a taken branch to its end and a delayed
    // call with a six-byte slot. The link skips the slot's inline literal.
    Program p{m.bios};
    p.mov(60, 3);
    p.word(0x20a80100); // LP +8
    p.half(0xe101);
    p.half(0x78e0);
    p.word(0x20230f80);
    p.word(resetVector + 0x80);
    p.half(0x72cf); // MOV_S r2,limm
    p.word(0x87654321);
    m.reset();
    for (int i = 0; i < 8; ++i) m.step();
    assert(c.pc == resetVector + 16 && r[1] == 3 && !r[60]);
    m.step();
    assert(c.delay == 2);
    m.step();
    assert(c.pc == resetVector + 128 && r[31] == resetVector + 30 && r[2] == 0x87654321);
    p.pos = 12;
    p.word(0x00040000); // B +4 to LP_END
    m.reset();
    m.step(); m.step(); m.step();
    assert(c.pc == resetVector + 16 && r[60] == 3);
    c.end = 0;
    r[4] = ramBase;
    r[1] = 0x80abfe55;
    dispatch(m, 0x1c040050); // ST.AB r1,[r4,4]
    assert(m.read(ramBase + 3) == r[1] && r[4] == ramBase + 4);
    dispatch(m, 0x14ff80c2); // LDB.X r2,[r4,-1]
    assert(r[2] == 0xffffff80);
    r[28] = ramBase + 128;
    dispatch(m, 0xc1e1c2c1); // PUSH_S r1, POP_S r2
    m.step();
    assert(r[1] == r[2] && r[28] == ramBase + 128);
    c.xy[8] = 0x00030001;
    for (unsigned i = 0; i < 4; ++i) {
        r[0] = i + 10;
        dispatch(m, 0x200a4000); // MOV x0_u0,r0
    }
    assert(c.bank[0][0][0] == 13 && c.xy[0] == 1);
    c.xy[25] = ramBase;
    c.xy[26] = 0;
    m.burst(11);
    assert(m.read(ramBase) == 13 && m.read(ramBase + 8) == 12);
    r[0] = r[1] = 0x40004000;
    dispatch(m, 0x280c0042); // MULDW
    assert(r[2] == 0x10001000);
    dispatch(m, 0x28100042); // MACDW
    assert(r[2] == 0x20002000);
    m.reset();
    c.status = 6;
    c.levels = 1u << 16;
    m.irq(16); m.irq(29);
    m.interrupt();
    assert(c.pc == resetVector + 128 && r[30] == resetVector && c.status == 0);
    dispatch(m, 0x20208780);
    assert(c.status == 6);
    m.interrupt();
    assert(c.pc == resetVector + 232 && r[29] == resetVector && c.status == 4);
    m.reset();
    p.pos = 0;
    p.half(0x79e0); // UNIMP_S
    m.step();
    assert(m.s.fault == LeapsterFault::Instruction && c.pc == resetVector && c.opcode == 0x79e0);
    m.reset();
    c.pc = cartBase + 2 * MiB;
    m.step();
    assert(m.s.fault == LeapsterFault::Fetch);
    m.reset();
    p.pos = 0;
    p.half(0xf000); // B_S to self, no sleep
    auto before = c.instructions;
    m.run(frameCycles);
    assert(c.instructions == before + 800000 && c.pc == resetVector);
    // Restore a frame boundary for the component checks that follow.
    ++m.s.frames;
    std::puts("CPU, flags, loops, delay slots, DSP, IRQ and faults passed");
}

void lcd(Machine &m) {
    m.reset();
    m.write(videoBase, 0x00bcda34);
    m.write(ioBase + 0x808c, 240);
    m.write(ioBase + 0x8090, 0x80000004);
    std::vector<Word> pixels(panel * panel + 2, 1);
    m.draw(pixels.data() + 1);
    assert(pixels[1] == 0xffdd3344 && pixels[2] == 0xffaabbcc && pixels.front() == 1 && pixels.back() == 1);
    m.write(ioBase + 0x808c, ~0u);
    m.draw(pixels.data() + 1);
    assert(pixels[161] == 0xff000000);
    m.write(ioBase + 0x8808, ~0u);
    m.write(ioBase + 0x880c, ~0u);
    m.write(ioBase + 0x8800, 0x1b);
    assert(m.s.fault == LeapsterFault::Transfer && m.read(videoBase) == 0x00bcda34);
    m.reset();
    m.transfers = 0;
    assert(m.transfer(4 * MiB) && !m.transfer(4) && m.s.fault == LeapsterFault::Budget);
    m.transfers = 0;
    std::puts("Packed LCD, stride, bounds and DMA limits passed");
}
void hostileStates(Machine &m);
void decodeSweep(Machine &m);
void sound(Machine &m);
void storage(Machine &m);
} // namespace

void componentTests() {
    auto m = std::make_unique<Machine>();
    m->bios.resize(2 * MiB);
    m->ram.resize(2 * MiB);
    cpu(*m);
    lcd(*m);
    sound(*m);
    storage(*m);
    hostileStates(*m);
    decodeSweep(*m);
}

namespace {
void sound(Machine &m) {
    m.reset();
    auto out = [&](unsigned reg, Word value) { m.write(ioBase + reg, value); };
    m.write(ramBase, 0x2aaa2aaa);
    out(0x40ec, ramBase >> 16); // voice 5 high address
    out(0x412c, ramBase >> 16);
    out(0x4130, 4);
    out(0x4150, 0x4000);
    out(0x2070, 0x85);
    assert(m.read(ioBase + 0x2078) == 16);
    for (int x : {-2016, 2016, -2016, 2016}) assert(m.legacy() == x);
    assert(!m.read(ioBase + 0x2078));
    out(0x3004, ramBase + 32);
    out(0x300c, ramBase + 64);
    out(0x3000, 0x0101);
    out(0x3008, 0x0101);
    out(0x84, 0x300000);
    m.write(ramBase + 64, 0x80017fff);
    m.write(ramBase + 68, 0x00010000);
    m.write(ramBase + 32, ~0u);
    m.sample();
    assert(m.s.audio.output == 32767 && m.read(ioBase + 0x300c) == ramBase + 66);
    m.sample();
    assert(m.s.audio.output == -32767 && m.read(ramBase + 32) == 0);
    assert((m.s.flags & 0x300000) == 0x300000 && (m.s.cpu.pending & (1u << 19)));
    out(0x80, 0x300000);
    assert(!(m.s.cpu.pending & (1u << 19)));
    m.sample(); m.sample();
    assert(m.s.audio.output == 1 && m.read(ioBase + 0x300c) == ramBase + 64);
    // Generated coefficient, noise and pulse records in RAM. After 256
    // startup samples, the third active subframe begins at the DAC.
    for (unsigned mode = 0; mode < 3; ++mode) {
        for (bool pulses : {false, true}) {
            m.reset();
            const Word source = ramBase + 0x6000, table = ramBase + 0x900;
            m.write(table + 0x840, 16384, 2);
            m.write(table + 0xf00, 16384, 2);
            m.write(table + 0x780 + mode * 64, 8192, 2);
            m.write(source, mode, 2);
            m.write(source + 2, pulses ? 0x208 : 8, 2);
            m.write(source + 4, 0);
            m.write(source + 8, 0xfc0, 2);
            out(0x20e0, ramBase >> 15);
            out(0x40fc, source >> 16);
            out(0x4100, source & 65535);
            out(0x4158, 0x4000);
            out(0x2070, 0x87);
            assert(m.read(ioBase + 0x2078) == 64 && m.legacy() == 1024);
            for (unsigned j = 0; j < 320; ++j) assert(m.legacy() == 0);
            assert(!m.read(ioBase + 0x2078));
        }
    }
    std::puts("A-law, PCM rings, IRQ and six synthetic speech cases passed");
}

void storage(Machine &m) {
    m.id = {0x1234abcd, 0, 0, LeapsterModel::Cip3};
    m.flash = std::make_unique<NandStore>();
    m.reset();
    assert(m.openStorage(nullptr, "."));
    m.write(0x04000000, 0xabcdef12);
    m.write(ioBase + 0xb008, 3);
    m.write(ioBase + 0xb000, 0x100);
    m.run(m.s.cycles + 1);
    assert(!m.s.reset && m.s.boot == 3 && m.read(0x04000000) == 0xabcdef12);
    auto spi = [&](Byte value) {
        Byte received = 0;
        for (int bit = 7; bit >= 0; --bit) {
            Word pins = ((value >> bit) & 1) << 6;
            m.write(ioBase + 0x40, pins);
            received = Byte(received * 2 + ((m.read(ioBase + 0x4c) >> 18) & 1));
            m.write(ioBase + 0x40, pins | 2048);
        }
        return received;
    };
    auto release = [&]() { m.write(ioBase + 0x40, 16); };
    release();
    spi(0x9f);
    assert(spi(0) == 0x9d && spi(0) == 0x7c && spi(0) == 0x7f);
    release();
    for (bool enabled : {false, true}) {
        if (enabled) { spi(6); release(); }
        for (int v : {2, 0, 2, 255, 0x34, 0x12}) spi(v);
        release();
        for (int v : {3, 0, 2, 255}) spi(v);
        assert(spi(0) == (enabled ? 0x34 : 255));
        release();
    }
    assert(m.s.system[512] == 0x12);
    auto cmd = [&](Byte v) { m.write(0xe0000000, 0x1000000 | v); };
    auto address = [&](Byte v) { m.write(0xe0000000, 0x2000000 | v); };
    auto page = [&]() { address(0); address(8); address(0x1a); address(0xff); };
    cmd(0x90); address(0);
    for (int v : {0x20, 0xf1, 0, 0x1d}) assert(m.nandRead() == Word(v));
    cmd(0x80); page();
    m.write(0xe0000000, 0x5a);
    cmd(0x10); cmd(0x70);
    assert(m.nandRead() == 0xc0 && m.flash->count == 1 && m.flush());

    auto other = std::make_unique<Machine>();
    other->id = m.id;
    other->flash = std::make_unique<NandStore>();
    assert(other->openStorage(nullptr, ".") && other->s.system[512] == 0x12);
    assert(other->flash->count == 1 && other->flash->pages[0].data[2048] == 0x5a);
    cmd(0x00); page(); cmd(0x30);
    assert(m.read(0xe0000000) == 0x5a);
    cmd(0x60); address(0x1a); address(0xff); cmd(0xd0);
    assert(!m.flash->count);
    spi(6); release();
    for (int v : {0x20, 0, 2, 0}) spi(v);
    release();
    assert(m.s.system[512] == 255 && m.flush());
    // A different session changed the disk version. Preserve its newer data.
    other->systemDirty = true;
    assert(!other->flush());
    other->flash->count = 0;
    assert(other->openStorage(nullptr, ".") && other->s.system[512] == 255);
    // Deliberately damage only the disposable, newly generated test save.
    FILE *file = std::fopen(m.consolePath.c_str(), "ab");
    assert(file && std::fputc(1, file) == 1 && !std::fclose(file));
    assert(!other->openStorage(nullptr, "."));
    m.systemDirty = true;
    assert(!m.flush());
    std::puts("Serial NOR, NAND spare area, erase, storage reopen and stale writer passed");
}
} // namespace

namespace {
void hostileStates(Machine &m) {
    m.reset();
    constexpr size_t header = 9 * sizeof(Word);
    std::vector<Byte> original(m.stateSize()), candidate(m.stateSize());
    m.ram.back() = 0x53;
    m.save(original.data());
    assert(m.load(original.data()) && !m.load(nullptr));
    auto reject = [&](size_t offset, Word value) {
        candidate = original;
        std::memcpy(candidate.data() + header + offset, &value, sizeof(value));
        Word crc = Word(crc32(0, candidate.data() + header, candidate.size() - header));
        std::memcpy(candidate.data() + header - 4, &crc, sizeof(crc));
        assert(!m.load(candidate.data()));
        m.save(candidate.data());
        assert(candidate == original);
    };
    reject(offsetof(State, cpu) + offsetof(Cpu, delay), 3);
    reject(offsetof(State, adc) + offsetof(Adc, count), fifoSize + 1);
    reject(offsetof(State, audio) + offsetof(Audio, speech) + offsetof(Speech, mode), 3);
    reject(offsetof(State, spi) + offsetof(Spi, addr), 0x20000);
    reject(offsetof(State, pen), 0xa000);
    reject(sizeof(State) + m.ram.size(), pageLimit + 1);
    m.id.model = LeapsterModel::Connected;
    assert(!m.load(original.data()));
    m.id.model = LeapsterModel::Cip3;
    ++m.id.firmware;
    assert(!m.load(original.data()));
    --m.id.firmware;
    std::puts("Checksummed malformed states, wrong model and wrong firmware rejected atomically");
}

void decodeSweep(Machine &m) {
    // One instruction per first halfword, with deterministic follow-up
    // words. This checks bounds and progress, not instruction semantics.
    m.reset();
    Word seed = 0x31625237;
    auto next = [&]() { seed = 1664525 * seed + 1013904223; return seed; };
    unsigned stopped = 0;
    for (unsigned hi = 0; hi < 65536; ++hi) {
        Program p{m.bios};
        p.half(hi); p.half(next()); p.word(next());
        auto &c = m.s.cpu;
        c.pc = resetVector;
        c.delay = c.asleep = 0;
        for (auto &r : c.reg) r = next();
        c.status = next() & 0xf06;
        m.s.fault = LeapsterFault::None;
        auto retired = c.instructions;
        m.step();
        assert(!(c.pc & 1));
        if (m.s.fault != LeapsterFault::None) {
            assert(c.instructions == retired && c.pc == resetVector);
            ++stopped;
        } else assert(c.instructions == retired + 1);
    }
    assert(stopped && stopped < 65536);
    std::printf("65536 first halfwords exercised with %u stops\n", stopped);
}
} // namespace
