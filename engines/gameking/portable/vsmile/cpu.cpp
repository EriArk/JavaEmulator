// SPDX-License-Identifier: GPL-3.0-only
// Sunplus unSP interpreter. See NOTICE.txt for instruction references.
#include "spg.h"

namespace pocket::spg {
namespace {
enum : unsigned { C = 64, S = 128, Z = 256, N = 512 };

int signedWord(unsigned value) { return int(value ^ 0x8000) - 32768; }

bool condition(unsigned code, uint16_t flags) {
    const bool c = flags & C, s = flags & S, z = flags & Z, n = flags & N;
    // Each pair of adjacent branch conditions has opposite polarity.
    const bool positive[] = {c, s, z, n, c && !z, !s && !z, n != s, false};
    return positive[code >> 1] == bool(code & 1);
}

// The four-bit shift buffer is banked across interrupts. Treat a register
// and its buffer as one 20-bit quantity for shifts and rotations.
uint16_t shifted(Cpu &cpu, uint16_t value, unsigned form) {
    auto &sb = cpu.shift[cpu.active & 2 ? 2 : cpu.active & 1];
    const unsigned n = (form & 3) + 1;
    if ((form & 4) == 0) {
        unsigned wide = (unsigned(sb) << 16) | value;
        unsigned result = wide << n;
        if (form >= 48) result |= wide >> (20 - n);
        sb = (result >> 16) & 15;
        return uint16_t(result);
    }
    unsigned wide = (unsigned(value) << 4) | sb;
    if (form < 40 && (value & 0x8000)) wide |= 0xfff00000u;
    unsigned result = wide >> n;
    if (form >= 48) result |= wide << (20 - n);
    sb = result & 15;
    return uint16_t(result >> 4);
}

uint16_t alu(Cpu &cpu, unsigned operation, uint16_t x, uint16_t y, bool flags) {
    unsigned result;
    auto &status = cpu.r[sr];
    if (operation <= 4) {
        // SUB, SBC and CMP add the one's complement and a carry-in.
        if (operation >= 2) y = uint16_t(~y);
        const int carry = (operation & 1) ? bool(status & C) : operation >= 2;
        result = x + y + carry;
        if (flags) {
            status &= ~(C | S);
            if (result > 65535) status |= C;
            if (signedWord(x) + signedWord(y) + carry < 0) status |= S;
        }
    } else {
        switch (operation) {
        case 6: result = 0u - y; break;
        case 8: result = x ^ y; break;
        case 9: result = y; break;
        case 10: result = x | y; break;
        default: result = x & y; break; // AND and TEST
        }
    }
    if (flags) {
        status &= ~(N | Z);
        if (!uint16_t(result)) status |= Z;
        if (result & 0x8000) status |= N;
    }
    return uint16_t(result);
}
} // namespace

uint16_t Machine::fetch() {
    const unsigned addr = s.cpu.address();
    uint16_t word = read(addr);
    s.cpu.jump(addr + 1);
    return word;
}

void Machine::push(unsigned stack, uint16_t word) {
    const unsigned address = s.cpu.r[stack]--;
    write(address, word);
}

void Machine::trap(unsigned vector) {
    auto &r = s.cpu.r;
    push(sp, r[pc]);
    push(sp, r[sr]);
    r[sr] = 0;
    r[pc] = read(vector);
}

unsigned Machine::fault(uint16_t op) {
    s.cpu.halted = 1;
    s.cpu.faultPC = (s.cpu.address() - 1) & addressMask;
    s.cpu.faultOp = op;
    return 2;
}

unsigned Machine::special(uint16_t op) {
    auto &cpu = s.cpu;
    auto &r = cpu.r;
    const unsigned d = (op >> 9) & 7, src = op & 7;
    const unsigned mode = (op >> 6) & 7, arg = op & 63;
    if (mode == 1 || (mode == 2 && d == pc)) {
        const unsigned dest = (arg << 16) | fetch();
        if (mode == 1) {
            push(sp, r[pc]);
            push(sp, r[sr]);
        }
        cpu.jump(dest);
        return mode == 1 ? 9 : 5;
    }
    if (mode == 5) {
        if (arg <= 3) cpu.enabled = arg;
        else if (arg == 4 || arg == 5) cpu.fir = 5 - arg;
        else if (arg == 8 || arg == 9) cpu.enabled = (cpu.enabled & 2) | (arg & 1);
        else if (arg == 12 || arg == 14) cpu.enabled = (cpu.enabled & 1) | (arg & 2);
        else if ((arg & 39) == 32) {
            trap(0xfff5);
            return 10;
        } else if (arg != 37) return fault(op);
        return 2;
    }
    if (d == pc || src == pc) return fault(op);
    const bool block = mode & 2;
    if (!block && (arg >> 3) != 1) return fault(op);
    const unsigned size = block ? (((op >> 3) - 1) & 15) + 1 : 1;
    int64_t product = 0;
    uint16_t previous = 0;
    for (unsigned i = 0; i < size; ++i) {
        const uint16_t x = block ? read(r[d]) : r[d];
        const uint16_t y = block ? read(r[src]) : r[src];
        product += int64_t(mode & 4 ? signedWord(x) : int(x)) * signedWord(y);
        if (block) {
            if (cpu.fir && i) write(r[d], previous);
            previous = x;
            ++r[d];
            ++r[src];
        }
    }
    r[3] = uint16_t(product);
    r[4] = uint16_t(uint32_t(product) >> 16);
    return block ? 6 + 10 * size : 12;
}

unsigned Machine::step() {
    auto &cpu = s.cpu;
    auto &r = cpu.r;
    if (cpu.halted) return 2;
    if (cpu.enabled && !(cpu.active & 2)) {
        const unsigned pending = interrupts();
        if ((pending & 256) && (cpu.enabled & 2)) {
            cpu.active |= 2;
            trap(0xfff6);
            return 10;
        }
        if ((pending & 255) && !cpu.active && (cpu.enabled & 1)) {
            cpu.active = 1;
            unsigned irq = 0;
            while (!(pending & (1u << irq))) ++irq;
            trap(0xfff8 + irq);
            return 10;
        }
    }

    const uint16_t op = fetch();
    const unsigned fn = op >> 12, d = (op >> 9) & 7, src = op & 7;
    const unsigned mode = (op >> 6) & 7, n = (op >> 3) & 7, imm = op & 63;
    if (fn == 15) return special(op);
    if (d == pc && mode < 2) {
        if (!condition(fn, r[sr])) return 2;
        cpu.jump(cpu.address() + (mode ? 0u - imm : imm));
        return 4;
    }

    if (mode == 2) {
        if (fn == 13 && n <= d + 1) {
            for (unsigned i = 0; i < n; ++i) push(src, r[d - i]);
        } else if (fn == 9 && (d + n <= pc || op == 0x9a98)) {
            // RETF restores SR then PC. RETI also leaves the interrupt bank.
            if (op == 0x9a98) cpu.active &= (cpu.active & 2) ? 1 : 0;
            for (unsigned i = 1; i <= n && d + i <= pc; ++i)
                r[d + i] = read(++r[src]);
        } else return fault(op);
        return op == 0x9a98 ? 8 : 4 + 2 * n;
    }

    if (fn == 5 || fn == 7 || fn == 14) return fault(op);
    const bool store = fn == 13;
    uint16_t x = r[d], y = 0;
    unsigned cost = 0, addr = 0;
    bool memory = false, output = false;
    switch (mode) {
    case 0:
        addr = r[bp] + imm;
        memory = true;
        cost = 6;
        break;
    case 1:
        if (store) return fault(op);
        y = imm;
        cost = 2;
        break;
    case 3: {
        const unsigned ds = (n & 4) ? (r[sr] >> 10) : 0;
        const unsigned before = (ds << 16) | r[src];
        // [++r] wraps before the bus access. Only DS:[++r] carries into the segment.
        const unsigned mask = (n & 4) ? addressMask : 0xffffu;
        const unsigned next = (before + ((n & 3) == 1 ? -1u : 1u)) & mask;
        addr = (n & 3) == 3 ? next : before;
        if (n & 3) {
            r[src] = uint16_t(next);
            if (n & 4) r[sr] = (r[sr] & 1023) | ((next >> 16 & 63) << 10);
        }
        x = r[d];
        memory = true;
        cost = 6 + (d == pc);
        break;
    }
    case 7:
        addr = imm;
        memory = true;
        cost = 5 + (d == pc);
        break;
    default:
        if (mode == 4 && n >= 1 && n <= 3) {
            if (store && n != 3) return fault(op);
            x = r[src];
            const uint16_t operand = fetch();
            if (n == 1) y = operand;
            else {
                addr = operand;
                memory = n == 2;
                output = n == 3;
                y = r[d];
            }
            cost = (n == 1 ? 4 : 7) + (d == pc);
        } else {
            if (store) return fault(op);
            y = mode == 4 && !n ? r[src] : shifted(cpu, r[src], mode * 8 + n);
            cost = d == pc ? 5 : 3;
        }
    }
    if (store) write(addr, x);
    else {
        if (memory) y = read(addr);
        const uint16_t result = alu(cpu, fn, x, y, d != pc);
        if (fn != 4 && fn != 12) {
            if (output) write(addr, result);
            else r[d] = result;
        }
    }
    return cost;
}
} // namespace pocket::spg
