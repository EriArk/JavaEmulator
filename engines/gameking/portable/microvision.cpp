// SPDX-License-Identifier: GPL-3.0-only
// Microvision cartridge CPUs, panel and HLCD0488. Hardware behaviour adapted
// from individual BSD-3-Clause MAME files. See MICROVISION.txt for credits.
#include "board.h"
#include <algorithm>

namespace {
const uint8_t *program;

struct Display {
    uint32_t staging, held;
    uint16_t exposure[256];
    uint8_t index, lines;

    // Both control pins change together on a port write. The addressed
    // nibble is transparent while the clock is low, even with latch high.
    void write(unsigned data, unsigned pins) {
        if (pins & 1) index = 0;
        if (!(pins & 2)) {
            unsigned shift = 28 - 4 * index;
            staging = (staging & ~(15u << shift)) | (data << shift);
        } else if (pins & 1) {
            held = staging;
        } else if (!(lines & 2)) {
            index = (index + 1) & 7;
        }
        lines = pins;
    }
};

struct Tms1100 {
    uint16_t r;
    uint8_t out, ram[128], a, x, y, status;
    uint8_t pc, page, nextPage, chapter, nextChapter, called, savedPc, savedChapter;
    unsigned keys(unsigned panel) const;
    void step(unsigned panel);
};

struct Intel8021 {
    uint16_t pc;
    uint8_t ram[64], a, carry, aux, sp, p0, p1, p2, second;
    uint8_t timer, mode, prescale, overflow, lastT1;
    uint8_t fetch();
    void branch(bool take);
    void add(unsigned value, unsigned input);
    void port2(uint8_t data);
    void step(unsigned panel);
};

struct State {
    uint32_t hz, phase;
    uint16_t mask, delay;
    uint8_t intel, pla, paddle, position;
    Display lcd;
    Tms1100 t;
    Intel8021 i;
} s;

unsigned reverse4(unsigned v) {
    return ((v & 1) << 3) | ((v & 2) << 1) | ((v & 4) >> 1) | ((v & 8) >> 3);
}

unsigned Tms1100::keys(unsigned panel) const {
    unsigned k = 0;
    for (unsigned col = 0; col < 3; ++col)
        if (r & (0x100u << col)) k |= (panel >> (4 * col)) & 15;
    if (s.paddle && (r & 4) && !s.delay) k |= 8;
    return k;
}

void Tms1100::step(unsigned panel) {
    unsigned op = program[(chapter << 10) | (page << 6) | pc];
    // Six-bit XNOR counter with 63 inserted between 31 and 62.
    unsigned feedback = 1 ^ (pc >> 5) ^ ((pc >> 4) & 1) ^ ((pc & 31) == 31);
    pc = ((pc << 1) | feedback) & 63;
    bool take = status;
    status = 1;
    if (op >= 0x80) {
        if (!take) return;
        unsigned oldPage = page;
        if (!called) page = nextPage;
        if (op & 0x40) {
            if (!called) {
                savedPc = pc;
                savedChapter = chapter;
                called = 1;
            }
            nextPage = oldPage;
        }
        chapter = nextChapter;
        pc = op & 63;
        return;
    }

    // Direct decode of the cartridge microinstructions. Both output PLAs
    // ignore the status latch. The default reverses the four A pins.
    uint8_t &m = ram[16 * x + y];
    unsigned k = reverse4(op);
    unsigned bit = 1u << (k >> 2);
    auto sum = [&](unsigned n) {
        status = n >= 16;
        a = n & 15;
    };
    auto advance = [&] {
        status = y == 15;
        y = (y + 1) & 15;
    };
    auto retreat = [&] {
        status = y != 0;
        y = (y + 15) & 15;
    };
    switch (op >> 4) {
        case 1: nextPage = k; return;
        case 4: y = k; return;
        case 5: status = y != k; return;
        // TCMIY increments Y without gating the next branch on carry.
        case 6: m = k; y = (y + 1) & 15; return;
        case 7: sum((op == 0x7f ? 0 : a) + k + 1); return;
    }
    switch (op) {
        case 0x00: status = m != a; break;
        case 0x01: status = m >= a; break;
        case 0x02: status = y != a; break;
        case 0x03: std::swap(a, m); break;
        case 0x04: retreat(); break;
        case 0x05: advance(); break;
        case 0x06: sum(m + a); break;
        case 0x07: sum(m + 15); break;
        case 0x08: a = keys(panel); break;
        case 0x09: x ^= 4; break;
        case 0x0a:
            out = s.pla ? a : reverse4(a);
            s.lcd.write(out, (r >> 6) & 3);
            break;
        case 0x0b: nextChapter ^= 1; break;
        case 0x0c: case 0x0d:
            if (x >= 4 || y >= 11) break;
            if (s.paddle && y == 2 && op == 0x0d && !(r & 4)) {
                // K8 goes high strictly after the RC charge time.
                unsigned us = 500 + s.position * 1500 / 255;
                s.delay = uint64_t(us) * s.hz / 6000000 + 1;
            }
            if (op == 0x0d) r |= 1u << y;
            else r &= ~(1u << y);
            s.lcd.write(out, (r >> 6) & 3);
            break;
        case 0x0e: status = keys(panel) != 0; break;
        case 0x0f:
            if (called) {
                called = 0;
                pc = savedPc;
                chapter = savedChapter;
            }
            page = nextPage;
            break;
        case 0x20: y = a; break;
        case 0x21: a = m; break;
        case 0x22: y = m; break;
        case 0x23: a = y; break;
        case 0x24: m = a; retreat(); break;
        case 0x25: m = a; advance(); break;
        case 0x26: m = a; a = 0; break;
        case 0x27: m = a; break;
        case 0x3c: sum(m + 16 - a); break;
        case 0x3d: sum(16 - a); break;
        case 0x3e: sum(m + 1); break;
        case 0x3f: status = m != 0; break;
        default:
            if (op < 0x30) x = k >> 1;
            else if (op < 0x34) m |= bit;
            else if (op < 0x38) m &= ~bit;
            else status = (m & bit) != 0;
    }
}

uint8_t readIntel(unsigned address) {
    // Only the lower half of the 11-bit address space is populated.
    return address < 1024 ? program[address] : 0;
}

uint8_t Intel8021::fetch() {
    uint8_t data = readIntel(pc);
    pc = (pc + 1) & 0x7ff;
    return data;
}

void Intel8021::branch(bool take) {
    unsigned page = pc & 0x700; // Page containing the operand.
    uint8_t offset = fetch();
    if (take) pc = page | offset;
}

void Intel8021::add(unsigned value, unsigned input) {
    unsigned result = a + value + input;
    aux = (a & 15) + (value & 15) + input > 15;
    carry = result > 255;
    a = result;
}

void Intel8021::port2(uint8_t data) {
    if (s.paddle && (p2 & 12) && !(data & 12)) {
        unsigned us = 10 + (255 - s.position) * 990 / 255;
        s.delay = (uint64_t(us) * s.hz + 29999999) / 30000000;
    }
    p2 = data;
}

bool expander(unsigned op) {
    switch (op & 0xfc) {
        case 0x0c: case 0x3c: case 0x8c: case 0x9c: return true;
        default: return false;
    }
}

bool twoCycles(unsigned op) {
    if ((op & 15) == 4 || (op & 0xf8) == 0xb8 || (op & 0xf8) == 0xe8) return true;
    switch (op) {
        case 0x03: case 0x08: case 0x09: case 0x0a: case 0x13: case 0x16:
        case 0x23: case 0x39: case 0x3a: case 0x43: case 0x46: case 0x53:
        case 0x56: case 0x83: case 0x90: case 0x96: case 0xa3: case 0xb0:
        case 0xb1: case 0xb3: case 0xc6: case 0xd3: case 0xe6: case 0xf6:
            return true;
        default: return expander(op);
    }
}

void Intel8021::step(unsigned panel) {
    bool t1 = !s.paddle || (p2 & 12) || s.delay;
    bool tick = false;
    if (mode == 1) {
        prescale = (prescale + 1) & 31;
        tick = !prescale;
    } else if (mode == 2) {
        tick = lastT1 && !t1;
        lastT1 = t1;
    }
    if (tick && ++timer == 0) overflow = 1;

    if (!second && twoCycles(readIntel(pc))) {
        second = 1;
        return;
    }
    second = 0;
    unsigned op = fetch();
    if ((op & 15) == 4) {
        unsigned target = ((op >> 5) << 8) | fetch();
        if (op & 16) {
            ram[8 + 2 * sp] = pc;
            ram[9 + 2 * sp] = (pc >> 8) | (carry << 7) | (aux << 6);
            sp = (sp + 1) & 7;
        }
        pc = target;
        return;
    }
    // The register and indirect forms share an ALU. The low 6 address
    // bits select internal RAM, including the register and return areas.
    if ((op & 8) || (op & 14) == 0) {
        uint8_t &v = ram[(op & 8) ? op & 7 : ram[op & 1] & 63];
        switch (op >> 4) {
            case 1: ++v; return;
            case 2: std::swap(a, v); return;
            case 4: a |= v; return;
            case 5: a &= v; return;
            case 6: add(v, 0); return;
            case 7: add(v, carry); return;
            case 10: v = a; return;
            case 11: v = fetch(); return;
            case 13: a ^= v; return;
            case 14: if (op & 8) branch(--v != 0); return;
            case 15: a = v; return;
        }
    }
    switch (op) {
        case 0x03: add(fetch(), 0); break;
        case 0x07: --a; break;
        case 0x08:
            // P0 can drive either side of the membrane matrix low.
            a = p0;
            for (unsigned col = 0; col < 3; ++col) {
                unsigned rows = ((panel >> (4 * col)) & 15) << 4;
                if (rows & ~p0) a &= ~(1u << col);
                if (!(p0 & (1u << col))) a &= ~rows;
            }
            break;
        case 0x09: a = p1; break;
        case 0x0a: a = p2; break;
        case 0x13: add(fetch(), carry); break;
        case 0x16: branch(overflow); overflow = 0; break;
        case 0x17: ++a; break;
        case 0x23: a = fetch(); break;
        case 0x27: a = 0; break;
        case 0x30: case 0x31: {
            uint8_t &v = ram[ram[op & 1] & 63];
            unsigned diff = (a ^ v) & 15;
            v ^= diff;
            a ^= diff;
            break;
        }
        case 0x37: a ^= 255; break;
        case 0x39: p1 = a; s.lcd.write(a >> 4, a & 3); break;
        case 0x3a: port2(a); break;
        case 0x42: a = timer; break;
        case 0x43: a |= fetch(); break;
        case 0x45: mode = 2; lastT1 = t1; break;
        case 0x46: branch(!t1); break;
        case 0x47: a = (a << 4) | (a >> 4); break;
        case 0x53: a &= fetch(); break;
        case 0x55: mode = 1; prescale = 0; break;
        case 0x56: branch(t1); break;
        case 0x57:
            if ((a & 15) > 9 || aux) {
                if (a > 249) carry = 1;
                a += 6;
            }
            if (a >= 160 || carry) {
                carry = 1;
                a += 96;
            }
            break;
        case 0x62: timer = a; break;
        case 0x65: mode = 0; break;
        case 0x67: case 0x77: {
            unsigned low = a & 1;
            a = (a >> 1) | ((op == 0x67 ? carry : low) << 7);
            if (op == 0x67) carry = low;
            break;
        }
        case 0x83:
            sp = (sp + 7) & 7;
            pc = ram[8 + 2 * sp] | ((ram[9 + 2 * sp] & 7) << 8);
            break;
        case 0x90: p0 = a; break;
        case 0x96: branch(a != 0); break;
        case 0x97: carry = 0; break;
        case 0xa3: a = readIntel((pc & 0x700) | a); break;
        case 0xa7: carry ^= 1; break;
        case 0xb3: pc = (pc & 0x700) | readIntel((pc & 0x700) | a); break;
        case 0xc6: branch(a == 0); break;
        case 0xd3: a ^= fetch(); break;
        case 0xe6: branch(!carry); break;
        case 0xf6: branch(carry); break;
        case 0xe7: case 0xf7: {
            unsigned high = a >> 7;
            a = (a << 1) | (op == 0xf7 ? carry : high);
            if (op == 0xf7) carry = high;
            break;
        }
        default:
            // No 8243 expander. Its commands still drive the P2 pins.
            // Other unassigned 8021 opcodes consume one idle cycle.
            if (expander(op)) {
                unsigned command = op < 0x10 ? 0 : op < 0x40 ? 4 : op < 0x90 ? 8 : 12;
                port2((p2 & 0xf0) | command | (op & 3));
                if (!command) a = 15;
                port2((p2 & 0xf0) | (a & 15));
            }
    }
}

// Accumulate the duty of each intersection between latch transfers.
// Bit 31 selects the top row and bit 15 selects the left column.
struct Scan {
    uint64_t on[256], start;
    void add(uint32_t held, uint64_t end) {
        for (unsigned y = 0; y < 16; ++y) {
            if (!(held & (0x80000000u >> y))) continue;
            for (unsigned x = 0; x < 16; ++x)
                if (held & (0x8000u >> x)) on[16 * y + x] += end - start;
        }
        start = end;
    }

    void render(uint32_t *pixels) const {
        for (unsigned j = 0; j < 256; ++j) {
            unsigned duty = on[j] * 65535 / start;
            auto &e = s.lcd.exposure[j];
            e = (3 * e + duty) / 4;
            unsigned light = 255 - std::min(255u, e * 8500u / 65535);
            pixels[j] = light * 0x010101;
        }
    }
};

unsigned period() { return (s.intel ? 30 : 6) * 48000; }

void run(unsigned buttons, uint32_t *pixels, int16_t *audio) {
    // c d e 3, x s w 2, z a q 1 in column order.
    static constexpr uint8_t keys[] = {15,12,8,2, 14,11,3,1, 13,10,0,9};
    unsigned panel = 0;
    for (unsigned j = 0; j < 12; ++j) panel |= ((buttons >> keys[j]) & 1) << j;
    panel &= ~s.mask;
    int direction = int((buttons >> 7) & 1) - int((buttons >> 6) & 1);
    s.position = std::clamp(s.position + 4 * direction, 0, 255);

    // One oscillator clock spans 48000 units and one PCM sample spans
    // hz units. Integrate both speaker leads across fractional cycles.
    Scan scan{};
    uint64_t elapsed = 0;
    for (unsigned j = 0; j < pocket::samples; ++j) {
        int area = 0;
        for (unsigned left = s.hz; left;) {
            unsigned span = std::min(left, period() - s.phase);
            int pins = s.intel ? s.i.p2 : s.t.r;
            int level = (pins & 1) - ((pins >> 1) & 1);
            area += (s.intel ? level : -level) * int(span);
            left -= span;
            elapsed += span;
            s.phase += span;
            if (s.phase == period()) {
                s.phase = 0;
                if (s.delay) --s.delay;
                uint32_t held = s.lcd.held;
                if (s.intel) s.i.step(panel);
                else s.t.step(panel);
                if (s.lcd.held != held) scan.add(held, elapsed);
            }
        }
        audio[2*j] = audio[2*j+1] = int64_t(area) * 8192 / s.hz;
    }
    scan.add(s.lcd.held, elapsed);
    scan.render(pixels);
}

bool valid(const State &v) {
    if (v.hz != s.hz || v.intel != s.intel || v.pla != s.pla ||
        v.mask != s.mask || v.paddle != s.paddle || v.phase >= period() ||
        v.lcd.index > 7 || v.delay > (s.paddle ? s.hz / (s.intel ? 30000 : 3000) + 1 : 0))
        return false;
    auto &t = v.t;
    for (auto n : t.ram) if (n >= 16) return false;
    if (t.a >= 16 || t.x >= 8 || t.y >= 16 || t.out >= 16 || t.r >= 2048 ||
        t.pc >= 64 || t.savedPc >= 64 || t.page >= 16 || t.nextPage >= 16 ||
        (t.chapter | t.nextChapter | t.savedChapter | t.called | t.status) > 1)
        return false;
    auto &i = v.i;
    return i.pc < 2048 && i.sp < 8 && i.prescale < 32 && i.mode <= 2 &&
           (i.carry | i.aux | i.second | i.overflow | i.lastT1) <= 1 &&
           (!i.second || (s.intel && twoCycles(readIntel(i.pc)))) &&
           v.lcd.lines == ((s.intel ? i.p1 : t.r >> 6) & 3);
}
}

pocket::Board pocket::microvision(const uint8_t *rom, unsigned bytes, unsigned clock,
                                 unsigned pla, bool paddle, unsigned mask) {
    if (!rom || (bytes != 1024 && bytes != 2048) || clock > 3000000 ||
        pla > 1 || mask > 0xfff) return {};
    program = rom;
    std::memset(&s, 0, sizeof(s));
    s.intel = bytes == 1024;
    s.hz = clock ? clock : (s.intel ? 3000000 : 500000);
    s.position = 128;
    s.mask = mask;
    s.paddle = paddle;
    s.pla = pla;
    if (s.intel) {
        s.i.p0 = s.i.p1 = s.i.p2 = 255;
        s.lcd.write(15, 3);
    } else {
        s.t.page = s.t.nextPage = 15;
    }
    return snapshot<s, valid>(16, 16, run);
}

void pocket::microvision_paddle(unsigned position) {
    s.position = std::min(255u, position);
}
