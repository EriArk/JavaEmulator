// SPDX-License-Identifier: GPL-3.0-only
// Standalone Tiger LCD and R-Zone. See SHARP.txt for BSD-3-Clause sources,
// hardware descriptions and the melody divider table.
#include "board.h"
#include <algorithm>
#include <utility>

namespace pocket {
namespace {
const uint8_t *program, *tunes;
Sharp model;
bool handheld() { return model == Sharp::Tiger; }
bool sm510() { return model == Sharp::Toshinden || model == Sharp::Indy; }

constexpr unsigned hz = 32768, sampleRate = 48000;
constexpr unsigned persistence = 25, threshold = 8, backlightHold = (hz * 30 + 999) / 1000;

// All shift registers, including the serial controller and the partially
// played melody, belong to the saved machine. ROM and artwork live outside it.
struct Machine {
    uint16_t pc, stack[2], divider, fraction, switches, light;
    int32_t dc;
    uint8_t ram[128], age[4][64];
    uint8_t acc, bank, index, carry, prefix, skip, previous, sleep;
    uint8_t latch, port, buzzer, blank, bp, l, x, blink;
    uint8_t period, ticks, scan;
    uint8_t enabled, stop, note, beat, phase, duration, second;
} chip;

bool valid(const Machine &s) {
    if (s.pc >= 4096 || s.stack[0] >= 4096 || s.stack[1] >= 4096 ||
        s.divider >= 32768 || s.fraction >= sampleRate || s.switches >= 16384 ||
        s.light > backlightHold || s.dc < 0 || s.dc > (3 * 4096 << 8) ||
        s.acc > 15 || s.bank > 7 || s.index > 15 || s.carry > 1 || s.prefix > 1 ||
        s.skip > 1 || s.sleep > 1 || s.buzzer > 3 || s.blank > 1 || s.bp > 1 ||
        s.l > 15 || s.x > 15 || s.blink > 15 || (s.period != 2 && s.period != 4) ||
        s.ticks > 7 || s.scan > 31 || s.enabled > 1 || s.stop > 1 || s.beat > 31 ||
        s.phase > 3 || s.duration >= 30 || s.second > 1) return false;
    for (auto nibble : s.ram) if (nibble > 15) return false;
    for (const auto &group : s.age)
        for (auto age : group) if (age > persistence) return false;
    return true;
}

void reset() {
    chip.pc = 0xdc0;
    chip.period = sm510() ? 2 : 4;
    chip.bp = 1;
    chip.skip = chip.sleep = chip.prefix = chip.previous = chip.ticks = 0;
    chip.blank = chip.blink = chip.buzzer = chip.enabled = 0;
}

uint16_t controller(unsigned keys) {
    // 74HC165 serial order, starting with On. The host uses LibretroKeys IDs.
    static constexpr uint8_t pins[] = {12,4,7,6,5,8,0,9,1,10,2,13,11,3};
    uint16_t word = 0;
    for (unsigned i = 0; i < 14; ++i) word |= ((keys >> pins[i]) & 1) << i;
    return word;
}

bool shifting() { return sm510() ? (chip.buzzer & 2) : (chip.port & 1); }

uint8_t input(unsigned keys) {
    if (!handheld()) {
        if (!shifting()) chip.switches = controller(keys);
        return chip.switches & 1;
    }
    // K4 is always connected to Start. S1 drives the second sound line.
    uint8_t result = keys & (1 << 3) ? 8 : 0;
    if ((chip.port & 2) && (keys & (1 << 4))) result |= 4;  // Jump
    if ((chip.port & 8) && (keys & (1 << 5))) result |= 2;  // Fast
    if ((chip.port & 16) && (keys & (1 << 8))) result |= 2; // Attack
    if ((chip.port & 64) && (keys & (1 << 2))) result |= 1; // Max Score
    return result;
}

void output(unsigned keys) {
    auto &s = chip;
    if (!handheld()) {
        if (!sm510() && (!(s.port & 1) || !(s.latch & 1))) s.switches = controller(keys);
        if ((sm510() ? shifting() : (s.latch & 1)) && (s.latch & 2) && !(s.port & 2))
            s.switches >>= 1;
    }
    s.port = s.latch;
}

uint8_t fetch() {
    // Within a 64-byte page the sequencer shifts right and feeds XNOR
    // of the low two bits into bit 5. This applies to operands too.
    unsigned pc = chip.pc;
    unsigned next = ((pc ^ (pc >> 1)) & 1) ? 0 : 32;
    chip.pc = (pc & 0xfc0) | next | ((pc >> 1) & 31);
    if (sm510() && (pc & 1023) >= 0x2c0) return 0;
    return program[pc];
}

void call() {
    chip.stack[1] = chip.stack[0];
    chip.stack[0] = chip.pc;
}

void extended(uint8_t arg) {
    auto &s = chip;
    switch (arg) {
        case 0x30: s.enabled = 0; break;
        case 0x31: s.enabled = 1; break;
        case 0x32: s.skip = s.stop; s.stop = 0; break;
        case 0x33: s.blink = s.acc; break;
        case 0x34: s.blank = s.carry; break;
        case 0x35: s.bp = s.acc & 1; break;
        case 0x36: s.period = 2; break;
        case 0x37: s.period = 4; break;
    }
}

// Execute one instruction, returning the number of machine cycles it occupies.
unsigned instruction(unsigned keys) {
    auto &s = chip;
    const unsigned pc = s.pc;
    const uint8_t op = fetch();
    bool longCall = (op & 0xfc) == (sm510() ? 0x7c : 0x68);
    bool pair = op == 0x5f || (op >> 4) == 7 || longCall ||
                (!sm510() && (op == 0x60 || op == 0x61));
    uint8_t arg = pair ? fetch() : 0;
    if (s.skip) {
        s.previous = s.skip = s.prefix = 0;
        return 1 + pair;
    }
    auto &mem = s.ram[(s.prefix << 6) | (s.bank << 4) | s.index];
    s.prefix = op == 2;
    auto previous = std::exchange(s.previous, op);
    auto &a = s.acc;
    const unsigned n = op & 15;
    const unsigned bit = 1u << (op & 3);
    auto advance = [&](int step) {
        s.index = (s.index + step + 16) & 15;
        s.skip = s.index == (step > 0 ? 0 : 15);
    };
    if (op >= 0xc0) {
        call();
        unsigned addr = program[op & 63];
        s.pc = ((addr & 0xc0) << 4) | 0x100 | (addr & 63);
        return 2;
    }
    if (op >= 0x80) s.pc = (s.pc & 0xfc0) | (op & 63);
    else if (longCall || op >= 0x70) {
        if (longCall) call();
        unsigned page = longCall ? (op & 3) : n;
        s.pc = ((arg & 0xc0) << 4) | (page << 6) | (arg & 63);
    } else if ((op >> 4) == 4) {
        s.bank = (s.bank & 4) | (n & 3);
        s.index = n < 4 ? 0 : 12 + (n >> 2);
    } else if ((op >> 4) == 3) {
        s.skip = n != 10 && a + n >= 16;
        a = (a + n) & 15;
    } else if ((op >> 4) == 2) {
        if ((previous >> 4) != 2) a = n;
    } else if ((op >> 4) == 1) {
        if ((op & 12) == 8) a = mem;
        else std::swap(a, mem);
        s.bank ^= op & 3;
        if ((op & 12) == 4) advance(1);
        if ((op & 12) == 12) advance(-1);
    } else if ((op & 0xfc) == 4) mem &= ~bit;
    else if ((op & 0xfc) == 12) mem |= bit;
    else if ((op & 0xfc) == 0x54) s.skip = !!(mem & bit);
    else switch (op) {
        case 0: case 0x6b:
            if (op || !sm510()) {
                unsigned low = a & 1;
                a = (a >> 1) | (s.carry << 3);
                s.carry = low;
            }
            break;
        case 1:
            if (sm510()) s.bp = a & 1;
            else a = s.divider >> 11;
            break;
        case 3: s.pc = (pc & 0xff0) | a; break;
        case 8: a = (a + mem) & 15; break;
        case 9:
            a += mem + s.carry;
            s.carry = s.skip = a >> 4;
            a &= 15;
            break;
        case 0x0a: a ^= 15; break;
        case 0x0b: std::swap(a, s.index); break;
        case 0x50: if (!sm510()) a = input(keys); break;
        case 0x51: s.skip = !handheld() || !(keys & (1 << 9)); break;
        case 0x52: s.skip = !s.carry; break;
        case 0x53: s.skip = a == mem; break;
        case 0x58: s.skip = !s.second; s.second = 0; break;
        case 0x59: s.l = a; break;
        case 0x5a: s.skip = a == 0; break;
        case 0x5b: s.skip = a == s.index; break;
        case 0x5c: if (!sm510()) s.x = a; break;
        case 0x5d: s.sleep = 1; break;
        case 0x5e: s.skip = !handheld() || !(keys & 1); break;
        case 0x5f: s.bank = (arg >> 4) & 7; s.index = arg & 15; break;
        case 0x60:
            if (sm510()) s.blink = a;
            else extended(arg);
            break;
        case 0x61:
            if (sm510()) {
                if (!shifting() || !(a & 2)) s.switches = controller(keys);
                s.buzzer = a & 3;
            } else {
                s.note = arg;
                s.beat = 0;
            }
            break;
        case 0x62: case 0x63:
            s.latch = (s.latch << 1) | (op & 1);
            if (sm510()) output(keys);
            break;
        case 0x64: advance(1); break;
        case 0x65: s.divider = 0; break;
        case 0x66: case 0x67: s.carry = op & 1; break;
        case 0x68: s.skip = !!(s.divider & 0x4000); break;
        case 0x69: s.skip = !!(s.divider & 0x800); break;
        case 0x6a: a = input(keys); break;
        case 0x6c: advance(-1); break;
        case 0x6d:
            if (sm510()) s.blank = s.carry;
            else output(keys);
            break;
        case 0x6e: case 0x6f:
            s.pc = s.stack[0];
            s.stack[0] = s.stack[1];
            s.skip = op & 1;
            break;
    }
    return 1 + pair;
}

void melody() {
    // SM511/512, four successive half-wave lengths for each note (2..13).
    static constexpr uint8_t lengths[12][4] = {
        {7,8,8,8}, {8,8,8,9}, {8,9,9,9}, {9,9,9,10},
        {9,10,10,10}, {10,11,10,11}, {11,11,11,11}, {11,12,12,12},
        {12,13,12,13}, {13,13,13,14}, {14,14,14,14}, {14,15,15,15}
    };
    auto &s = chip;
    uint8_t cmd = tunes[s.note];
    unsigned pitch = cmd & 15;
    s.buzzer = 0;
    if (pitch == 1) s.stop = 1;
    if (pitch >= 2 && pitch <= 13) {
        s.buzzer = s.phase & s.enabled;
        auto length = lengths[pitch - 2][s.phase] * (cmd & 16 ? 1 : 2);
        if (++s.duration >= length) {
            s.duration = 0;
            s.phase = (s.phase + 1) & 3;
        }
    }
    if (!(s.divider & 127)) {
        s.beat = (s.beat + 1) & (cmd & 32 ? 31 : 15);
        if (!s.beat) ++s.note;
    }
}

void scanGlass() {
    auto &s = chip;
    for (unsigned group = 0; group < 4; ++group) {
        for (unsigned y = 0; y < 16; ++y) {
            unsigned data = 0;
            if (s.bp && !s.blank) {
                if (group == 0) data = s.ram[0x60 + y];
                if (group == 1) data = s.ram[0x70 + y];
                if (group == 2 && y == 0) data = s.l & ~(s.divider & 0x4000 ? s.blink : 0);
                if (group == 2 && y == 1) data = s.x;
                if (group == 3 && model == Sharp::Forever) data = s.ram[0x50 + y];
            }
            for (unsigned h = 0; h < 4; ++h) {
                auto &age = s.age[group][y * 4 + h];
                if ((data >> h) & 1) age += age < persistence;
                else if (age) --age;
            }
        }
    }
}

void tick(unsigned keys) {
    auto &s = chip;
    s.divider = (s.divider + 1) & 32767;
    if (!s.divider) s.second = 1;
    if (!sm510()) melody();
    if (s.ticks) --s.ticks;
    else if (!s.sleep) {
        unsigned clocks = s.period;
        s.ticks = instruction(keys) * clocks - 1;
    } else if (s.second || input(keys)) {
        s.sleep = 0;
        s.pc = 0x400;
        s.ticks = s.period - 1;
    }
    if (!handheld()) {
        if (s.port & (sm510() ? 1 : 8)) s.light = backlightHold;
        else if (s.light) --s.light;
    }
    s.scan = (s.scan + 1) & 31;
    if (!s.scan) scanGlass();
}

void frame(unsigned keys, uint32_t *pixels, int16_t *stereo) {
    auto &s = chip;
    // ACL is a reset input, separate from the keyboard matrix.
    bool acl = handheld() && (keys & 2);
    if (acl) reset();
    for (unsigned i = 0; i < samples; ++i) {
        unsigned phase = s.fraction + hz;
        s.fraction = phase % sampleRate;
        if (phase >= sampleRate) {
            if (!acl) tick(keys);
        }
        unsigned level = s.buzzer & 1;
        if (handheld()) level += 2 * (s.port & 1);
        else level = (level || (!sm510() && (s.port & 4))) ? 3 : 0;
        int value = int(level) * 4096;
        s.dc += ((value << 8) - s.dc) / 256;
        if (stereo) stereo[i * 2] = stereo[i * 2 + 1] = int16_t(value - (s.dc >> 8));
    }
    uint64_t groups[4]{};
    for (unsigned g = 0; g < 4; ++g)
        for (unsigned pin = 0; pin < 64; ++pin)
            if (s.age[g][pin] >= threshold) groups[g] |= uint64_t(1) << pin;
    sharp_pixels(groups, s.light != 0, pixels);
}
} // namespace

Board sharp(Sharp type, const uint8_t *rom, const uint8_t *melodyRom) {
    model = type;
    program = rom;
    tunes = melodyRom;
    if (!program || (!sm510() && !tunes)) return {};
    chip = {};
    reset();
    return snapshot<chip, valid>(sharp_width(type), 360, frame);
}
} // namespace pocket
