// SPDX-License-Identifier: GPL-3.0-only
// Legacy AAD and double shifts for DOSBox's normal instruction macros.
// Evaluate the immediate once. A zero count leaves both destination and flags alone.
#pragma once
#define AAD(immediate) do {                                                      \
    const unsigned base = Bit8u(immediate);                                      \
    reg_ax = Bit8u(base * reg_ah + reg_al);                                      \
    reg_flags &= ~(FLAG_OF | FLAG_AF | FLAG_CF | FLAG_PF | FLAG_ZF | FLAG_SF);    \
    reg_flags |= parity_lookup[reg_al] ? FLAG_PF : 0;                             \
    reg_flags |= reg_al == 0 ? FLAG_ZF : (reg_al & FLAG_SF);                      \
    lflags.type = t_UNKNOWN;                                                     \
} while (false)

// For SHLD word, lazy carry uses the upper word and overflow compares the lower
// word against the result. Both must hold the old destination for a one-bit shift.
// For undefined word counts above 16, keep shifting in the source word cyclically.
#define GEOS_SHIFT(dst, src, count, get, put, bits, left, result, kind) do {      \
    const unsigned n = unsigned(count) & 31u;                                    \
    if (n) {                                                                     \
        const Bit64u mask = (Bit64u(1) << bits) - 1;                             \
        const Bit64u from = Bit64u(src) & mask;                                  \
        const Bit64u to = Bit64u(get(dst)) & mask;                               \
        const Bit64u pair = (left) ? (to << bits) | from : (from << bits) | to;   \
        lf_var1d = Bit32u((bits == 32) ? to : pair);                             \
        if (bits == 16 && left && n <= 16) lf_var1w = Bit16u(to);                \
        lf_var2b = Bit8u(n);                                                     \
        Bit64u shifted;                                                         \
        if (left) {                                                              \
            shifted = (pair << n) >> bits;                                       \
            if (n > bits) shifted |= from >> (32u - n);                          \
        } else {                                                                 \
            shifted = pair >> n;                                                 \
            if (n > bits) shifted |= from << (32u - n);                          \
        }                                                                        \
        result = shifted & mask;                                                 \
        put(dst, result);                                                        \
        lflags.type = kind;                                                      \
    }                                                                            \
} while (false)
#define DSHLW(d,s,n,g,p) GEOS_SHIFT(d,s,n,g,p,16,true,lf_resw,t_DSHLw)
#define DSHRW(d,s,n,g,p) GEOS_SHIFT(d,s,n,g,p,16,false,lf_resw,t_DSHRw)
#define DSHLD(d,s,n,g,p) GEOS_SHIFT(d,s,n,g,p,32,true,lf_resd,t_DSHLd)
#define DSHRD(d,s,n,g,p) GEOS_SHIFT(d,s,n,g,p,32,false,lf_resd,t_DSHRd)
