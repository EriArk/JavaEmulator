// SPDX-License-Identifier: GPL-3.0-only
#include "zodiac.h"

enum { NO_SURFACE = 0x710a, BAD_FORMAT = 0x710b, BAD_SIZE = 0x710d, MAX_SURFACES = 32 };
typedef struct { int x, y, w, h; } Rect;
typedef struct { uint32_t pixels; int w, h; Rect clip; } Surface;
static Surface surfaces[MAX_SURFACES] = {{DISPLAY, WIDTH, HEIGHT, {0, 0, WIDTH, HEIGHT}}};
static bool active;
static uint16_t previous[PIXELS];
static uint32_t frame[PIXELS];

void present(void) {
    static bool started;
    if (!active) return;
    if (started && !memcmp(previous, display, sizeof display)) return;
    if (!started) {
        uint32_t size[] = {WIDTH, HEIGHT};
        packet('R', size, sizeof size);
        started = true;
    }
    for (unsigned i = 0; i < PIXELS; ++i) {
        unsigned r = display[i] >> 11, g = (display[i] >> 5) & 63, b = display[i] & 31;
        frame[i] = 0xff000000 | ((r * 255 / 31) << 16) | ((g * 255 / 63) << 8) | (b * 255 / 31);
    }
    memcpy(previous, display, sizeof display);
    packet('F', frame, sizeof frame);
}

static Rect rect(uint32_t addr) {
    return (Rect){read32(addr), read32(addr + 4), read32(addr + 8), read32(addr + 12)};
}
static int clamp(int64_t value, int limit) { return value < 0 ? 0 : value > limit ? limit : (int)value; }
static Rect clipped(Rect rect, Rect bounds) {
    int x = clamp((int64_t)rect.x - bounds.x, bounds.w);
    int y = clamp((int64_t)rect.y - bounds.y, bounds.h);
    int right = clamp((int64_t)rect.x + rect.w - bounds.x, bounds.w);
    int bottom = clamp((int64_t)rect.y + rect.h - bounds.y, bounds.h);
    return (Rect){x + bounds.x, y + bounds.y, right > x ? right - x : 0, bottom > y ? bottom - y : 0};
}
static uint16_t rgb(uint32_t color) {
    return ((color >> 8) & 0xf800) | ((color >> 5) & 0x7e0) | ((color >> 3) & 31);
}
static Surface *get(uint32_t ref) {
    return ref && ref <= MAX_SURFACES && surfaces[ref - 1].pixels ? surfaces + ref - 1 : NULL;
}

static uint32_t copy(Surface *dst, unsigned id, const uint32_t *a) {
    Surface *src = get(a[2]);
    Rect target = {(int32_t)read32(a[1]), (int32_t)read32(a[1] + 4), 0, 0};
    Rect from;
    uint32_t pixels, palette = 0, kind = 1, pitch;
    int width, height;
    if (id == 376) { // TwGfxDrawBitmap
        uint32_t desc = a[2];
        width = read32(desc + 4);
        height = read32(desc + 8);
        pitch = read32(desc + 12);
        kind = read32(desc + 16);
        pixels = read32(desc + 20);
        palette = read32(desc + 24);
        if (kind != 1 && kind != 2 && (kind != 5 || !palette)) return BAD_FORMAT;
        if (width < 1 || height < 1 || width > 2048 || height > 2048 ||
            pitch < (unsigned)width * (kind == 5 ? 1 : 2) || pitch > 8192) return BAD_SIZE;
        span(pixels, pitch * height);
        if (kind == 5) span(palette, 512);
        from = (Rect){0, 0, width, height};
    } else {
        if (!src) return NO_SURFACE;
        from = rect(a[3]);
        pixels = src->pixels;
        width = src->w;
        height = src->h;
        pitch = 2 * width;
    }
    target.w = from.w;
    target.h = from.h;
    if (id == 388 || id == 580) target = rect(a[1]);
    if (from.w <= 0 || from.h <= 0 || target.w <= 0 || target.h <= 0) return BAD_SIZE;
    Rect visible = clipped(target, dst->clip);
    // Snapshot the source of overlapping blits before the first write.
    uint32_t snapshot = 0;
    if (pixels == dst->pixels && id != 376) {
        snapshot = reserve(pitch * height);
        if (!snapshot) return 0x7103;
        memcpy(span(snapshot, pitch * height), span(pixels, pitch * height), pitch * height);
        pixels = snapshot;
    }
    for (int y = visible.y; y < visible.y + visible.h; ++y) {
        int64_t sy = from.y + ((int64_t)y - target.y) * from.h / target.h;
        if (sy < 0 || sy >= height) continue;
        for (int x = visible.x; x < visible.x + visible.w; ++x) {
            int64_t sx = from.x + ((int64_t)x - target.x) * from.w / target.w;
            if (sx < 0 || sx >= width) continue;
            uint32_t row = pixels + sy * pitch;
            uint16_t value = kind == 5 ? read16(palette + 2 * *(uint8_t *)span(row + sx, 1))
                                       : read16(row + 2 * sx);
            if (kind == 2) value = __builtin_bswap16(value);
            if (id != 384 || value != rgb(a[4])) write16(dst->pixels + 2 * (y * dst->w + x), value);
        }
    }
    if (snapshot) release(snapshot);
    return 0;
}

uint32_t graphics(unsigned id, const uint32_t *a) {
    static uint32_t trigger, area = 1;
    uint32_t x = a[0], y = a[1], z = a[2];
    switch (id) {
        case 277: {
            static const uint32_t attributes[] = {WIDTH, HEIGHT, WIDTH * 2, 16, 0x8000, 108, 3, 108};
            if (x >= 8) return 0x502;
            write32(y, attributes[x]);
            return 0;
        }
        case 278:
            if (x <= 1) {
                if (y) write32(y, WIDTH);
                if (z) write32(z, HEIGHT);
                if (a[3]) write32(a[3], 16);
                if (a[4]) *(uint8_t *)span(a[4], 1) = 1;
            }
            return 0;
        case 279: active = true; return DISPLAY;
        case 280: present(); return 0;
        case 313: return area;
        case 314: area = x; return 0;
        case 315: return trigger;
        case 316: trigger = x; return 0;
        case 317: case 318: return 0;
        case 320: return 2;
        case 321: return x && x != 2 ? 0x502 : 0;
        case 322: case 323: return 0;
        case 350: case 352:
            if (id == 350) write32(x, 1);
            if (y) {
                write32(y + 4, WIDTH);
                write32(y + 8, HEIGHT);
                write32(y + 12, WIDTH * 2);
                write32(y + 16, 1);
                write32(y + 20, (8 << 20) - sizeof display);
                write32(y + 24, 8 << 20);
            }
            return 0;
        case 351:
            for (int i = 1; i < MAX_SURFACES; ++i) {
                if (surfaces[i].pixels) release(surfaces[i].pixels);
                surfaces[i].pixels = 0;
            }
            return 0;
        case 354: case 380: active = true; write32(y, 1); return 0;
        case 355: *(uint8_t *)span(y, 1) = ticks() % 16 < 2; return 0;
        case 356: pump(16 - ticks() % 16); present(); return 0;
        case 357: {
            int w = read32(z + 4), h = read32(z + 8);
            if (w <= 0 || h <= 0 || w > 2048 || h > 2048) return BAD_SIZE;
            if (read32(z + 20) != 1) return BAD_FORMAT;
            for (unsigned i = 1; i < MAX_SURFACES; ++i) {
                if (surfaces[i].pixels) continue;
                uint32_t p = reserve(w * h * 2);
                if (!p) break;
                surfaces[i] = (Surface){p, w, h, {0, 0, w, h}};
                write32(z + 12, 2 * w);
                write32(y, i + 1);
                return 0;
            }
            return 0x7103;
        }
    }
    Surface *s = get(x);
    if (!s) return NO_SURFACE;
    uint32_t bytes = 2 * s->w * s->h;
    switch (id) {
        case 358:
            if (x == 1) return NO_SURFACE;
            release(s->pixels);
            s->pixels = 0;
            return 0;
        case 359:
            s->clip = (Rect){0, 0, s->w, s->h};
            if (y) s->clip = clipped(rect(y), s->clip);
            return 0;
        case 360: memcpy(span(y, sizeof(Rect)), &s->clip, sizeof(Rect)); return 0;
        case 361:
            write32(y + 4, s->w);
            write32(y + 8, s->h);
            write32(y + 12, s->w * 2);
            write32(y + 16, 1);
            write32(y + 20, 1);
            return 0;
        case 362: write32(y, s->pixels); return 0;
        case 363: if (x == 1) present(); return 0;
        case 364: memmove(span(y, bytes), span(s->pixels, bytes), bytes); return 0;
        case 365: memmove(span(s->pixels, bytes), span(y, bytes), bytes); break;
        case 366: return 0;
        case 367: case 376: case 383: case 384: case 388: case 580: {
            uint32_t status = copy(s, id, a);
            if (status) return status;
            break;
        }
        case 374: {
            Rect fill = clipped(rect(y), s->clip);
            for (int j = fill.y; j < fill.y + fill.h; ++j)
                for (int i = fill.x; i < fill.x + fill.w; ++i)
                    write16(s->pixels + 2 * (j * s->w + i), rgb(z));
            break;
        }
        default: fail("Unsupported Zodiac graphics service %u", id);
    }
    return 0;
}
