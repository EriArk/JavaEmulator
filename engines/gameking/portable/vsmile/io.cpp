// SPDX-License-Identifier: GPL-3.0-only
// Word bus, system timers and serial controller. See NOTICE.txt.
#include "spg.h"

namespace pocket::spg {
namespace {
uint16_t pins(const uint16_t *port, unsigned external) {
    const unsigned direction = port[2], driven = port[1] ^ ~port[3];
    return ((driven & direction) | (external & ~direction)) & ~port[4];
}

bool elapsed(uint32_t &remaining, unsigned cycles) {
    if (!remaining) return false;
    remaining = remaining > cycles ? remaining - cycles : 0;
    return !remaining;
}
} // namespace

uint16_t Machine::peek(unsigned addr) const {
    addr &= addressMask;
    const auto &m = s.m;
    if (addr >= 0x4000) {
        // With no cartridge all four windows see the system ROM. With a
        // cartridge CSB3 exposes it only in the four-window configurations.
        if (!cart.bytes || (addr >= 0x300000 && (m[0x3d23] & 0x80)))
            return firmware.word(addr & 0xfffff);
        const bool upper = (m[0x3d08] & ~m[0x3d0a] & 2) && !(pins(m + 0x3d06, 0) & 2);
        return cart.word(addr + (upper ? 0x400000 : 0));
    }
    switch (addr) {
    case 0x340f: return m[0x3400] & ~m[0x340b];
    case 0x3d01: return pins(m + addr, 0);
    case 0x3d06: return pins(m + addr, 0xc8);
    case 0x3d0b: return pins(m + addr, 0x703f | (s.pad.count ? 0 : 0x400));
    case 0x2838: case 0x3d1c: return line;
    case 0x3d2b: return 0; // NTSC
    case 0x3d2f: return s.cpu.r[sr] >> 10;
    default: return m[addr];
    }
}

uint16_t Machine::read(unsigned addr) {
    addr &= addressMask;
    const uint16_t value = peek(addr);
    if (addr == 0x3d36) s.m[0x3d31] &= ~0x80;
    if (addr == 0x3d2c || addr == 0x3d2d)
        s.m[addr] = ((value << 1) & 0x7fff) | (((value >> 14) ^ (value >> 13)) & 1);
    return value;
}

void Machine::transfer(bool sprite, uint16_t size) {
    // A transfer may cross its own registers. Latch the endpoints, suppress
    // recursive DMA starts and charge the CPU for every copied word.
    if (copying) return;
    copying = true;
    auto &m = s.m;
    unsigned source = sprite ? m[0x2870] : m[0x3e00] | ((m[0x3e01] & 63u) << 16);
    unsigned target = sprite ? m[0x2871] : m[0x3e03];
    const unsigned mask = sprite ? 1023 : 0x3fff;
    s.busy += 2u * size;
    for (unsigned i = 0; i < size; ++i) {
        write((sprite ? 0x2c00 : 0) + (target & mask), read(source++));
        ++target;
    }
    if (sprite) {
        m[0x2870] = uint16_t(source);
        m[0x2871] = target & mask;
        m[0x2863] |= m[0x2862] & 4;
    } else {
        m[0x3e00] = uint16_t(source);
        m[0x3e01] = (source >> 16) & 63;
        m[0x3e03] = target & mask;
    }
    copying = false;
}

void Machine::write(unsigned addr, uint16_t value) {
    addr &= addressMask;
    if (addr >= 0x4000) return;
    auto &m = s.m;
    if (addr < 0x2800 || (addr >= 0x2900 && addr < 0x3000)) {
        m[addr] = value;
        return;
    }
    if (addr >= 0x3000 && addr < 0x3100 && !(addr & 15)) s.voice[(addr >> 4) & 15].shift = 0;
    if (addr >= 0x3200 && addr < 0x3300 && (addr & 15) < 4) value &= 7;
    switch (addr) {
    case 0x2810: case 0x2816: case 0x2813: case 0x2819:
    case 0x2836: case 0x2837: value &= 0x1ff; break;
    case 0x2811: case 0x2817: case 0x2830: value &= 255; break;
    case 0x2812: case 0x2818: case 0x2814: case 0x2815: case 0x281a: case 0x281b:
    case 0x2870: case 0x3e03: value &= 0x3fff; break;
    case 0x282a: value &= 3; break;
    case 0x2842: case 0x3d14: case 0x3d18: value &= 1; break;
    case 0x2862: case 0x3d2e: value &= 7; break;
    case 0x2863: case 0x3403: case 0x3417: case 0x3d22: m[addr] &= ~value; return;
    case 0x2871: value &= 1023; break;
    case 0x2872: transfer(true, value); return;
    case 0x3400: enableVoices(value); return;
    case 0x3401: value &= 127; break;
    case 0x3404: s.beat = value &= 0xfff; break;
    case 0x3405: value = (value & 0xbfff) | (m[addr] & ~value & 0x4000); break;
    case 0x340b: {
        const uint16_t restart = m[addr] & value & m[0x3400];
        m[addr] &= ~value;
        m[0x3400] &= ~restart;
        enableVoices(m[0x3400] | restart);
        return;
    }
    case 0x340f: case 0x3412: case 0x3413: case 0x3d27: case 0x3d36: return;
    case 0x3d01: case 0x3d06: case 0x3d0b: m[addr + 1] = value; return;
    case 0x3d10: value &= 15; break;
    case 0x3d11: s.ticks = 0; return;
    case 0x3d12: case 0x3d16: s.preload[addr == 0x3d16] = value; break;
    case 0x3d15: case 0x3d19: m[0x3d22] &= ~(addr == 0x3d15 ? 0x800 : 0x400); return;
    case 0x3d23: value &= 0xffe; break;
    case 0x3d25:
        if (value & 0x2000) m[0x3d22] &= ~0x2000;
        if ((value & 0x1001) == 0x1001) {
            s.adcDelay = 16u << ((value >> 2) & 3);
            m[0x3d27] = 0;
        } else if (!(value & 1)) s.adcDelay = 0;
        value &= 0x77f;
        break;
    case 0x3d2c: case 0x3d2d: value &= 0x7fff; break;
    case 0x3d2f: s.cpu.r[sr] = (s.cpu.r[sr] & 1023) | ((value & 63) << 10); return;
    case 0x3d30:
        if (!(value & 0x80)) {
            s.pad.tx = 0;
            m[0x3d31] &= ~0x42;
        } else if (!(m[addr] & 0x80)) m[0x3d31] |= 2;
        if (!(value & 0x40)) {
            s.pad.rx = 0;
            m[0x3d31] &= ~0x81;
        }
        m[addr] = value & 255;
        uartIRQ();
        return;
    case 0x3d31: m[addr] &= ~(value & 3); uartIRQ(); return;
    case 0x3d33: case 0x3d34: value &= 255; break;
    case 0x3d35:
        if ((m[0x3d30] & 0x80) && !s.pad.tx) {
            s.pad.sending = uint8_t(value);
            s.pad.tx = serialCycles();
            m[0x3d31] = (m[0x3d31] & ~2) | 0x40;
            uartIRQ();
        }
        value &= 255;
        break;
    case 0x3e01: value &= 63; break;
    case 0x3e02: transfer(false, value); return;
    }
    m[addr] = value;
}

unsigned Machine::interrupts() const {
    const auto &m = s.m;
    const unsigned io = m[0x3d21] & m[0x3d22];
    unsigned irq = 0;
    if (m[0x2862] & m[0x2863] & 7) irq |= 1;
    if (m[0x3403]) irq |= 2;
    if (io & 0xc00) irq |= 4;
    if (io & 0x2100) irq |= 8;
    if ((m[0x3405] & 0xc000) == 0xc000 || m[0x3417]) irq |= 16;
    if (io & 0x1200) irq |= 32;
    if (io & 0x70) irq |= 64;
    if (io & 0x8b) irq |= 128;
    const unsigned fast[] = {irq & 1, irq & 2, io & 0x800, io & 0x400,
                             io & 0x100, io & 0x1200, io & 0x2000, 0};
    return irq | (fast[m[0x3d2e] & 7] ? 256 : 0);
}

void Machine::timer() {
    auto &m = s.m;
    const unsigned t = ++s.ticks;
    const unsigned tmb1 = 12 - (m[0x3d10] & 3);
    const unsigned tmb2 = 8 - ((m[0x3d10] >> 2) & 3);
    auto tickAt = [t](unsigned shift) { return !(t & ((1u << shift) - 1)); };
    if (tickAt(3)) m[0x3d22] |= 0x40;
    if (tickAt(4)) m[0x3d22] |= 0x20;
    if (tickAt(5)) m[0x3d22] |= 0x10;
    if (tickAt(13)) m[0x3d22] |= 8;
    if (tickAt(tmb1)) m[0x3d22] |= 1;
    if (tickAt(tmb2)) m[0x3d22] |= 2;
    for (unsigned i = 0; i < 2; ++i) {
        const unsigned base = 0x3d12 + i * 4;
        if (!(m[base + 2] & 1)) continue;
        const unsigned a = m[base + 1] & 7, b = (m[base + 1] >> 3) & 7;
        unsigned div;
        if (a >= 2 && a <= 4 && (i || b == 6)) div = a == 2 ? 0 : a - 1;
        else if (!i && a == 5 && b < 6) {
            const unsigned slow[] = {4, 5, 7, tmb1, 13, 14};
            div = slow[b];
        } else continue;
        if (tickAt(div) && ++m[base] == 0) {
            m[base] = s.preload[i];
            m[0x3d22] |= 0x800 >> i;
        }
    }
}

void Machine::tick(unsigned cycles) {
    s.timerPhase += cycles * 32768;
    if (s.timerPhase >= clockHz) {
        s.timerPhase -= clockHz;
        timer();
    }
    if (s.adcDelay) {
        if (s.adcDelay > cycles) s.adcDelay -= cycles;
        else {
            s.adcDelay = 0;
            auto &control = s.m[0x3d25];
            control |= 0x2000;
            s.m[0x3d27] = (control & 0x30) == 0x10 ? 0x83ff : 0x8000;
            if (control & 0x200) s.m[0x3d22] |= 0x2000;
        }
    }
    serial(cycles);
}

// GPIO C selects the first controller on bit 8. It pulls RTS low when a
// packet is waiting. The guest receives individual bytes through the UART.
void Machine::queue(uint8_t byte) {
    auto &p = s.pad;
    if (p.count >= fifoSize) return;
    if (!p.count) {
        s.m[0x3d22] |= 0x200;
        p.delay = p.rx ? 0 : 97200;
    }
    p.idle = 0;
    p.fifo[(p.head + p.count++) % fifoSize] = byte;
}

void Machine::controls() {
    auto &p = s.pad;
    if (!p.connected || p.count > fifoSize - 4) return;
    // Host bits 0..11 are Red, Yellow, Quit, ABC, Up, Down, Left,
    // Right, OK, Blue, Green, Help. Opposing directions cancel.
    const unsigned held = p.held;
    const unsigned changed = held ^ p.sent;
    if (changed & 0x90c) {
        const unsigned key = held & 0x100 ? 1 : held & 4 ? 2 : held & 0x800 ? 3 : held & 8 ? 4 : 0;
        queue(0xa0 | key);
    }
    if (changed & 0x603)
        queue(0x90 | ((held & 1) << 3) | ((held & 2) << 1) | ((held >> 8) & 2) | ((held >> 10) & 1));
    if (changed & 0xf0) {
        const unsigned x = held & 0xc0, y = held & 0x30;
        queue(x == 0x40 ? 0xcf : x == 0x80 ? 0xc7 : 0xc0);
        queue(y == 0x10 ? 0x87 : y == 0x20 ? 0x8f : 0x80);
    }
    p.sent = held;
}

unsigned Machine::serialCycles() const {
    const unsigned baud = ((s.m[0x3d34] & 255u) << 8) | (s.m[0x3d33] & 255);
    return (65536 - baud) * 16 * (s.m[0x3d30] & 32 ? 11 : 10);
}

void Machine::uartIRQ() {
    if (s.m[0x3d30] & s.m[0x3d31] & 3) s.m[0x3d22] |= 0x100;
    else s.m[0x3d22] &= ~0x100;
}

void Machine::serial(unsigned cycles) {
    auto &p = s.pad;
    auto &m = s.m;
    const bool selected = pins(m + 0x3d0b, 0) & 0x100;
    if (elapsed(p.tx, cycles)) {
        m[0x3d31] = (m[0x3d31] | 2) & ~0x40;
        uartIRQ();
        const unsigned type = p.sending >> 4;
        if (selected && (type == 7 || type == 11)) {
            const unsigned previous = type == 7 ? 0 : p.probe;
            p.probe = p.sending & 15;
            queue(0xb0 | (((0u - previous - p.probe) & 15) ^ 10));
        }
    }
    if (elapsed(p.rx, cycles)) {
        m[0x3d36] = p.receiving;
        m[0x3d31] |= 0x81;
        uartIRQ();
        p.connected = 1;
        controls();
    }
    if (p.rx) return;
    p.idle += cycles;
    if (!p.count && p.idle >= clockHz) queue(0x55);
    if (!p.count) return;
    if (!selected || !(m[0x3d30] & 0x40)) {
        if (p.idle >= clockHz / 2) {
            p.count = p.connected = p.probe = 0;
            p.sent = 0;
            queue(0x55);
        }
        return;
    }
    if (p.delay && !elapsed(p.delay, cycles)) return;
    p.receiving = p.fifo[p.head];
    p.head = (p.head + 1) % fifoSize;
    --p.count;
    p.rx = serialCycles();
}
} // namespace pocket::spg
