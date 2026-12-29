// SPDX-License-Identifier: GPL-3.0-only
// DAC components range from zero to 63. Compute each value from the index.
#pragma once
namespace {
struct GeosDac {
    enum Kind { text, mono, monoBright, ega, rgb, extended, indexed } kind;
    struct Colour {
        unsigned r, g, b;
        unsigned operator[](unsigned c) const { return c == 0 ? r : (c == 1 ? g : b); }
    };
    static Colour rgbi(unsigned i) {
        unsigned bias = (i & 8) ? 21 : 0;
        return {bias + ((i & 4) ? 42u : 0u),
                bias + (i == 6 ? 21u : ((i & 2) ? 42u : 0u)),
                bias + ((i & 1) ? 42u : 0u)};
    }
    Colour operator[](unsigned i) const {
        if (kind == mono || kind == monoBright) {
            unsigned value = (i & 8) ? ((i & 16) ? 63 : 42) : ((i & 16) && kind == monoBright ? 42 : 0);
            return {value, value, value};
        }
        if (kind == text)
            return {42 * (i >> 2 & 1) + 21 * (i >> 5 & 1),
                    42 * (i >> 1 & 1) + 21 * (i >> 4 & 1),
                    42 * (i & 1) + 21 * (i >> 3 & 1)};
        if (kind == ega || kind == extended)
            return rgbi((i & 7) | ((i & 16) >> 1));
        if (i < 16) return rgbi(i);
        if (i < 32) {
            unsigned value = ((i - 16) * 63 + 7) / 15;
            return {value, value, value};
        }
        // Nine colour wheels with 24 steps each for optional indexed modes.
        unsigned ring = (i - 32) / 24, phase = (i - 32) % 24;
        unsigned peak = 63u >> (ring / 3), floor = peak * (ring % 3) / 3;
        auto level = [=](unsigned offset) {
            unsigned p = (phase + offset) % 24;
            unsigned scale = p < 4 ? p : (p < 12 ? 4 : (p < 16 ? 16 - p : 0));
            return floor + (peak - floor) * scale / 4;
        };
        return {level(0), level(16), level(8)};
    }
};
constexpr GeosDac text_palette{GeosDac::text}, mtext_palette{GeosDac::mono},
    mtext_s3_palette{GeosDac::monoBright}, ega_palette{GeosDac::ega}, cga_palette{GeosDac::rgb},
    cga_palette_2{GeosDac::extended}, vga_palette{GeosDac::indexed};
}
void GeosRecordMode(Bitu, const Bit8u *, Bit8u, const Bit8u *, const Bit8u *);
