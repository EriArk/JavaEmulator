// SPDX-License-Identifier: GPL-3.0-only
// TimeTop board for the standalone host. Adapted from gameking.cpp
// (Peter Trauner and AJR, GPL-2.0-or-later) and the BSD-3-Clause ST2204
// device by AJR. See NOTICE.txt. This file models the two LCD variants.
#include "early_state.h"
#include "core65.h"
#include <algorithm>

namespace {
constexpr unsigned program = 0x32, data = 0x34, sourceBank = 0x36;
constexpr unsigned request = 0x3c, enable = 0x3e;
constexpr unsigned dmaTrigger = 0x2c;
const uint8_t *bios, *cartridge;
bool color;
unsigned hz;
struct State {
    Cpu65 cpu;
    uint8_t io[128], ram[0x2800], expansion[32768];
    uint8_t keys, service, reload[2];
    unsigned frequency, prescaler, osc, lcd, audio, wake;
    unsigned base[5], oscillatorTimer;
} s;
static_assert(offsetof(Cpu65, dmaCycles) == 4 && offsetof(Cpu65, clocks) == 12);
static_assert(offsetof(Cpu65, dacOvershoot) == 15 && sizeof(Cpu65) == 16);
static_assert(offsetof(State, io) == 16 && sizeof(State) == 43204);

uint16_t word(unsigned reg) {
    return s.io[reg] | (s.io[reg+1] << 8);
}
void put(unsigned reg, unsigned value) {
    s.io[reg] = value;
    s.io[reg+1] = value >> 8;
}
uint8_t external(uint32_t address) {
    if (address < 0x80000) return bios[address];
    if (address >= 0x400000 && address < 0x500000) return cartridge[address - 0x400000];
    if (color && address >= 0x800000 && address < 0x808000) return s.expansion[address - 0x800000];
    return 0xff;
}
uint32_t codeAddress(uint16_t address) {
    unsigned bank = s.service && (s.io[0x30] & 2) ? s.io[0x31] : word(program);
    return ((bank ^ 1) << 14) | (address & 0x3fff);
}
uint32_t dataAddress(uint16_t address, bool dma = false) {
    return (uint32_t(word(dma ? sourceBank : data)) << 15) | (address & 0x7fff);
}

unsigned period() {
    unsigned mode = s.io[0x16], pitch = word(0x12) & 4095;
    unsigned clocks;
    if (mode & 1) clocks = (64 - (pitch >> 6)) * (64 - (pitch & 63)) * 64;
    else if ((mode & 13) == 4) clocks = 4096 - pitch;
    else {
        s.cpu.dacOvershoot = 0;
        return 0;
    }
    if ((mode & 0x70) == 0x40) return clocks;
    if ((mode & 0x70) == 0x70) {
        // A 32768 Hz tick is exactly 46875 or 62500 units of 1/256 CPU cycle.
        // Deliver on the first cycle at or after the deadline. Carry the
        // excess into the next reload so rounding cannot change the rate.
        const uint64_t due = uint64_t(clocks) * hz * 256 / 32768 - s.cpu.dacOvershoot;
        const unsigned cycles = (due + 255) / 256;
        s.cpu.dacOvershoot = uint8_t(uint64_t(cycles) * 256 - due);
        return cycles;
    }
    return clocks << (((mode >> 4) & 3) + 1);
}

void pixelClock() {
    const unsigned mode = s.io[0x48];
    const unsigned divider = (mode & 16) ? mode & 15 : (mode >> 2) & 3;
    const unsigned rows = s.io[0x44] ? s.io[0x44] : 256;
    s.lcd = ((s.io[0x43] + (s.io[0x49] & 63)) * 2 + 3) * 8 * rows * std::max(2 * divider, 1u);
}

// Match the legacy driver's approximate port C timer. Its second callback
// rearms the first after ten clocks, including when the port value is zero.
void armWake(uint8_t port) {
    s.wake = std::max(1u, 300u * port);
}

bool tclkRunning() {
    return (s.io[0x23] & 0x60) == 0x40;
}

void dmaTick() {
    // One read and one write per byte. The write-only trigger's unused
    // backing byte holds the value if a frame ends between the two clocks.
    uint16_t from = word(0x28);
    if (--s.cpu.dmaCycles & 1) {
        s.io[dmaTrigger] = from & 0x8000 ? external(dataAddress(from, true)) : st_read(from, false);
        return;
    }
    uint16_t to = word(0x2a);
    if (to != dmaTrigger) st_write(to, s.io[dmaTrigger]);
    s.io[dmaTrigger] = 0;
    if (++from == 0) {
        from = 0x8000;
        put(sourceBank, (word(sourceBank) + 1) & 0x7ff);
    }
    put(0x28, from);
    if (!(s.io[0x2d] & 16)) ++to;
    put(0x2a, to);
}

void tick() {
    static constexpr unsigned divisors[] = {65536, 32768, 8192, 2048, 256, 32, 8, 2};
    if (tclkRunning()) {
        ++s.prescaler;
        for (unsigned timer = 0; timer < 2; ++timer) {
            unsigned reg = 0x24 + 2 * timer;
            uint8_t mode = s.io[reg];
            if (timer == 0 ? !(mode & 32) : (mode & 8)) continue;
            if (!(s.prescaler & (divisors[mode & 7] - 1)) && ++s.io[reg+1] == 0) {
                s.io[request] |= 4u << timer;
                if (mode & 16) s.io[reg+1] = s.reload[timer];
            }
        }
    }
    // The independent 32.768 kHz oscillator clocks the low-power timers.
    s.osc += 32768;
    if (s.osc >= hz) {
        s.osc -= hz;
        static constexpr unsigned intervals[] = {16384,4096,512,128,16};
        for (unsigned i = 0; i < 5; ++i) {
            if ((s.io[0x20] & (1 << i)) && ++s.base[i] >= intervals[i]) {
                s.base[i] = 0;
                if (!s.io[0x21]) s.io[request] |= 0x20;
                s.io[0x21] |= 1 << i;
            }
        }
        unsigned mode = s.io[0x26] & 15;
        if (mode >= 8 && mode < 11 && ++s.oscillatorTimer >= (256u >> (mode - 8))) {
            s.oscillatorTimer = 0;
            s.io[request] |= 8;
            s.io[0x27] = (s.io[0x26] & 16) ? s.reload[1] : 0;
        }
    }
    if (s.lcd && !--s.lcd) {
        s.io[request] |= 0x40;
        pixelClock();
    }
    if (s.audio && !--s.audio) {
        s.io[request] |= 2;
        s.audio = period();
    }
    if (s.wake && !--s.wake) {
        s.io[request] |= s.io[enable] & 16;
        s.wake = 10 + 300u * s.io[2];
    }
    // The interpreter issues the store on the first instruction clock.
    // Finish that instruction, then hold the CPU while timers keep running.
    if (s.cpu.dmaCycles && core65_instruction_complete()) dmaTick();
    else core65_tick((word(request) & word(enable) & 0x0f7f) != 0);
}

void monochrome(uint32_t *pixels, uint16_t start) {
    static constexpr uint32_t pens[] = {0xffffff,0x7f7f7f,0x3f3f3f,0};
    for (unsigned y = 0; y < 32; ++y) {
        for (unsigned x = 0; x < 48; x += 4) {
            unsigned bits = st_read(start++, true);
            for (unsigned i = 0; i < 4; ++i)
                pixels[(31-y)*48 + x + i] = pens[(bits >> (6 - 2*i)) & 3];
        }
    }
}

void filter(uint32_t *pixels, uint16_t start) {
    // Every two rows share one line of 2-bit samples. Populate the physical
    // subpixels first, then interpolate the remaining checkerboard positions.
    static constexpr unsigned shift[] = {16, 8, 0};
    static constexpr unsigned intensity[] = {0,127,191,255};
    for (unsigned row = 0; row < 80; ++row) {
        for (unsigned x = 0; x < 160; x += 4) {
            unsigned bits = st_read(start++, true);
            for (unsigned i = 0; i < 4; ++i) {
                auto index = (bits >> (6 - 2*i)) & 3;
                pixels[(row*2 + 1 - (i&1))*160 + x+i] = intensity[index] << shift[(row + (i&1)) % 3];
            }
        }
    }
    for (unsigned y = 0; y < 160; ++y) {
        for (unsigned x = y & 1; x < 160; x += 2) {
            auto p = pixels + y*160+x;
            *p = 0;
            for (unsigned channel : shift) {
                unsigned hor = ((x ? p[-1] : 0) >> channel & 255) + ((x < 159 ? p[1] : 0) >> channel & 255);
                unsigned ver = ((y ? p[-160] : 0) >> channel & 255) + ((y < 159 ? p[160] : 0) >> channel & 255);
                *p |= std::min((hor + 2*ver)/3, 255u) << channel;
            }
        }
    }
}

void run(unsigned buttons, uint32_t *pixels, int16_t *audio) {
    static constexpr uint8_t monoKeys[] = {2,3,8,0,4,5,6,7};
    static constexpr uint8_t colorKeys[] = {3,2,8,0,4,5,6,7};
    uint8_t keys = pocket::activeLow(buttons, color ? colorKeys : monoKeys, 8);
    if ((keys ^ s.keys) & 3) s.io[request] |= 0x10;
    s.keys = keys;
    core65_load(&s.cpu);
    for (unsigned i = 0; i < pocket::samples; ++i) {
        s.frequency += hz;
        unsigned count = s.frequency / 48000;
        s.frequency %= 48000;
        while (count--) tick();
        audio[2*i] = audio[2*i+1] = int8_t(s.io[0x14]) * 128;
    }
    core65_save(&s.cpu);
    uint16_t start = word(0x40);
    if (start < 128) std::fill_n(pixels, color ? 160*160 : 48*32, color ? 0u : 0xffffffu);
    else if (color) filter(pixels, start);
    else monochrome(pixels, start);
}

bool valid(const State &state) {
    const auto &cpu = state.cpu;
    const unsigned clocks = cpu.clocks & ~CPU65_DMA_ACTIVE;
    if (bool(cpu.clocks & CPU65_DMA_ACTIVE) != bool(cpu.dmaCycles)) return false;
    if (cpu.dmaCycles > 8192 || (cpu.dmaCycles && (cpu.waiting || cpu.stopped))) return false;
    // A latched byte implies the triggering instruction has already finished.
    if ((cpu.dmaCycles & 1) ? clocks != 0 : state.io[dmaTrigger] != 0) return false;
    return state.frequency < 48000 && state.osc < hz && clocks <= 12 &&
           cpu.waiting <= 1 && cpu.stopped <= 1 && state.service <= 1;
}
}

uint16_t st_vector(uint16_t address, bool irq) {
    if (address == 0xfffe) {
        s.service = 1;
        if (irq) {
            unsigned pending = word(request) & word(enable) & 0x0f7f;
            // ST2204 prioritises the upper interrupt register, low bit first.
            unsigned line = (pending >> 8) ? 8 : 0;
            while (line < 16 && !(pending & (1u << line))) ++line;
            if (line < 16) {
                address -= 6 + line * 2;
                put(request, word(request) & ~(1u << line));
            }
        }
    }
    return external(codeAddress(address)) | (external(codeAddress(address + 1)) << 8);
}

void st_return() { s.service = 0; }

uint8_t st_read(uint16_t address, bool) {
    if (address >= 0x8000) return external(dataAddress(address));
    if (address >= 0x4000) return external(codeAddress(address));
    if (address >= 0x2880) return 0xff;
    if (address >= 0x80) return s.ram[address - 128];
    if (address < 5 || address == 0x4c) {
        uint8_t pins = address == 0 ? s.keys | 0xfc : address == 1 ? s.keys | 3 : address == 0x4c ? 6 : 255;
        uint8_t dir = s.io[address < 5 ? address + 8 : 0x4e];
        return (dir & s.io[address]) | (~dir & pins);
    }
    if (address == 0x23) return s.prescaler;
    if (address == dmaTrigger) return 0;
    if (address == 0x11 || address == 0x13) return s.io[address] | 0xf0;
    if (address == 0x16) return s.io[address] | 128;
    if (address == 0x30) return s.io[address] | 1;
    if (address == 0x4a) return s.io[address] | 0xe0;
    return s.io[address];
}

void st_write(uint16_t address, uint8_t value) {
    if (address >= 0x4000) {
        uint32_t dest = address < 0x8000 ? codeAddress(address) : dataAddress(address);
        if (color && dest >= 0x800000 && dest < 0x808000) s.expansion[dest - 0x800000] = value;
        return;
    }
    if (address >= 0x2880) return;
    if (address >= 128) {
        s.ram[address - 128] = value;
        return;
    }
    switch (address) {
        case 2: if (value != s.io[address]) armWake(value); break;
        case 0x0a: if (value != s.io[address]) armWake(s.io[2]); break;
        case 0x11: case 0x13: case 0x33: case 0x3f: value &= 15; break;
        case 0x35: case 0x37: value &= 7; break;
        case 0x16:
            s.io[address] = value & 127;
            if (!s.audio) s.audio = period();
            return;
        case 0x20:
            for (unsigned i = 0; i < 5; ++i)
                if ((value ^ s.io[address]) & (1u << i)) s.base[i] = 0;
            value &= 31;
            break;
        case 0x21: if (value & 128) s.io[address] = 0; return;
        case 0x23: if (value & 128) s.prescaler = 0; value &= 0x60; break;
        case 0x25: s.reload[0] = value; break;
        case 0x26:
            // Only a change of clock source or divider restarts timer 1.
            // Rewriting the mode or toggling auto-reload keeps its phase.
            value &= 0x1f;
            if ((s.io[address] ^ value) & 0x0f) s.oscillatorTimer = 0;
            break;
        case 0x27:
            // Unlike T0C, a T1C write leaves the current TCLK deadline
            // intact. The next auto-reload takes the new value.
            s.reload[1] = value;
            if (tclkRunning() && !(s.io[0x26] & 8)) return;
            break;
        case dmaTrigger:
            // Inclusive 12-bit count, two ST2204 clocks per byte.
            s.cpu.dmaCycles = 2 * (1 + ((s.io[0x2d] & 15) << 8) + value);
            return;
        case 0x2d: value &= 31; break;
        case 0x3c: case 0x3d: value &= s.io[address]; break;
        case 0x3e: value &= 127; break;
        case 0x47:
            // An unchanged control value (or just bit 6) keeps the current phase.
            if (!((value ^ s.io[address]) & 0xbf)) break;
            [[fallthrough]];
        case 0x43: case 0x44: case 0x48: case 0x49:
            s.io[address] = value;
            if (s.io[0x47] & 128) s.lcd = 0;
            else pixelClock();
            return;
    }
    s.io[address] = value;
}

bool pocket::validGameKingState(const uint8_t *data) {
    return validCopy(data, valid);
}

pocket::Board pocket::gameking(const uint8_t *boot, const uint8_t *cart, bool rgb) {
    bios = boot;
    cartridge = cart;
    color = rgb;
    hz = color ? 8000000 : 6000000;
    std::memset(&s, 0, sizeof(s));
    std::fill_n(s.io, 6, 255);
    armWake(s.io[2]);
    s.io[0x0f] = s.io[0x47] = 128;
    s.keys = 255;
    if (!core65_reset(&s.cpu)) return {};
    return snapshot<s, valid>(color ? 160 : 48, color ? 160 : 32, run);
}
