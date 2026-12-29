// SPDX-License-Identifier: GPL-3.0-only
// Holtek HT1190, E-23 Plus Mark II. Hardware references and terms in BRICK.txt.
#include "board.h"
#include <array>

namespace {
constexpr unsigned ticks = 1000000 / 8; // E-23 clock convention in brick-ht1190.patch
const uint8_t *program, *notes;

// Both pitch and tempo encode the state reached by a seven-bit divider.
constexpr auto divisors() {
    std::array<uint8_t, 128> result{};
    unsigned state = 64;
    for (unsigned i = 1; i <= 127; ++i) {
        result[state] = i;
        state = ((state << 1) & 127) | ((state ^ (state >> 6)) & 1);
    }
    return result;
}
constexpr auto divider = divisors();
constexpr uint8_t speed[] = {7, 41, 103, 31, 63, 63, 109, 31, 123, 119, 1, 37, 17, 114, 11, 11};

struct Sound {
    uint16_t elapsed, noise;
    uint8_t channel, index, phase, level, loop, on;

    unsigned length() const { return channel < 12 ? 32 : 64; }
    unsigned duration() const { return 128 * divider[speed[channel]]; }

    void start(uint8_t number) {
        channel = number;
        elapsed = index = phase = 0;
        on = 1;
    }

    int16_t tick() {
        if (!on) return 0;
        unsigned base = channel < 12 ? channel * 32 : 384 + (channel - 12) * 64;
        unsigned half = 2 * divider[notes[base + index] & 127];
        int16_t sample = 0;
        if (half) {
            bool effect = channel == 3 || channel == 4 || channel == 5 || channel == 11;
            if (phase >= half) {
                phase -= half;
                level ^= 1;
                if (effect) {
                    unsigned feedback = ((noise >> 14) ^ (noise >> 13)) & 1;
                    noise = ((noise << 1) & 0x7fff) | feedback;
                }
            }
            sample = (effect ? noise & 1 : level) ? 6553 : -6553;
            ++phase;
        }
        if (++elapsed == duration()) {
            elapsed = 0;
            if (++index == length()) {
                index = 0;
                on = loop;
            }
        }
        return sample;
    }
};

bool twoCycles(uint8_t op) {
    return op == 0x37 || (op >= 0x40 && op <= 0x47) ||
           (op >= 0x4c && op < 0x70) || op >= 0x80;
}

struct Chip {
    uint64_t segments[8];
    uint32_t scan;
    uint16_t samples, pc, link;
    Sound sound;
    uint8_t ram[256], r[5], a, carry, pending;
    uint8_t timer, prescale, counting, overflow;
    uint8_t enabled, busy, savedCarry, external, halted;
    uint8_t com, ps, pp;

    uint8_t fetch() {
        uint8_t byte = program[pc];
        pc = (pc + 1) & 0xfff;
        return byte;
    }

    unsigned address(unsigned pair) const { return r[pair] | (r[pair + 1] << 4); }

    void write(unsigned pair, unsigned value) {
        unsigned pos = address(pair);
        // Unmapped gap between the 160 scratch and 80 display nibbles.
        if ((pos >> 4) != 10) ram[pos] = value & 15;
    }

    void add(unsigned value) {
        unsigned sum = a + value;
        carry = sum >> 4;
        a = sum & 15;
    }

    bool condition(unsigned code) {
        switch (code) {
        case 0: case 1: case 2: case 3: return a & (1 << code);
        case 4: return r[0];
        case 5: return r[1];
        case 6: return !a;
        case 7: return a;
        case 8: return carry;
        case 9: return !carry;
        case 10:
            if (!overflow) return false;
            overflow = 0;
            return true;
        default: return r[4];
        }
    }

    void execute(uint8_t op) {
        if (op >= 0x80) {
            unsigned low = fetch();
            if (op >= 0xe0) {
                if (op >= 0xf0) {
                    link = pc;
                    busy = 1;
                }
                pc = ((op & 15) << 8) | low;
            } else if (condition((op - 0x80) >> 3)) {
                // Short jumps inherit bit 11 after fetching the operand.
                pc = (pc & 0x800) | ((op & 7) << 8) | low;
            }
            return;
        }
        if (op >= 0x70) {
            a = op & 15;
            return;
        }
        if (op >= 0x50) {
            unsigned pair = op >= 0x60 ? 2 : 0;
            r[pair] = op & 15;
            r[pair + 1] = fetch() & 15;
            return;
        }

        uint8_t m = ram[address(0)];
        if (op >= 0x4c) {
            // READ and READF exchange the offset and high result between R4 and RAM.
            unsigned page = (op & 1) ? 0xf00 : pc & 0xf00;
            uint8_t data = program[page | (a << 4) | ((op & 2) ? r[4] : m)];
            if (op & 2) write(0, data >> 4);
            else r[4] = data >> 4;
            a = data & 15;
            return;
        }
        unsigned reg = (op & 15) >> 1;
        if (op >= 0x20 && op <= 0x29) {
            if (op & 1) a = r[reg];
            else r[reg] = a;
            return;
        }
        if (op >= 0x10 && op <= 0x19) {
            r[reg] = (r[reg] + ((op & 1) ? 15 : 1)) & 15;
            return;
        }

        unsigned pair = op & 2;
        switch (op) {
        case 0x00: case 0x01: case 0x02: case 0x03: {
            unsigned out = (op & 1) ? a >> 3 : a & 1;
            unsigned in = (op & 2) ? carry : out;
            a = (op & 1) ? ((a << 1) & 15) | in : (a >> 1) | (in << 3);
            carry = out;
            break;
        }
        case 0x04: case 0x06: a = ram[address(pair)]; break;
        case 0x05: case 0x07: write(pair, a); break;
        case 0x08: add(m + carry); break;
        case 0x09: add(m); break;
        case 0x0a: add(15 - m + carry); break;
        case 0x0b: add(16 - m); break;
        case 0x0c: case 0x0d: case 0x0e: case 0x0f:
            write(pair, ram[address(pair)] + ((op & 1) ? 15 : 1));
            break;
        case 0x1a: a &= m; break;
        case 0x1b: a ^= m; break;
        case 0x1c: a |= m; break;
        case 0x1d: write(0, m & a); break;
        case 0x1e: write(0, m ^ a); break;
        case 0x1f: write(0, m | a); break;
        case 0x2a: case 0x2b: carry = op & 1; break;
        case 0x2c: case 0x2d: enabled = !(op & 1); break;
        case 0x2e: case 0x2f:
            pc = link;
            if (op & 1) carry = savedCarry;
            busy = 0;
            break;
        case 0x30: break; // PA is unconnected
        case 0x31: a = (a + 1) & 15; break;
        case 0x32: a = 15; break; // PM pulled high
        case 0x33: a = ps; break;
        case 0x34: a = pp; break;
        case 0x35: case 0x3e: break; // reserved, NOP
        case 0x36:
            if (a > 9 || carry) {
                a = (a + 6) & 15;
                carry = 1;
            }
            break;
        case 0x37:
            if (fetch() == 0x3e) {
                halted = 1;
                external = sound.on = 0;
            }
            break;
        case 0x38: case 0x39: counting = !(op & 1); break;
        case 0x3a: a = timer & 15; break;
        case 0x3b: a = timer >> 4; break;
        case 0x3c: timer = (timer & 240) | a; break;
        case 0x3d: timer = (timer & 15) | (a << 4); break;
        case 0x3f: a = (a + 15) & 15; break;
        case 0x40: add(fetch() & 15); break;
        case 0x41: add(16 - (fetch() & 15)); break;
        case 0x42: a &= fetch() & 15; break;
        case 0x43: a ^= fetch() & 15; break;
        case 0x44: a |= fetch() & 15; break;
        case 0x45: sound.start(fetch() & 15); break;
        case 0x46: r[4] = fetch() & 15; break;
        case 0x47: timer = fetch(); break;
        case 0x48: case 0x49: sound.loop = op & 1; break;
        case 0x4a: sound.on = 0; break;
        case 0x4b: sound.start(a); break;
        }
    }

    void step() {
        // The E-23 timer divides the oscillator by 16. A call and an
        // interrupt share the same single return slot.
        prescale ^= 1;
        if (!prescale && counting && ++timer == 0) overflow = 1;
        if (pending) {
            execute(pending);
            pending = 0;
            return;
        }
        if (enabled && !busy && (external || overflow)) {
            link = pc;
            savedCarry = carry;
            busy = 1;
            pc = external ? 8 : 4;
            if (external) external = 0;
            else overflow = 0;
        }
        uint8_t op = fetch();
        if (twoCycles(op)) pending = op;
        else execute(op);
    }

    void scanLine() {
        uint64_t pins = 0;
        if (!halted) {
            // B0/B1 drive SEG39, FE/FF drive SEG0. Even addresses
            // supply COM0..3 and odd addresses supply COM4..7.
            for (unsigned i = 0xb0 + (com >> 2); i < 256; i += 2)
                pins = (pins << 1) | ((ram[i] >> (com & 3)) & 1);
        }
        segments[com] = pins;
        com = (com + 1) & 7;
    }
} chip;
static_assert(sizeof(Chip) == 360, "Review the snapshot format before changing the HT1190 state");

bool valid(const Chip &s) {
    const Sound &t = s.sound;
    if (t.channel > 15 || t.index >= t.length() || t.elapsed >= t.duration() ||
        !t.noise || t.noise > 0x7fff || t.phase > 254 || t.level > 1 ||
        t.loop > 1 || t.on > 1) return false;
    for (auto pins : s.segments) if (pins >> 40) return false;
    for (auto value : s.r) if (value > 15) return false;
    for (unsigned i = 0; i < 256; ++i)
        if (s.ram[i] > 15 || ((i >> 4) == 10 && s.ram[i])) return false;
    return s.scan < ticks && s.samples < 48000 && s.pc < 4096 && s.link < 4096 &&
           s.com < 8 && s.a < 16 && s.ps >= 8 && s.ps < 16 && s.pp < 16 &&
           s.carry < 2 && s.prescale < 2 && s.counting < 2 && s.overflow < 2 &&
           s.enabled < 2 && s.busy < 2 && s.savedCarry < 2 && s.external < 2 &&
           s.halted < 2 && !(s.halted && (s.pending || t.on || s.external)) &&
           (!s.pending || (twoCycles(s.pending) && s.pending == program[(s.pc + 4095) & 4095]));
}

void run(unsigned buttons, uint32_t *pixels, int16_t *audio) {
    static constexpr uint8_t controls[] = {3, 2, 0}; // start/pause, mute, power
    static constexpr uint8_t directions[] = {8, 5, 7, 6}; // rotate, down, right, left
    if (buttons & (1u << 4)) buttons |= 1u << 8;
    uint8_t ps = pocket::activeLow(buttons, controls, 3) & 15;
    if (chip.halted && (chip.ps & ~ps & 4)) {
        chip.halted = 0;
        chip.external = 1;
    }
    chip.ps = ps;
    chip.pp = pocket::activeLow(buttons, directions, 4) & 15;

    for (unsigned i = 0; i < pocket::samples; ++i) {
        unsigned clocks = chip.samples + ticks;
        chip.samples = clocks % 48000;
        int sum = 0;
        for (unsigned j = 0; j < clocks / 48000; ++j) {
            if (!chip.halted) chip.step();
            sum += chip.sound.tick();
            chip.scan += 64 * 8;
            if (chip.scan >= ticks) {
                chip.scan -= ticks;
                chip.scanLine();
            }
        }
        audio[2*i] = audio[2*i + 1] = sum / int(clocks / 48000);
    }
    pocket::brick_pixels(chip.segments, pixels);
}
}

pocket::Board pocket::brick(const uint8_t *rom, const uint8_t *melody) {
    if (!rom || !melody) return {};
    program = rom;
    notes = melody;
    chip = {};
    chip.ps = chip.pp = 15;
    chip.sound.noise = 1;
    return snapshot<chip, valid>(252, 360, run);
}
