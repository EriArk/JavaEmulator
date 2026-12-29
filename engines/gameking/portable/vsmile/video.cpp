// SPDX-License-Identifier: GPL-3.0-only
// SPG2xx scanline renderer. See NOTICE.txt for register references.
#include "spg.h"
#include <algorithm>

namespace pocket::spg {
namespace {
int signed9(unsigned value) { return int((value & 511) ^ 256) - 256; }
unsigned tileWidth(unsigned attr) { return 8u << ((attr >> 4) & 3); }
unsigned tileHeight(unsigned attr) { return 8u << ((attr >> 6) & 3); }
unsigned depth(unsigned attr) { return ((attr >> 12) & 3); }

uint16_t blend(uint16_t back, uint16_t front, unsigned alpha) {
    uint16_t color = 0;
    for (unsigned bit = 0; bit <= 10; bit += 5) {
        const unsigned a = ((front >> bit) & 31) * alpha;
        const unsigned b = ((back >> bit) & 31) * (4 - alpha);
        color |= ((a >> 2) + (b >> 2)) << bit;
    }
    return color;
}

uint32_t expand(unsigned v) { return (v << 3) | (v >> 2); }

struct Scanline {
    const Machine &machine;
    const uint16_t *m;
    uint16_t colors[width];

    // Packed pixels run MSB first inside each byte, low byte first in
    // memory. A 6-bit pixel may span two adjacent 16-bit words.
    unsigned packed(unsigned addr, unsigned index, unsigned bits) const {
        const unsigned bit = index * bits;
        const unsigned first = addr + (bit >> 4);
        const unsigned offset = bit & 15;
        const unsigned a = machine.peek(first);
        unsigned stream = ((a & 255) << 24) | ((a >> 8) << 16);
        if (offset + bits > 16) {
            const unsigned b = machine.peek(first + 1);
            stream |= ((b & 255) << 8) | (b >> 8);
        }
        return (stream >> (32 - bits - offset)) & ((1u << bits) - 1);
    }

    void span(int start, int length, unsigned base, unsigned attr, bool direct) {
        const unsigned bits = (1 + (attr & 3)) * 2;
        unsigned palette = (attr >> 4) & 0xf0;
        if (bits == 6) palette &= 0xc0;
        if (bits == 8) palette = 0;
        const int end = std::min(start + length, int(width));
        for (int x = std::max(0, start); x < end; ++x) {
            const unsigned index = attr & 4 ? start + length - 1 - x : x - start;
            uint16_t color = direct ? machine.peek(base + index)
                                    : m[0x2b00 + palette + packed(base, index, bits)];
            if (color & 0x8000) continue;
            if ((attr & 0x4000) && !(colors[x] & 0x8000))
                color = blend(colors[x], color, (m[0x282a] & 3) + 1);
            colors[x] = color;
        }
    }

    void tile(int x, unsigned y, unsigned segment, unsigned number, unsigned attr) {
        const unsigned h = tileHeight(attr), w = tileWidth(attr);
        const unsigned row = (attr & 8) ? h - 1 - y : y;
        const unsigned stride = w * ((attr & 3) + 1) / 8;
        span(x, w, (segment << 6) + (number * h + row) * stride, attr, false);
    }

    void background(unsigned page) {
        const auto *bg = m + 0x2810 + 6 * page;
        const unsigned ctl = bg[3];
        unsigned attr = (bg[2] & 0x3fff) | ((ctl & 256) << 6);
        int y = machine.line;
        if (ctl & 64) {
            const int scale = m[0x281c] & 511;
            const int offset = int((m[0x281d] & 8191) ^ 4096) - 4096;
            y = y * scale / 32 + offset + 128 - scale * 4;
            if (y < 0 || y >= int(height)) return;
        }
        const unsigned sy = (y + bg[1]) & 255;
        const int scroll = (bg[0] + ((ctl & 16) ? m[0x2900 + sy] : 0)) & 511;
        const unsigned map = bg[4] & 0x3fff, attributes = bg[5] & 0x3fff;
        if (ctl & 1) {
            const unsigned high = machine.peek(attributes + sy / 2) >> (8 * (sy & 1));
            const unsigned addr = machine.peek(map + sy) | ((high & 63) << 16);
            for (int x = -scroll; x < int(width); x += 512)
                span(x, 512, addr, attr & ~4u, ctl & 128);
            return;
        }
        const int w = tileWidth(attr), h = tileHeight(attr);
        for (int x = -(scroll % w); x < int(width); x += w) {
            const unsigned offset = (ctl & 4) ? 0 : (sy / h) * (512 / w) + ((x + scroll) & 511) / w;
            const uint16_t number = machine.peek(map + offset);
            if (!number) continue;
            if (!(ctl & 2)) {
                const unsigned local = machine.peek(attributes + offset / 2) >> ((offset & 1) * 8);
                attr = (attr & ~0x4f0cu) | ((local & 15) << 8) |
                       ((local & 48) >> 2) | ((local & 64) << 8);
            }
            tile(x, sy % h, m[0x2820 + page], number, attr);
        }
    }

    void sprites(unsigned layer) {
        for (unsigned pass = 0; pass < 2; ++pass) {
            for (auto *sprite = m + 0x2c00; sprite < m + 0x3000; sprite += 4) {
                const unsigned attr = sprite[3];
                if (!sprite[0] || depth(attr) != layer || ((attr >> 14) & 1) != pass) continue;
                const int w = tileWidth(attr), h = tileHeight(attr);
                const int x = 160 + signed9(sprite[1]) - w / 2;
                const int y = int(machine.line) - (128 - signed9(sprite[2]) - h / 2);
                if (y >= 0 && y < h && x < int(width) && x + w > 0)
                    tile(x, y, m[0x2822], sprite[0], attr);
            }
        }
    }
};
} // namespace

void Machine::draw(uint32_t *row) const {
    Scanline raster{*this, s.m, {}};
    std::fill_n(raster.colors, width, uint16_t(0x8000));
    for (unsigned layer = 0; layer < 4; ++layer) {
        for (unsigned page = 0; page < 2; ++page) {
            const auto *bg = s.m + 0x2810 + page * 6;
            if ((bg[3] & 8) && depth(bg[2]) == layer) raster.background(page);
        }
        if (s.m[0x2842] & 1) raster.sprites(layer);
    }
    for (unsigned x = 0; x < width; ++x) {
        const unsigned color = raster.colors[x];
        row[x] = (expand((color >> 10) & 31) << 16) | (expand((color >> 5) & 31) << 8) |
                 expand(color & 31);
    }
}
} // namespace pocket::spg
