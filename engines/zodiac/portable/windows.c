// SPDX-License-Identifier: GPL-3.0-only
// Palm display and temporary indexed bitmap windows. No ROM font resources.
#include "zodiac.h"

enum { SCREEN = STATE + 128, BITMAP = STATE + 160 };
typedef struct { uint32_t ref, bits; unsigned w, h, density; bool owner; } Bitmap;
static Bitmap images[16];
static uint32_t window = SCREEN, background, foreground, text_color = 255, font, coord = 72;

static Bitmap *bitmap(uint32_t ref) {
    if (ref) for (unsigned i = 0; i < 16; ++i)
        if (images[i].ref == ref) return images + i;
    return NULL;
}

static uint32_t make(unsigned w, unsigned h, unsigned density, uint32_t bits) {
    if (!w || !h || w > 1024 || h > 1024) return 0;
    if (bits) span(bits, w * h);
    for (unsigned i = 0; i < 16; ++i) {
        if (images[i].ref) continue;
        uint32_t ref = reserve(32);
        if (!ref) break;
        uint32_t pixels = bits ? bits : reserve(w * h);
        if (!pixels) {
            release(ref);
            break;
        }
        images[i] = (Bitmap){ref, pixels, w, h, density, !bits};
        return ref;
    }
    return 0;
}

// Original five-column capitals and digits. Each byte encodes one row.
static const uint8_t glyphs[][7] = {
    {14,17,17,31,17,17,17}, {30,17,17,30,17,17,30}, {15,16,16,16,16,16,15},
    {30,17,17,17,17,17,30}, {31,16,16,30,16,16,31}, {31,16,16,30,16,16,16},
    {15,16,16,23,17,17,14}, {17,17,17,31,17,17,17}, {14,4,4,4,4,4,14},
    {7,2,2,2,2,18,12}, {17,18,20,24,20,18,17}, {16,16,16,16,16,16,31},
    {17,27,21,21,17,17,17}, {17,25,25,21,19,19,17}, {14,17,17,17,17,17,14},
    {30,17,17,30,16,16,16}, {14,17,17,17,21,18,13}, {30,17,17,30,20,18,17},
    {15,16,16,14,1,1,30}, {31,4,4,4,4,4,4}, {17,17,17,17,17,17,14},
    {17,17,17,17,17,10,4}, {17,17,17,21,21,27,17}, {17,17,10,4,10,17,17},
    {17,17,10,4,4,4,4}, {31,1,2,4,8,16,31},
    {14,17,19,21,25,17,14}, {4,12,4,4,4,4,14}, {14,17,1,2,4,8,31},
    {30,1,1,14,1,1,30}, {2,6,10,18,31,2,2}, {31,16,16,30,1,1,30},
    {14,16,16,30,17,17,14}, {31,1,2,4,8,8,8}, {14,17,17,14,17,17,14},
    {14,17,17,15,1,1,14}, {0,0,4,0,0,4,0}, {0,0,0,0,0,4,4},
    {0,0,0,0,4,4,8}, {0,0,0,14,0,0,0}, {14,17,1,2,4,0,4},
    {2,4,8,8,8,4,2}, {8,4,2,2,2,4,8}
};

static uint16_t gray(uint8_t index) {
    unsigned n = 255 - index;
    return (n >> 3) * 0x801 + ((n >> 2) << 5);
}

static uint16_t color(uint32_t palm_rgb) {
    return ((palm_rgb >> 11 & 31) << 11) | ((palm_rgb >> 18 & 63) << 5) | (palm_rgb >> 27);
}

// Big-endian monochrome Tbmp resources, including a density-144 v3
// bitmap preceded by a Palm compatibility header.
static uint32_t mono(const uint32_t *a, bool dimensions) {
    uint32_t len = allocation_size(a[0]);
    if (len < 16) return 0x502;
    const uint8_t *p = span(a[0], len);
    if (p[8] == 255 && len >= 40) {
        p += 16;
        len -= 16;
    }
    unsigned w = p[0] * 256 + p[1], h = p[2] * 256 + p[3], pitch = p[4] * 256 + p[5];
    unsigned header = p[9] == 3 ? 24 : 16;
    if (p[8] != 1 || p[6] || !w || !h || pitch < (w + 7) / 8 || len < header ||
        h > (len - header) / pitch) return 0x502;
    unsigned density = p[9] == 3 && p[15] == 144 ? 2 : 1;
    if (dimensions) {
        if (a[1]) write16(a[1], w / density);
        if (a[2]) write16(a[2], h / density);
        return 0;
    }
    int dx = (int16_t)a[1] * (coord == 72 ? 2 : 1), dy = (int16_t)a[2] * (coord == 72 ? 2 : 1);
    unsigned scale = 2 / density;
    uint16_t ink[] = {color(background), color(foreground)};
    for (int y = dy < 0 ? 0 : dy; y < HEIGHT && (unsigned)(y - dy) < h * scale; ++y) {
        const uint8_t *row = p + header + (y - dy) / scale * pitch;
        for (int x = dx < 0 ? 0 : dx; x < WIDTH && (unsigned)(x - dx) < w * scale; ++x) {
            unsigned col = (x - dx) / scale;
            display[y * WIDTH + x] = ink[(row[col / 8] >> (7 - col % 8)) & 1];
        }
    }
    return 0;
}

static void letters(const uint32_t *a) {
    Bitmap *dst = bitmap(window);
    if (!dst && window != SCREEN) fail("Invalid Zodiac text window");
    unsigned len = (uint16_t)a[1];
    const uint8_t *src = span(a[0], len);
    int x = (int16_t)a[2], y = (int16_t)a[3];
    const char *alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.,-?()";
    for (unsigned i = 0; i < len; ++i, x += font ? 7 : 6) {
        unsigned c = src[i];
        if (c == ' ' || !c) continue;
        if (c >= 'a' && c <= 'z') c -= 32;
        const char *pos = strchr(alphabet, c);
        const uint8_t *rows = glyphs[pos ? pos - alphabet : 40];
        for (unsigned j = 0; j < 7; ++j) {
            unsigned py = y + j + 1;
            unsigned row = (rows[j] << 1) | (font ? rows[j] : 0);
            for (unsigned k = 0; k < 6; ++k) {
                unsigned px = x + k;
                if (!(row & (32 >> k))) continue;
                if (dst) {
                    if (px < dst->w && py < dst->h)
                        *(uint8_t *)span(dst->bits + py * dst->w + px, 1) = text_color;
                } else if (px < WIDTH && py < HEIGHT) display[py * WIDTH + px] = gray(text_color);
            }
        }
    }
}

uint32_t palm_window(unsigned id, const uint32_t *a) {
    uint32_t x = a[0], y = a[1], z = a[2], old;
    Bitmap *b = bitmap(x);
    switch (id) {
        case 104: return (uint16_t)y * (font ? 7 : 6);
        case 110: return 10;
        case 112: old = font; font = x; return old;
        case BOOT + 20: { // BmpCreate
            uint32_t ref = z == 8 && !a[3] ? make(x, y, 72, 0) : 0;
            if (a[4]) write16(a[4], ref ? 0 : 0x502);
            return ref;
        }
        case BOOT + 21:
            if (!b) return 0x502;
            if (b->owner) release(b->bits);
            if (window == x) window = SCREEN;
            release(x);
            b->ref = 0;
            return 0;
        case BOOT + 23: return x == BITMAP ? DISPLAY : b ? b->bits : 0;
        case BOOT + 794: return b && z ? make(b->w, b->h, y, z) : 0; // BmpCreateBitmapV3
        case BOOT + 702:
            if (y) write16(y, b ? 0 : 0x502);
            return b ? x : 0;
        case 253: if (window == x) window = SCREEN; return 0;
        case 284: case 285: return SCREEN;
        case 287: return window;
        case 288: old = window; window = x; return old;
        case BOOT + 730: return x == SCREEN ? BITMAP : b ? x : 0;
        case 292: return coord;
        case 293: old = coord; coord = x; return old;
        case 294:
            old = background & 255;
            background = (255 - (x & 255)) * 0x01010100u | (x & 255);
            return old;
        case 295: // Palm RGBColorType is index, red, green and blue.
            old = background;
            if (x) background = read32(x);
            if (y) write32(y, old);
            return 0;
        case 297:
            old = foreground;
            if (x) foreground = read32(x);
            if (y) write32(y, old);
            return 0;
        case 298: old = text_color; text_color = x & 255; return old;
        case 312: return mono(a, true);
        case BOOT + 726: { // WinEraseWindow
            Bitmap *dst = bitmap(window);
            if (dst) memset(span(dst->bits, dst->w * dst->h), background, dst->w * dst->h);
            else if (window == SCREEN) {
                uint16_t fill = color(background);
                for (unsigned i = 0; i < PIXELS; ++i) display[i] = fill;
            } else return 0x502;
            return 0;
        }
        case BOOT + 728: {
            if (window != SCREEN) return 0x502;
            int scale = coord == 72 ? 2 : 1;
            int left = (int16_t)read16(x) * scale, top = (int16_t)read16(x + 2) * scale;
            int right = left + (int16_t)read16(x + 4) * scale;
            int bottom = top + (int16_t)read16(x + 6) * scale;
            for (int j = top < 0 ? 0 : top; j < HEIGHT && j < bottom; ++j)
                for (int i = left < 0 ? 0 : left; i < WIDTH && i < right; ++i)
                    display[j * WIDTH + i] = color(background);
            return 0;
        }
        case BOOT + 710: case 265: letters(a); return 0;
        case BOOT + 708: case 263: {
            if (window != SCREEN) return 0x502;
            if (!b) return mono(a, false);
            int step = b->density == 144 ? 1 : 2;
            int dx = (int16_t)y * 2, dy = (int16_t)z * 2;
            const uint8_t *pixels = span(b->bits, b->w * b->h);
            for (int j = dy < 0 ? 0 : dy; j < HEIGHT && (unsigned)(j - dy) < b->h * step; ++j)
                for (int i = dx < 0 ? 0 : dx; i < WIDTH && (unsigned)(i - dx) < b->w * step; ++i)
                    display[j * WIDTH + i] = gray(pixels[(j - dy) / step * b->w + (i - dx) / step]);
            present();
            return 0;
        }
        default: fail("Unsupported Zodiac window service %u", id);
    }
}
