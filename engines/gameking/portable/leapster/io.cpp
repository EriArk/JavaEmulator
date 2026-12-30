// SPDX-License-Identifier: GPL-3.0-only
// Leapster memory map, LCD, ADC and timers. See NOTICE.txt for references.
#include "hardware.h"

namespace pocket::leap {
namespace {
constexpr unsigned vectors[]{25, 26, 30};
constexpr Word timerBase[]{0xd084, 0xd400, 0xd800};
constexpr uint64_t off = UINT64_MAX;
constexpr Word ramWindow = 64 * MiB;

Word ramOffset(const Machine &m, Word addr) { return (addr - ramBase) & (m.ram.size() - 1); }

uint64_t period(const Timer &t) { return t.limit ? t.limit : uint64_t(1) << 32; }
uint64_t ticks(const Timer &t, uint64_t cycles) { return cycles / 3 - t.since + t.value; }

bool enabled(const Adc &a) {
    for (Word value : a.channel) if (value & 0x8000) return true;
    return false;
}
void push(Adc &a, Word value) {
    if (a.count == fifoSize) return;
    a.fifo[(a.head + a.count++) % fifoSize] = value;
}
Word rgb332(Byte value) {
    auto expand = [](unsigned v) { return (v << 5) | (v << 2) | (v >> 1); };
    return 0xff000000u | (expand(value >> 5) << 16) | (expand((value >> 2) & 7) << 8) |
           ((value & 3) * 85u);
}
Word rgb444(unsigned r, unsigned g, unsigned b) {
    return 0xff000000u | (r * 0x110000) | (g * 0x1100) | (b * 17);
}
} // namespace

const Byte *Machine::memory(Word addr, unsigned bytes) const {
    Word offset = addr & ~resetVector;
    if (offset < bios.size() && bytes <= bios.size() - offset) return bios.data() + offset;
    offset = addr - cartBase;
    if (offset < cart.size() && bytes <= cart.size() - offset) return cart.data() + offset;
    if (addr - ramBase < ramWindow) {
        offset = ramOffset(*this, addr);
        if (bytes <= ram.size() - offset) return ram.data() + offset;
    }
    offset = addr - videoBase;
    if (offset < sizeof(s.vram) && bytes <= sizeof(s.vram) - offset) return s.vram + offset;
    offset = addr - 0x04000000;
    if (second() && offset < sizeof(s.sram) && bytes <= sizeof(s.sram) - offset) return s.sram + offset;
    return nullptr;
}

Byte *Machine::writable(Word addr) {
    if (addr - ramBase < ramWindow) return ram.data() + ramOffset(*this, addr);
    if (addr - videoBase < sizeof(s.vram)) return s.vram + (addr - videoBase);
    if (second() && addr - 0x04000000 < sizeof(s.sram)) return s.sram + (addr - 0x04000000);
    return nullptr;
}

Word Machine::peek(Word addr, unsigned bytes) const {
    const Byte *p = memory(addr & ~(bytes - 1), bytes);
    if (!p) return (addr & ~resetVector) < 8 * MiB ? 0 : ~0u;
    if (bytes == 1) return p[0];
    if (bytes == 2) return p[0] | Word(p[1]) << 8;
    return p[0] | Word(p[1]) << 8 | Word(p[2]) << 16 | Word(p[3]) << 24;
}

Word Machine::read(Word addr, unsigned bytes) {
    addr &= ~(bytes - 1);
    Word base = addr & ~3u;
    Word mask = ~0u >> (32 - 8 * bytes);
    if (base - ioBase < 65536) return (ioRead(base - ioBase) >> (8 * (addr & 3))) & mask;
    if (base == 0xe0000000 && flash) return nandRead() & mask;
    return peek(addr, bytes) & mask;
}

void Machine::write(Word addr, Word data, unsigned bytes) {
    addr &= ~(bytes - 1);
    if (Byte *p = writable(addr)) {
        for (unsigned i = 0; i < bytes; ++i) p[i] = Byte(data >> (8 * i));
        return;
    }
    Word base = addr & ~3u;
    unsigned shift = 8 * (addr & 3);
    Word mask = (~0u >> (32 - 8 * bytes)) << shift;
    if (base - ioBase < 65536) ioWrite(base - ioBase, (data << shift) & mask, mask);
    if (base == 0xe0000000 && flash) nandWrite((data << shift) & mask);
}

bool Machine::transfer(Word bytes) {
    if (bytes > 4 * MiB - transfers) {
        s.fault = LeapsterFault::Budget;
        return false;
    }
    transfers += bytes;
    return true;
}

void Machine::burst(Word command) {
    auto &c = s.cpu;
    unsigned bytes = (command & 0xffff) + 1;
    if (!transfer((bytes + 3) & ~3u)) return;
    auto &bank = c.bank[c.xy[24] & 1][(command >> 29) & 1];
    for (unsigned i = 0; i < bytes; i += 4) {
        Word &cell = bank[(c.xy[26] + i / 4) & 1023];
        Word addr = (c.xy[25] + i) & ~3u;
        if (command & (1u << 30)) cell = peek(addr, 4);
        else if (writable(addr)) write(addr, cell);
    }
}

void Machine::draw(Word *pixels) const {
    Word mode = s.format & 0x3fffffffu;
    unsigned bytes = mode == 3 ? panel : panel * 3 / 2;
    for (unsigned y = 0; y < panel; ++y) {
        uint64_t start = s.base + uint64_t(y) * s.stride;
        if (!(s.format & 0x80000000u) || (mode != 3 && mode != 4) || start + bytes > sizeof(s.vram)) {
            std::fill_n(pixels, panel, 0xff000000u);
            pixels += panel;
            continue;
        }
        const Byte *row = s.vram + start;
        if (mode == 3) {
            for (unsigned x = 0; x < panel; ++x) *pixels++ = rgb332(row[x]);
        } else {
            for (unsigned i = 0; i < bytes; i += 3) {
                unsigned a = row[i], b = row[i + 1], c = row[i + 2];
                *pixels++ = rgb444(b >> 4, a >> 4, a & 15);
                *pixels++ = rgb444(b & 15, c >> 4, c & 15);
            }
        }
    }
}

void Machine::pcmInterrupt() {
    if (s.flags & s.enable & 0x300000) irq(19);
    else s.cpu.pending &= ~(1u << 19);
}

void Machine::convert() {
    Adc &a = s.adc;
    bool down = s.pen >= 0;
    Word x = down ? (s.pen & 255) * 2032 / 159 : 991;
    Word y = down ? (s.pen >> 8) * 2032 / 159 : 991;
    if (second()) {
        a.next = s.cycles + 3 * (1 + ((a.config >> 8) & 4095));
        if (a.count) return;
        for (unsigned i = 0; i < 4; ++i) {
            a.slot = (a.slot + 1) & 3;
            if (!(a.channel[a.slot] & 0x8000)) continue;
            Word channel = a.channel[a.slot] & 7, drive = (s.gpio[2] >> 20) & 15;
            Word value = 0;
            if (channel == 6) value = 0x490;
            else if (channel == 1 && drive == 5) value = down ? x : 2047;
            else if (channel == 2 && drive == 10) value = down ? y : 0;
            else if (channel == 1 || channel == 3) value = down ? 768 : 2047;
            push(a, (a.slot << 16) | (value << 5));
            break;
        }
    } else {
        a.next = s.cycles + frameCycles;
        // Discard whole old pairs on overrun. Keep the six-sample groups aligned.
        if (a.count > fifoSize - 12) return;
        Word p = down ? 0 : 2047;
        for (unsigned i = 0; i < 2; ++i)
            for (Word v : {p, p, x, y, p, p}) push(a, v << 5);
    }
    s.flags |= 0x100;
    irq(16);
}

Word Machine::ioRead(Word reg) {
    auto &a = s.adc;
    if (reg >= 0x40 && reg <= 0x60) {
        if (reg == 0x4c)
            return second() ? combine(s.buttons, Word(s.spi.tx >> 7) << 18, 1u << 18) : s.buttons;
        return second() ? s.gpio[(reg - 0x40) / 4] : ~0u;
    }
    if (reg >= 0x90 && reg < 0xa0) return a.channel[(reg - 0x90) / 4];
    if (reg >= 0x2000 && reg < 0x5000) return soundRead(reg);
    for (unsigned i = 0; i < 3; ++i) {
        const Timer &t = s.timer[i];
        switch (reg - timerBase[i]) {
        case 0: return Word(ticks(t, s.cycles) % period(t));
        case 4: return t.control;
        case 8: return t.limit;
        }
    }
    switch (reg) {
    case 0x38:
        if ((s.eeprom & 0xff00) == 0x2600) return s.system[(s.eeprom >> 16) & 511];
        return cart.empty() ? 0 : s.cartSave[(s.eeprom >> 16) & 2047];
    case 0x80: return s.flags | 0x80;
    case 0x84: return s.enable;
    case 0xa0:
        if (!a.count) return 0;
        --a.count;
        a.head = (a.head + 1) % fifoSize;
        return a.fifo[(a.head + fifoSize - 1) % fifoSize];
    case 0xa4: return second() ? a.config : 0;
    case 0xa8: return a.count ? 0 : 256;
    case 0xec: return second() ? 0x42 : 0;
    case 0x100c: return flash ? 0x01000000 : 0;
    case 0x8088: return s.base;
    case 0x808c: return s.stride;
    case 0x8090: return s.format;
    case 0x9004: {
        bool calibrated = second() || std::any_of(s.system, s.system + 48, [](Byte v) { return v && v != 255; });
        return 0x63ffbfff | (cart.empty() ? 0x04000000 : 0) | (calibrated ? 0x4000 : 0);
    }
    case 0x9008: return s.clock;
    case 0xb004: return ~0u;
    case 0xb008: return s.boot;
    case 0xd514: return 0xa0;
    default: return 0;
    }
}

void Machine::ioWrite(Word reg, Word value, Word mask) {
    auto set = [&](Word &v) { v = combine(v, value, mask); };
    if (reg >= 0x40 && reg <= 0x60 && second()) {
        Word old = s.gpio[0];
        set(s.gpio[(reg - 0x40) / 4]);
        if (reg == 0x40) spiWrite(old, s.gpio[0]);
        return;
    }
    if (reg >= 0x2000 && reg < 0x5000) return soundWrite(reg, value, mask);
    if (reg >= 0x90 && reg <= 0x9c) {
        Adc &a = s.adc;
        set(a.channel[(reg - 0x90) / 4]);
        if (second()) {
            if (!enabled(a)) a.next = off;
            else if (a.next == off) a.next = s.cycles + 3 * (1 + ((a.config >> 8) & 4095));
        } else if (!(a.channel[0] & 0x8000)) a.next = off;
        else if (a.next == off) {
            if (!a.started) {
                for (int i = 0; i < 17; ++i) push(a, 0);
                a.started = 1;
                s.flags |= 256;
                irq(16);
            }
            a.next = s.cycles + frameCycles;
        }
        reschedule = true;
        return;
    }
    for (unsigned i = 0; i < 3; ++i) {
        Word d = reg - timerBase[i];
        if (d > 8) continue;
        Timer &t = s.timer[i];
        t.value = Word(ticks(t, s.cycles) % period(t));
        t.since = s.cycles / 3;
        if (d == 0) set(t.value);
        if (d == 4) set(t.control);
        if (d == 8) set(t.limit);
        reschedule = true;
        return;
    }
    switch (reg) {
    case 0x30: set(s.eeprom); break;
    case 0x34:
        if (value == 2) {
            bool system = (s.eeprom & 0xff00) == 0x2600;
            if (!system && cart.empty()) break;
            unsigned index = s.eeprom >> 16;
            Byte &v = system ? s.system[index & 511] : s.cartSave[index & 2047];
            if (v != Byte(s.eeprom)) {
                v = Byte(s.eeprom);
                (system ? systemDirty : cartDirty) = true;
            }
        }
        break;
    case 0x80:
        s.flags &= ~value;
        if (value & 256) s.cpu.pending &= ~(1u << 16);
        pcmInterrupt();
        break;
    case 0x84: set(s.enable); pcmInterrupt(); break;
    case 0xa4: if (second()) set(s.adc.config); break;
    case 0x8088: set(s.base); s.base &= 65535; break;
    case 0x808c: set(s.stride); break;
    case 0x8090: set(s.format); break;
    case 0x8804: case 0x8808: case 0x880c: case 0x8810: set(s.dma[(reg - 0x8804) / 4]); break;
    case 0x8800:
        if (value == 0x1b) {
            uint64_t dest = uint64_t(s.base) + s.dma[3];
            uint64_t words = uint64_t(s.dma[1]) * s.dma[2];
            Word source = s.dma[0] & ~3u;
            bool fromRam = source - ramBase < ramWindow;
            if (dest > sizeof(s.vram) || words > (sizeof(s.vram) - dest) / 4 ||
                (fromRam && words > (ramWindow - (source - ramBase)) / 4)) {
                s.fault = LeapsterFault::Transfer;
                break;
            }
            // A VRAM transfer is at most 64 KiB, so it can cross only one
            // mirror of the 2 or 16 MiB RAM. Charge both parts before copying.
            Word bytes = Word(words * 4);
            Word first = fromRam ? std::min(bytes, Word(ram.size()) - ramOffset(*this, source)) : bytes;
            const Byte *data = memory(source, first);
            if (bytes && !data) {
                s.fault = LeapsterFault::Transfer;
                break;
            }
            if (!transfer(bytes)) break;
            if (first) std::memmove(s.vram + dest, data, first);
            if (first < bytes) std::memcpy(s.vram + dest + first, ram.data(), bytes - first);
            irq(18);
        }
        break;
    case 0x9008: set(s.clock); break;
    case 0xb000:
        if (second() && (value & 256)) { s.reset = 1; reschedule = true; }
        break;
    case 0xb008: if (second()) set(s.boot); break;
    case 0xd514: if (value == 0x44) irq(27); break;
    }
}

void Machine::reset() {
    // A warm reset keeps memory, the selected boot mode and physical inputs.
    auto cycles = s.cycles, frames = s.frames, retired = s.cpu.instructions;
    Word boot = s.boot, buttons = s.buttons;
    int pen = s.pen;
    std::memset(&s, 0, offsetof(State, vram));
    s.cycles = cycles;
    s.frames = frames;
    s.cpu.instructions = retired;
    s.boot = boot;
    s.buttons = buttons;
    s.pen = pen;
    s.cpu.pc = s.cpu.vector = resetVector;
    s.cpu.levels = 0xc0;
    s.spi.tx = 255;
    s.adc.config = 0xffffff81;
    s.adc.next = off;
    s.audio.next = cycles;
    for (Timer &timer : s.timer) {
        timer.limit = UINT32_MAX;
        timer.since = cycles / 3;
    }
}

// One instruction per 48 MHz time slot. Peripherals run off absolute
// deadlines so sleep, checkpoint replay and fractional frames agree.
void Machine::run(uint64_t until) {
    while (s.cycles < until && s.fault == LeapsterFault::None) {
        if (s.reset) {
            if (!transfer(offsetof(State, vram))) break;
            reset();
        }
        if (s.audio.next <= s.cycles) {
            sample();
            s.audio.next = s.cycles + 1500;
        }
        if (s.adc.next <= s.cycles) convert();
        uint64_t edge = std::min({until, s.audio.next, s.adc.next});
        for (unsigned i = 0; i < 3; ++i) {
            Timer &t = s.timer[i];
            if (!(t.control & 1)) continue;
            if (ticks(t, s.cycles) >= period(t)) {
                t.value = 0;
                t.since = s.cycles / 3;
                irq(vectors[i]);
            }
            edge = std::min(edge, (t.since + period(t) - t.value) * 3);
        }
        reschedule = false;
        while (s.cycles < edge) {
            if (s.cpu.pending) interrupt();
            if (s.cpu.asleep) { s.cycles = edge; break; }
            step();
            ++s.cycles;
            if (reschedule || s.fault != LeapsterFault::None) break;
        }
    }
}
} // namespace pocket::leap
