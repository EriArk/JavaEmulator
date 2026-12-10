/* SPDX-License-Identifier: GPL-3.0-only
 * Cartridge-facing LCD services of the built-in Gamate BIOS. Coordinates and
 * table pointers belong to the guest. Read image bytes through its bank map.
 */
#include "font8x8_basic.h"

static uint16_t zp_pointer(unsigned slot) {
    return m.ram[slot] | ((uint16_t)m.ram[slot + 1] << 8);
}

static unsigned lcd_offset(unsigned x, unsigned y) {
    return ((y & 255) << 5) | ((x & 255) >> 3);
}

static void set_pixel(unsigned x, unsigned y, unsigned color) {
    unsigned addr = lcd_offset(x, y), mask = 0x80u >> (x & 7);
    for (unsigned plane = 0; plane < 2; ++plane) {
        uint8_t *byte = &m.planes[plane][addr];
        if (color & (1u << plane)) *byte |= mask;
        else *byte &= ~mask;
    }
}

static void put_tile(unsigned column, unsigned row, unsigned tile) {
    for (unsigned plane = 0; plane < 2; ++plane) {
        uint16_t source = zp_pointer(6 + 2 * plane) + tile * 8;
        for (unsigned i = 0; i < 8; ++i)
            m.planes[plane][lcd_offset(column * 8, row * 8 + i)] = read_bus(source + i);
    }
}

/* The hidden 32 x 25 tile backing store occupies rows 230..254 of plane zero. */
static void background_map(bool packed, bool render) {
    unsigned pos = 0;
    uint16_t source = zp_pointer(0);
    if (!render) memset(&m.planes[0][230 * 32], 0, 25 * 32);
    while (pos < 65536) {
        unsigned row = read_bus(source + pos++);
        if (row >= 25) break;
        unsigned x = 0;
        while (pos < 65536) {
            unsigned tile = read_bus(source + pos++);
            if (tile == 255) break;
            unsigned count = packed ? read_bus(source + pos++) : 1;
            while (count-- && x < 32) {
                if (render) put_tile(x, row, tile);
                else m.planes[0][(230 + row) * 32 + x] = tile;
                ++x;
            }
        }
    }
    m.lcd = render ? 0x40 : 0;
}

static void bitmap(void) {
    for (unsigned plane = 0; plane < 2; ++plane) {
        uint16_t source = zp_pointer(plane * 2);
        for (unsigned col = 0; col < m.ram[0x1c] / 8; ++col) {
            for (unsigned line = 0; line < m.ram[0x1d]; ++line)
                m.planes[plane][lcd_offset(m.cpu.X + col * 8, m.cpu.Y + line)] = read_bus(source++);
        }
    }
    m.ram[0] = m.ram[2];
    m.ram[1] = m.ram[3];
    m.lcd = 0x40;
}

static void glyph(unsigned x, unsigned y, unsigned ch, unsigned plane) {
    for (unsigned line = 0; line < 8; ++line) {
        static const uint8_t copyright_symbol[8] = {0x3c, 0x42, 0x99, 0x85, 0x85, 0x99, 0x42, 0x3c};
        uint8_t bits = ch == 0xa9 ? copyright_symbol[line] : ch < 128 ? font8x8_basic[ch][line] : 0;
        uint8_t reversed = 0;
        for (unsigned i = 0; i < 8; ++i) reversed = (reversed << 1) | ((bits >> i) & 1);
        m.planes[plane][lcd_offset(x, y + line)] = reversed;
    }
}

static void repaint_sprites(void) {
    for (unsigned slot = 0x21; slot < 0xa1; slot += 8) {
        if (m.ram[slot + 7] == 255) continue;
        unsigned x = m.ram[slot + 5] / 8, y = m.ram[slot + 6] / 8;
        unsigned cells = slot < 0x61 ? 3 : 2;
        for (unsigned dx = 0; dx < cells; ++dx) {
            for (unsigned dy = 0; dy < cells && y + dy < 25; ++dy) {
                unsigned col = (x + dx) & 31, row = y + dy;
                put_tile(col, row, m.planes[0][(230 + row) * 32 + col]);
            }
        }
    }
    for (unsigned slot = 0x21; slot < 0xa1; slot += 8) {
        unsigned tile = m.ram[slot + 2], side = slot < 0x61 ? 16 : 8;
        if (tile == 255) continue;
        for (unsigned x = 0; x < side; ++x) {
            for (unsigned y = 0; y < side; ++y) {
                unsigned offset = (tile * 8) + (x / 8) * side + y;
                unsigned mask = 0x80 >> (x & 7);
                unsigned color = (read_bus(zp_pointer(6) + offset) & mask ? 1 : 0)
                               | (read_bus(zp_pointer(8) + offset) & mask ? 2 : 0);
                if (color) set_pixel(m.ram[slot] + x, m.ram[slot + 1] + y, color);
            }
        }
    }
    m.lcd = 0x40;
}

/* Only the explicit RTS slots in cartridge.s enter this dispatcher. */
static void cartridge_service(unsigned address) {
    switch (address) {
    case 0x000: {
        static const uint8_t copyright[] = {0xa9, 'B', 'I', 'T'};
        for (unsigned i = 0; i < sizeof(copyright); ++i)
            for (unsigned plane = 0; plane < 2; ++plane)
                glyph(64 + 8 * i, 140, copyright[i], plane);
        break;
    }
    case 0x00c:
        for (unsigned plane = 0; plane < 2; ++plane) memset(m.planes[plane], 0, 200 * 32);
        m.lcd = 0x40;
        break;
    case 0x00f:
        m.ram[0xa8] = 0;
        memset(&m.planes[0][230 * 32], 0, 25 * 32);
        break;
    case 0x012: {
        uint16_t text = zp_pointer(0);
        unsigned length = read_bus(text);
        for (unsigned i = 0; i < length; ++i)
            glyph(m.cpu.X + i * 8, m.cpu.Y, read_bus(text + 1 + i), 1);
        m.lcd = 0x40;
        break;
    }
    case 0x015: bitmap(); break;
    case 0x018: background_map(true, true); break;
    case 0x01b: background_map(true, false); break;
    case 0x021: background_map(false, false); break;
    case 0x024:
        for (unsigned i = 0x23; i < 0xa1; i += 8) m.ram[i] = m.ram[i + 5] = 255;
        break;
    case 0x027: repaint_sprites(); break;
    case 0x02a:
        for (unsigned col = 0; col < m.ram[0x1c] / 8; ++col)
            for (unsigned line = 0; line < m.ram[0x1d]; ++line)
                m.planes[0][lcd_offset(m.cpu.X + 8 * col, m.cpu.Y + line)] = m.cpu.A;
        m.ram[0xa8] = 0;
        m.lcd = 0x40;
        break;
    case 0x033: {
        uint8_t bcd[] = {m.cpu.A, m.cpu.X, m.cpu.Y};
        bool leading = true;
        m.ram[0xa1] = 6;
        for (unsigned i = 0; i < 6; ++i) {
            unsigned digit = (bcd[i / 2] >> ((i & 1) ? 0 : 4)) & 15;
            if (digit || i == 5) leading = false;
            m.ram[0xa2 + i] = leading ? ' ' : '0' + digit;
        }
        break;
    }
    }
}
