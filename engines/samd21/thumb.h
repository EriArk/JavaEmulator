// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <cstdint>

// ARMv6-M integer instructions used by the SAMD21 Arduino toolchain.
// The board provides the memory bus, exception selection and time source.
// No bootloader, firmware service hooks or host calls from the guest.
namespace samd {
using u8 = uint8_t;
using u16 = uint16_t;
using u32 = uint32_t;
using u64 = uint64_t;

template<class Bus> struct Thumb {
    u32 r[16]{}, psp{}, mask{}, control{}, exception{};
    bool n{}, z{}, c{}, v{}, sleeping{}, stopped{};
    Bus &bus() { return *static_cast<Bus *>(this); }
    u32 read(u32 a, unsigned bytes = 4) { return bus().load(a, bytes); }
    void write(u32 a, u32 x, unsigned bytes = 4) { bus().store(a, x, bytes); }

    u32 psr() const {
        return (u32(n) << 31) | (u32(z) << 30) | (u32(c) << 29) |
               (u32(v) << 28) | (1u << 24) | exception;
    }
    void flags(u32 x) { n = x >> 31; z = x & (1u << 30); c = x & (1u << 29); v = x & (1u << 28); }
    u32 nz(u32 x) { n = x >> 31; z = !x; return x; }
    u32 add(u32 a, u32 b, bool carry = false) {
        u64 sum = u64(a) + b + carry;
        c = sum >> 32;
        v = (~(a ^ b) & (a ^ u32(sum))) >> 31;
        return nz(sum);
    }
    u32 sub(u32 a, u32 b) { return add(a, ~b, true); }
    u32 shift(u32 x, unsigned type, unsigned count) {
        if (!count) return nz(x);
        switch (type) {
        case 0:
            c = count <= 32 && ((x >> (32 - count)) & 1);
            return nz(count < 32 ? x << count : 0);
        case 1:
            c = count <= 32 && ((x >> (count - 1)) & 1);
            return nz(count < 32 ? x >> count : 0);
        case 2:
            c = (x >> (count < 32 ? count - 1 : 31)) & 1;
            return nz(u32(int32_t(x) >> (count < 32 ? count : 31)));
        default:
            count &= 31;
            if (count) x = (x >> count) | (x << (32 - count));
            c = x >> 31;
            return nz(x);
        }
    }
    bool condition(unsigned i) const {
        bool ok;
        switch (i >> 1) {
        case 0: ok = z; break;
        case 1: ok = c; break;
        case 2: ok = n; break;
        case 3: ok = v; break;
        case 4: ok = c && !z; break;
        case 5: ok = n == v; break;
        default: ok = !z && n == v; break;
        }
        return ok != bool(i & 1);
    }
    bool process() const { return !exception && (control & 2); }
    void swapStack() { u32 x = psp; psp = r[13]; r[13] = x; }
    void enter(unsigned vector, u32 handler) {
        const bool usePsp = process();
        u32 align = r[13] & 4;
        u32 base = (r[13] - 32) & ~7u;
        for (unsigned i = 0; i < 4; ++i) write(base + i*4, r[i]);
        write(base + 16, r[12]); write(base + 20, r[14]); write(base + 24, r[15]);
        write(base + 28, psr() | (align << 7));
        r[13] = base;
        r[14] = exception ? 0xfffffff1 : (usePsp ? 0xfffffffd : 0xfffffff9);
        if (usePsp) swapStack();
        exception = vector;
        r[15] = handler & ~1u;
        sleeping = false;
    }
    void branch(u32 address) {
        if (!exception || address < 0xfffffff0) {
            r[15] = address & ~1u;
            return;
        }
        if (address & 4) swapStack();
        u32 base = r[13];
        for (unsigned i = 0; i < 4; ++i) r[i] = read(base + i*4);
        r[12] = read(base + 16); r[14] = read(base + 20); r[15] = read(base + 24) & ~1u;
        u32 x = read(base + 28);
        flags(x);
        exception = x & 0x1ff;
        r[13] = base + 32 + ((x >> 7) & 4);
    }
    void wide(u32 pc, unsigned a, unsigned b) {
        if ((b & 0xd000) == 0xd000) { // BL, sign-extended S:I1:I2:imm10:imm11:0
            u32 sign = (a >> 10) & 1;
            u32 offset = (-sign << 24) | ((1 ^ sign ^ (b >> 13 & 1)) << 23)
                        | ((1 ^ sign ^ (b >> 11 & 1)) << 22) | ((a & 1023) << 12) | ((b & 2047) << 1);
            r[14] = pc | 1;
            r[15] = pc + offset;
        } else if (a == 0xf3ef) { // MRS
            unsigned id = b & 255;
            u32 x = 0;
            if (id < 8) x = psr() & ((id & 4 ? 0 : 0xf0000000) | (id & 1 ? 511 : 0));
            if (id == 8 || id == 9) x = ((id == 9) == process()) ? r[13] : psp;
            if (id == 16) x = mask;
            if (id == 20) x = control;
            r[b >> 8 & 15] = x;
        } else if ((a & 0xfff0) == 0xf380) { // MSR
            unsigned id = b & 255;
            u32 x = r[a & 15];
            if (id < 4) flags(x);
            if (id == 8 || id == 9) (((id == 9) == process()) ? r[13] : psp) = x & ~3u;
            if (id == 16) mask = x & 1;
            if (id == 20) {
                bool before = process();
                control = x & 3;
                if (process() != before) swapStack();
            }
        } else if (a != 0xf3bf) stopped = true; // DSB, DMB and ISB are synchronous
    }
    void step() {
        u32 at = r[15], pc = at + 4;
        unsigned op = bus().fetch(at), d = op & 7, m = (op >> 3) & 7, t = (op >> 6) & 7;
        unsigned imm = op & 255, h = (op >> 8) & 7, off = (op >> 6) & 31;
        r[15] = at + 2;
        if (op < 0x1800) {
            r[d] = shift(r[m], op >> 11, off || op < 0x800 ? off : 32);
        } else if (op < 0x2000) {
            u32 y = op & 1024 ? t : r[t];
            r[d] = op & 512 ? sub(r[m], y) : add(r[m], y);
        } else if (op < 0x2800) r[h] = nz(imm);
        else if (op < 0x3000) sub(r[h], imm);
        else if (op < 0x3800) r[h] = add(r[h], imm);
        else if (op < 0x4000) r[h] = sub(r[h], imm);
        else if (op < 0x4400) {
            u32 x = r[d], y = r[m];
            switch (off & 15) {
            case 0: r[d] = nz(x & y); break;
            case 1: r[d] = nz(x ^ y); break;
            case 2: case 3: case 4: r[d] = shift(x, off - 2, y & 255); break;
            case 5: r[d] = add(x, y, c); break;
            case 6: r[d] = add(x, ~y, c); break;
            case 7: r[d] = shift(x, 3, y & 255); break;
            case 8: nz(x & y); break;
            case 9: r[d] = sub(0, y); break;
            case 10: sub(x, y); break;
            case 11: add(x, y); break;
            case 12: r[d] = nz(x | y); break;
            case 13: r[d] = nz(x * y); break;
            case 14: r[d] = nz(x & ~y); break;
            case 15: r[d] = nz(~y); break;
            }
        } else if (op < 0x4800) {
            d |= (op >> 4) & 8;
            m = (op >> 3) & 15;
            u32 x = d == 15 ? pc : r[d], y = m == 15 ? pc : r[m];
            switch (h & 3) {
            case 0: r[d] = (x + y) & (d == 15 ? ~1u : ~0u); break;
            case 1: sub(x, y); break;
            case 2: r[d] = y & (d == 15 ? ~1u : ~0u); break;
            case 3: if (op & 128) r[14] = (at + 2) | 1; branch(y); break;
            }
        } else if (op < 0x5000) r[h] = read((pc & ~3u) + imm*4);
        else if (op < 0x6000) {
            u32 a = r[m] + r[t];
            switch ((op >> 9) & 7) {
            case 0: write(a, r[d]); break;
            case 1: write(a, r[d], 2); break;
            case 2: write(a, r[d], 1); break;
            case 3: r[d] = int8_t(read(a, 1)); break;
            case 4: r[d] = read(a); break;
            case 5: r[d] = read(a, 2); break;
            case 6: r[d] = read(a, 1); break;
            case 7: r[d] = int16_t(read(a, 2)); break;
            }
        } else if (op < 0x9000) {
            unsigned bytes = op < 0x7000 ? 4 : op < 0x8000 ? 1 : 2;
            u32 a = r[m] + off*bytes;
            if (op & 2048) r[d] = read(a, bytes); else write(a, r[d], bytes);
        } else if (op < 0xa000) {
            u32 a = r[13] + imm*4;
            if (op & 2048) r[h] = read(a); else write(a, r[h]);
        } else if (op < 0xb000) r[h] = (op & 2048 ? r[13] : (pc & ~3u)) + imm*4;
        else if (op < 0xb100) r[13] += (imm & 127) * (imm & 128 ? -4 : 4);
        else if ((op & 0xff00) == 0xb200) {
            switch (t & 3) {
            case 0: r[d] = int16_t(r[m]); break;
            case 1: r[d] = int8_t(r[m]); break;
            case 2: r[d] = u16(r[m]); break;
            case 3: r[d] = u8(r[m]); break;
            }
        } else if ((op & 0xf600) == 0xb400) { // PUSH, POP
            if (op & 2048) {
                for (unsigned i = 0; i < 8; ++i) if (imm & (1u << i)) { r[i] = read(r[13]); r[13] += 4; }
                if (op & 256) { u32 a = read(r[13]); r[13] += 4; branch(a); }
            } else {
                if (op & 256) { r[13] -= 4; write(r[13], r[14]); }
                for (int i = 7; i >= 0; --i) if (imm & (1u << i)) { r[13] -= 4; write(r[13], r[i]); }
            }
        } else if ((op & 0xffef) == 0xb662) mask = (op >> 4) & 1;
        else if ((op & 0xff00) == 0xba00) {
            u32 y = r[m];
            if (!(op & 192)) r[d] = __builtin_bswap32(y);
            else if ((op & 192) == 64) r[d] = (y & 0x00ff00ff) << 8 | (y >> 8 & 0x00ff00ff);
            else if ((op & 192) == 192) r[d] = int16_t(__builtin_bswap16(u16(y)));
            else stopped = true;
        } else if ((op & 0xff00) == 0xbf00) sleeping = imm == 0x30; // WFI
        else if (op < 0xc000) stopped = true;
        else if (op < 0xd000) {
            u32 a = r[h];
            for (unsigned i = 0; i < 8; ++i) if (imm & (1u << i)) {
                if (op & 2048) r[i] = read(a); else write(a, r[i]);
                a += 4;
            }
            if (!(op & 2048) || !(imm & (1u << h))) r[h] = a;
        } else if (op < 0xde00) {
            if (condition((op >> 8) & 15)) r[15] = pc + 2 * int8_t(imm);
        } else if (op < 0xdf00) stopped = true;
        else if (op < 0xe000) bus().interrupt(11);
        else if (op < 0xe800) r[15] = pc + (int16_t(op << 5) >> 4);
        else if (op >= 0xf000 && op < 0xf800) {
            r[15] = pc;
            wide(pc, op, bus().fetch(at + 2));
        } else stopped = true;
    }
};
} // namespace samd
