// SPDX-License-Identifier: GPL-3.0-only
// ARCtangent A5 interpreter. Instruction and DSP references in NOTICE.txt.
#include "hardware.h"
#include <climits>

namespace pocket::leap {
namespace {
constexpr Word V = 0x100, C = 0x200, N = 0x400, Z = 0x800;
constexpr unsigned gp = 26, sp = 28, blink = 31, count = 60, limm = 62, pcl = 63;

unsigned compact(unsigned n) { return (n & 7) + ((n & 4) ? 8 : 0); }
Word arithmeticRight(Word x, unsigned bits) {
    return (x >> bits) | ((x & 0x80000000u) ? ~(~0u >> bits) : 0);
}
Word rotate(Word x, unsigned bits) { return (x >> bits) | (x << ((32 - bits) & 31)); }
Word scaled(Word x, unsigned size) { return size == 0 ? x * 4 : size == 2 ? x * 2 : x; }
unsigned width(unsigned size) { return size == 0 ? 4 : size; }

struct Decoder {
    Machine &m;
    Cpu &cpu;
    Word *r;
    Word next;
    bool taken = false;

    void bad() { m.s.fault = LeapsterFault::Instruction; }
    Word fetch() {
        const Byte *p = m.memory(next, 2);
        next += 2;
        if (!p) {
            m.s.fault = LeapsterFault::Fetch;
            return 0;
        }
        return p[0] | Word(p[1]) << 8;
    }
    void literal() {
        // Code stores the high halfword first. Data words are little-endian.
        Word hi = fetch();
        r[limm] = (hi << 16) | fetch();
    }
    void jump(Word dest, bool delayed = false, bool link = false) {
        taken = true;
        if (delayed) {
            cpu.target = dest & ~1u;
            cpu.delay = link ? 2 : 1;
        } else {
            if (link) r[blink] = next;
            next = dest & ~1u;
        }
    }
    void flag(Word bit, bool set) { cpu.status = set ? cpu.status | bit : cpu.status & ~bit; }
    void nz(Word x) {
        flag(N, x >> 31);
        flag(Z, !x);
    }
    Word add(Word x, Word y, bool sub, bool flags, Word carry = 0) {
        Word value = sub ? x - y - carry : x + y + carry;
        if (flags) {
            nz(value);
            flag(C, sub ? uint64_t(x) < uint64_t(y) + carry : uint64_t(x) + y + carry > UINT32_MAX);
            flag(V, ((x ^ value) & (sub ? x ^ y : ~(x ^ y))) >> 31);
        }
        return value;
    }
    bool condition(unsigned n) {
        bool z = cpu.status & Z, c = cpu.status & C, v = cpu.status & V, neg = cpu.status & N;
        switch (n) {
        case 0: return true;
        case 1: return z;
        case 2: return !z;
        case 3: return !neg;
        case 4: return neg;
        case 5: return c;
        case 6: return !c;
        case 7: return v;
        case 8: return !v;
        case 9: return !z && neg == v;
        case 10: return neg == v;
        case 11: return neg != v;
        case 12: return z || neg != v;
        case 13: return !z && !c;
        case 14: return z || c;
        case 15: return !z && !neg;
        default: bad(); return false;
        }
    }
    void product(Word x, Word y, bool sign) {
        uint64_t result = sign ? uint64_t(int64_t(int32_t(x)) * int32_t(y)) : uint64_t(x) * y;
        // Both MLO and MMID return the low word on this implementation.
        r[57] = r[58] = Word(result);
        r[59] = Word(result >> 32);
    }
    Word xy(unsigned reg, bool write, Word value);
    Word get(unsigned index) {
        return index >= 32 && index < 56 ? xy(index, false, 0) : r[index];
    }
    void put(unsigned index, Word value) {
        if (index >= 32 && index < 56) xy(index, true, value);
        else if (index < limm) r[index] = value;
    }
    Word aux(Word address, bool write, Word value = 0);
    Word dual(Word x, Word y, unsigned op);
    void single(unsigned group, unsigned op, unsigned dest, Word x, bool flags);
    void alu(unsigned group, unsigned op, unsigned dest, Word x, Word y, bool flags);
    void branch(Word op);
    void memory(Word op);
    void wide(Word op);
    void narrow(Word op);
};

Word Decoder::xy(unsigned reg, bool write, Word value) {
    bool modify = reg < 48;
    unsigned index = modify ? (reg - 32) / 2 : reg - 48;
    Word &addr = cpu.xy[index];
    Word mode = cpu.xy[8 + index * 2 + (modify && (reg & 1))];
    auto &plane = cpu.bank[cpu.xy[24] & 1][index / 4];
    if (mode & (1u << 29)) {
        Word &cell = plane[(addr >> 1) & 1023];
        unsigned shift = (addr & 1) * 16;
        if (write) cell = combine(cell, (value >> 16) << shift, 0xffffu << shift);
        else value = (cell >> shift) << 16;
    } else {
        if (write) plane[addr & 1023] = value;
        else value = plane[addr & 1023];
    }
    if (modify) {
        int delta = int16_t(mode);
        unsigned length = (mode >> 16) & 4095;
        if (!length) addr += delta;
        else {
            Word size = 1;
            while (size < length) size *= 2;
            int off = (int(addr & (size - 1)) + delta) % int(length);
            addr = (addr & ~(size - 1)) + (off < 0 ? off + int(length) : off);
        }
    }
    return value;
}

Word Decoder::aux(Word address, bool write, Word value) {
    if (address >= 0x80 && address <= 0x9f) {
        Word &slot = cpu.xy[address - 0x80];
        if (write) {
            slot = value;
            if (address == 0x9b) m.burst(value);
        }
        return address == 0x98 ? slot & ~0x10u : slot;
    }
    if (address - 0x21 < 3 || address - 0x100 < 3) {
        Word &slot = address < 0x100 ? cpu.auxTimer[0][address - 0x21] : cpu.auxTimer[1][address - 0x100];
        if (write) slot = value;
        return slot;
    }
    switch (address) {
    case 2: if (write) cpu.start = value & ~1u; return cpu.start;
    case 3: if (write) cpu.end = value & ~1u; return cpu.end;
    case 6: return cpu.pc;
    case 10: return cpu.status;
    case 11: case 12:
        if (write) cpu.saved[address - 11] = value;
        return cpu.saved[address - 11];
    case 0x12: if (write) r[59] = value; return r[59];
    case 0x25: if (write) cpu.vector = value & ~1023u; return cpu.vector;
    case 0x41:
        if (write) cpu.macMode = (value & ~0x122u) | ((value & 2) ? 0 : cpu.macMode & 0x120);
        return cpu.macMode;
    case 0x43: if (write) cpu.active &= ~value; return cpu.active;
    case 0x200: if (write) cpu.levels = value; return cpu.levels;
    default: return 0;
    }
}

Word Decoder::dual(Word x, Word y, unsigned op) {
    Word value = 0;
    for (unsigned i = 0; i < 2; ++i) {
        const unsigned shift = 16 * i;
        int64_t p = int64_t(int16_t(x >> shift)) * int16_t(y >> shift);
        auto &acc = cpu.accumulator[i];
        if (op == 12) acc = uint64_t(p);
        else acc += uint64_t(op == 16 ? p : -p);
        int64_t result = int64_t(acc + ((cpu.macMode & 4) ? 0x4000 : 0)) >> ((cpu.macMode & 8) ? 15 : 16);
        if (clip(result) != result) cpu.macMode |= i ? 0x100 : 0x20;
        value |= Word(uint16_t(clip(result))) << shift;
    }
    return value;
}

void Decoder::single(unsigned group, unsigned op, unsigned dest, Word x, bool flags) {
    Word y;
    if (group == 4) {
        switch (op) {
        case 0: y = add(x, x, false, flags); break;
        case 1: y = arithmeticRight(x, 1); break;
        case 2: y = x >> 1; break;
        case 3: y = rotate(x, 1); break;
        case 4: y = (x >> 1) | (cpu.status & C ? 0x80000000u : 0); break;
        case 5: y = extend(x, 8); break;
        case 6: y = extend(x, 16); break;
        case 7: y = x & 0xff; break;
        case 8: y = x & 0xffff; break;
        case 9:
            y = int32_t(x) < 0 ? 0u - x : x;
            if (flags) { flag(C, false); flag(V, y == 0x80000000); }
            break;
        case 10: y = ~x; break;
        case 11: y = add(x, x, false, flags, bool(cpu.status & C)); break;
        case 12: y = m.read(x); m.write(x, get(dest)); break;
        default: return bad();
        }
        if (flags && op >= 1 && op <= 4) flag(C, x & 1);
    } else {
        switch (op) {
        case 0: y = rotate(x, 16); break;
        case 1: case 8: {
            Word v = op == 8 ? extend(x, 16) : x;
            if (flags) nz(v);
            flags = false;
            if (int32_t(v) < 0) v = ~v;
            y = (v ? unsigned(__builtin_clz(v)) : 32) - (op == 8 ? 17 : 1);
            break;
        }
        case 2: y = Word(clip(int32_t(x))); break;
        case 3: y = Word(clip((int64_t(int32_t(x)) + 32768) >> 16)); break;
        case 4: case 5: case 6: case 7: {
            int64_t n = op & 1 ? int32_t(x) : int16_t(x);
            int64_t result = (op >= 6 || n < 0) ? -n : n;
            y = op & 1 ? Word(std::min<int64_t>(result, INT32_MAX)) : Word(clip(result));
            if (flags) flag(V, int32_t(y) != result);
            break;
        }
        default: return bad();
        }
    }
    if (flags) nz(y);
    put(dest, y);
}

void Decoder::alu(unsigned group, unsigned op, unsigned dest, Word x, Word y, bool flags) {
    unsigned n = y & 31;
    Word z;
    if (group == 5) {
        switch (op) {
        case 0: z = x << n; break;
        case 1: z = x >> n; break;
        case 2: z = arithmeticRight(x, n); break;
        case 3: z = rotate(x, n); break;
        case 4: case 5: return product(x, y, op == 4);
        case 6: case 7: case 10: case 11: {
            int64_t wide = int32_t(x);
            if (op == 6) wide += int32_t(y);
            if (op == 7) wide -= int32_t(y);
            if (op == 10) wide *= int64_t(1) << n;
            if (op == 11) wide >>= n;
            z = Word(std::clamp<int64_t>(wide, INT32_MIN, INT32_MAX));
            if (flags) flag(V, int32_t(z) != wide);
            break;
        }
        case 12: case 16: case 20: z = dual(x, y, op); break;
        case 40: case 41: {
            z = 0;
            bool overflow = false;
            for (unsigned shift : {0u, 16u}) {
                int sum = int16_t(x >> shift) + (op == 40 ? 1 : -1) * int16_t(y >> shift);
                overflow |= sum != clip(sum);
                z |= Word(uint16_t(clip(sum))) << shift;
            }
            if (flags) flag(V, overflow);
            break;
        }
        default: return bad();
        }
        if (flags && op < 4 && (n || op == 3)) flag(C, n && ((x >> (op ? n - 1 : 32 - n)) & 1));
    } else {
        switch (op) {
        case 0: case 1: case 2: case 3:
            z = add(x, y, op & 2, flags, (op & 1) && (cpu.status & C));
            break;
        case 4: z = x & y; break;
        case 5: z = x | y; break;
        case 6: z = x & ~y; break;
        case 7: z = x ^ y; break;
        case 8: case 9: {
            bool less = int32_t(x) < int32_t(y);
            z = (op == 8 ? less : !less) ? y : x;
            if (flags) {
                add(x, y, true, true);
                flag(C, op == 8 ? int32_t(y) >= int32_t(x) : int32_t(y) <= int32_t(x));
            }
            break;
        }
        case 10: z = y; break;
        case 11: return nz(x & y);
        case 12: add(x, y, true, true); return;
        case 13: add(y, x, true, true); return;
        case 14: z = add(y, x, true, flags); break;
        case 15: z = x | (1u << n); break;
        case 16: z = x & ~(1u << n); break;
        case 17: return nz(x & (1u << n));
        case 18: z = x ^ (1u << n); break;
        case 19: z = x & (~0u >> (31 - n)); break;
        case 20: case 21: case 22: z = add(x, y << (op - 19), false, flags); break;
        case 23: case 24: case 25: z = add(x, y << (op - 22), true, flags); break;
        case 26: case 27: case 28: case 29: {
            uint64_t p = op < 28 ? uint64_t(int64_t(int32_t(x)) * int32_t(y)) : uint64_t(x) * y;
            z = Word(op == 27 || op == 28 ? p >> 32 : p);
            if (flags && (op == 26 || op == 29))
                flag(V, op == 26 ? uint64_t(int64_t(int32_t(z))) != p : p > UINT32_MAX);
            break;
        }
        default: return bad();
        }
    }
    if (flags) nz(z);
    put(dest, z);
}

void Decoder::branch(Word op) {
    bool link = op >> 27;
    if (link && (op & 0x10000)) {
        unsigned b = ((op >> 24) & 7) | ((op >> 9) & 56), c = (op >> 6) & 63;
        if (b == limm || (!(op & 16) && c == limm)) literal();
        if (m.s.fault != LeapsterFault::None) return;
        Word x = get(b), y = op & 16 ? c : get(c);
        bool take;
        switch (op & 15) {
        case 0: take = x == y; break;
        case 1: take = x != y; break;
        case 2: take = int32_t(x) < int32_t(y); break;
        case 3: take = int32_t(x) >= int32_t(y); break;
        case 4: take = x < y; break;
        case 5: take = x >= y; break;
        case 14: take = !(x & (1u << (y & 31))); break;
        case 15: take = x & (1u << (y & 31)); break;
        default: return bad();
        }
        Word off = extend(((op >> 16) & 254) | ((op >> 7) & 256), 9);
        if (take) jump(r[pcl] + off, op & 32);
        return;
    }
    bool far = op & (link ? 0x20000 : 0x10000);
    Word off = ((op >> 16) & (link ? 0x7fc : 0x7fe)) | ((op & 0xffc0) << 5);
    if (far) off |= (op & 15) << 21;
    if (far || condition(op & 31)) jump(r[pcl] + extend(off, far ? 25 : 21), op & 32, link);
}

void Decoder::memory(Word op) {
    bool store = (op >> 27) == 3, indexed = (op >> 27) == 4;
    unsigned b = ((op >> 24) & 7) | ((op >> 9) & 56), c = (op >> 6) & 63;
    unsigned size = (op >> (indexed ? 17 : store ? 1 : 7)) & 3;
    unsigned mode = (op >> (indexed ? 22 : store ? 3 : 9)) & 3;
    bool sign = !store && (op & (indexed ? 0x10000 : 64));
    if (size == 3 || (!size && sign) || (mode == 3 && size == 1) ||
        ((mode == 1 || mode == 2) && b == limm)) return bad();
    if (b == limm || ((store || indexed) && c == limm)) literal();
    if (m.s.fault != LeapsterFault::None) return;
    Word base = get(b);
    Word off = indexed ? get(c) : extend(((op >> 16) & 255) | ((op >> 7) & 256), 9);
    if (mode == 3) off = scaled(off, size);
    Word addr = mode == 2 ? base : base + off;
    if (mode == 1) put(b, addr);
    if (store) m.write(addr, get(c), width(size));
    else {
        Word value = m.read(addr, width(size));
        put(op & 63, sign ? extend(value, size * 8) : value);
    }
    if (mode == 2) put(b, base + off);
}

void Decoder::wide(Word op) {
    unsigned group = op >> 27, sub = (op >> 16) & 63, form = (op >> 22) & 3;
    unsigned a = op & 63, b = ((op >> 24) & 7) | ((op >> 9) & 56), c = (op >> 6) & 63;
    bool flags = op & 0x8000;
    if (group < 2) return branch(op);
    if (group == 2 || group == 3 || (group == 4 && (sub & 56) == 48)) return memory(op);
    if (group > 5) return bad();
    Word imm = form == 2 ? extend(c | (a << 6), 12) : c;
    if (group == 4 && sub == 40) {
        if (form < 2) return bad();
        Word end = r[pcl] + 2 * imm;
        if (form == 3 && !condition(a & 31)) jump(end);
        else { cpu.start = next; cpu.end = end; }
        return;
    }
    bool regC = form == 0 || (form == 3 && !(a & 32));
    bool regB = sub != 47 && (group == 5 || (sub != 10 && (sub < 32 || sub == 43)));
    if ((regB && b == limm) || (regC && c == limm)) literal();
    if (m.s.fault != LeapsterFault::None || (form == 3 && !condition(a & 31))) return;
    // Conditional instructions still consume their literal on a failed test.
    Word x = regB ? get(b) : 0;
    Word y = regC ? get(c) : imm;
    if (sub == 47) {
        if (form > 1) return bad();
        if (group == 4 && a == 63) {
            if (b == 1) cpu.asleep = 1;
            else if (b != 3) bad(); // SYNC completes immediately
            return;
        }
        return single(group, a, b, y, flags);
    }
    if (group == 4) {
        if (sub >= 32 && sub <= 35) {
            if (flags) {
                if (!regC || (c != 29 && c != 30)) return bad();
                cpu.status = cpu.saved[c - 29];
                cpu.active &= ~(1u << (c - 29));
            }
            return jump(y, sub & 1, sub & 2);
        }
        if (sub == 41) {
            if (y & 1) return bad();
            cpu.status = y & 0xf06;
            return;
        }
        if (sub == 42) return put(b, aux(y, false));
        if (sub == 43) { aux(y, true, x); return; }
    }
    alu(group, sub, (form >= 2 || (group == 4 && sub == 10)) ? b : a, x, y, flags);
}

void Decoder::narrow(Word op) {
    unsigned group = op >> 11, b = compact(op >> 8), c = compact(op >> 5);
    unsigned u = op & 7, n = op & 31, sub = (op >> 3) & 3, code = (op >> 5) & 7;
    Word x = r[b], y = r[c];
    switch (group) {
    case 12: r[compact(u)] = sub == 3 ? x + y : m.read(x + y, width(sub)); break;
    case 13:
        r[c] = sub == 0 ? x + u : sub == 1 ? x - u : sub == 2 ? x << u : arithmeticRight(x, u);
        break;
    case 14: {
        unsigned high = (u << 3) | code;
        if (sub == 3) return put(high, x);
        if (high == limm) literal();
        if (m.s.fault != LeapsterFault::None) return;
        Word src = get(high);
        if (!sub) r[b] += src;
        if (sub == 1) r[b] = src;
        if (sub == 2) add(x, src, true, true);
        break;
    }
    case 15:
        switch (n) {
        case 0:
            if (code < 4) return jump(x, code & 1, code & 2);
            if (code == 6) { if (!(cpu.status & Z)) r[b] = 0; return; }
            if (code != 7) return bad();
            switch ((op >> 8) & 7) {
            case 0: return;
            case 4: if (cpu.status & Z) jump(r[blink]); return;
            case 5: if (!(cpu.status & Z)) jump(r[blink]); return;
            case 6: case 7: return jump(r[blink], op & 256);
            default: return bad();
            }
        case 2: case 4: case 5: case 6: case 7: case 11: case 20: case 21: case 22:
            return alu(4, n, b, x, y, false);
        case 12: return product(x, y, true);
        case 13: case 14: case 15: case 16: case 17: case 18:
            return single(4, n - 8, b, y, false);
        case 19: r[b] = 0u - y; return;
        case 24: case 25: case 26: return alu(5, n - 24, b, x, y, false);
        case 27: case 28: case 29: return single(4, n - 27, b, y, false);
        default: return bad();
        }
    case 16: case 17: case 18: case 19: case 20: case 21: case 22: {
        unsigned size = group == 19 ? 2 : group & 3;
        Word addr = x + scaled(n, size);
        if (group >= 20) m.write(addr, y, width(size));
        else {
            Word v = m.read(addr, width(size));
            r[c] = group == 19 ? extend(v, 16) : v;
        }
        break;
    }
    case 23: {
        constexpr Byte ops[]{0, 1, 2, 2, 15, 16, 19, 17};
        return alu(code < 3 ? 5 : 4, ops[code], b, x, n, false);
    }
    case 24: {
        Word addr = r[sp] + n * 4;
        switch (code) {
        case 0: case 1: r[b] = m.read(addr, code ? 1 : 4); break;
        case 2: case 3: m.write(addr, x, code == 3 ? 1 : 4); break;
        case 4: r[b] = addr; break;
        case 5:
            if (b > 1) return bad();
            r[sp] = b ? r[sp] - n * 4 : addr;
            break;
        default:
            if (n != 1 && n != 17) return bad();
            if (code == 6) { r[n == 17 ? blink : b] = m.read(r[sp]); r[sp] += 4; }
            else { r[sp] -= 4; m.write(r[sp], n == 17 ? r[blink] : x); }
        }
        break;
    }
    case 25: {
        unsigned kind = (op >> 9) & 3;
        Word offset = extend(op, 9);
        r[0] = kind == 3 ? r[gp] + offset * 4 : m.read(r[gp] + scaled(offset, kind), width(kind));
        break;
    }
    case 26: r[b] = m.read(r[pcl] + 4 * (op & 255)); break;
    case 27: r[b] = op & 255; break;
    case 28:
        if (op & 128) add(x, op & 127, true, true);
        else r[b] += op & 127;
        break;
    case 29:
        if (bool(x) == bool(op & 128)) jump(r[pcl] + 2 * extend(op, 7));
        break;
    case 30: {
        unsigned kind = (op >> 9) & 3;
        constexpr Byte cc[]{9, 10, 11, 12, 13, 6, 5, 14};
        if (condition(kind == 3 ? cc[(op >> 6) & 7] : kind))
            jump(r[pcl] + 2 * extend(op, kind == 3 ? 6 : 9));
        break;
    }
    case 31: jump(r[pcl] + 4 * extend(op, 11), false, true); break;
    default: return bad();
    }
}
} // namespace

void Machine::interrupt() {
    Cpu &c = s.cpu;
    Word waiting = c.pending;
    if (!waiting || c.delay) return;
    unsigned level = ((c.status & 4) && (waiting & c.levels)) ? 1 : 0;
    if (!level && !(c.status & 2)) return;
    waiting &= level ? c.levels : ~c.levels;
    if (!waiting) return;
    // Timers 6 and 7 outrank external IRQs. Higher external numbers win.
    unsigned vector = 31u - __builtin_clz((waiting & 0xc0) ? waiting & 0xc0 : waiting);
    c.pending &= ~(1u << vector);
    c.saved[level] = c.status;
    c.reg[29 + level] = c.pc;
    c.active |= 1u << level;
    c.status &= level ? ~6u : ~2u;
    c.asleep = 0;
    c.pc = c.vector + 8 * vector;
    ++c.interrupts;
}

void Machine::step() {
    Cpu &c = s.cpu;
    Decoder d{*this, c, c.reg, c.pc};
    Word delay = c.delay, target = c.target;
    c.reg[pcl] = c.pc & ~3u;
    Word op = d.fetch();
    bool wide = op < 0x6000;
    if (wide) op = (op << 16) | d.fetch();
    c.opcode = op;
    if (s.fault != LeapsterFault::None) return;
    if (wide) d.wide(op);
    else d.narrow(op);
    if (s.fault != LeapsterFault::None) return;
    ++c.instructions;
    if (delay) {
        if (delay == 2) c.reg[blink] = d.next;
        c.delay = 0;
        c.pc = target;
    } else if (!d.taken && d.next == c.end && --c.reg[count]) {
        // A taken branch directly to LP_END exits without repeating.
        c.pc = c.start;
    } else c.pc = d.next;
}
} // namespace pocket::leap
