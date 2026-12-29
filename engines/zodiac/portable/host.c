// SPDX-License-Identifier: GPL-3.0-only
// NativeHandheldProcess uses little-endian 12-byte commands and framed replies.
#include "zodiac.h"
#include <errno.h>
#include <poll.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>

static uint32_t buttons, mask = UINT32_MAX;
static int16_t stick_x, stick_y, pen_x, pen_y;
static bool pen, paused;
static uint32_t pause_start, paused_ms, handler;
static uint8_t queue[64][28];
static unsigned head, count;

static uint32_t clock_ms(void) {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (uint32_t)((uint64_t)now.tv_sec * 1000 + now.tv_nsec / 1000000);
}

uint32_t ticks(void) {
    static uint32_t epoch;
    uint32_t now = paused ? pause_start : clock_ms();
    if (!epoch) epoch = now;
    return now - epoch - paused_ms + 60000;
}

static uint8_t *push(uint16_t type) {
    if (count == 64) {
        head = (head + 1) % 64;
        --count;
    }
    uint8_t *e = queue[(head + count++) % 64];
    memset(e, 0, 28);
    memcpy(e, &type, 2);
    return e;
}
static void key(uint32_t bit, bool down) {
    if (!!(buttons & bit) == down) return;
    if (down) buttons |= bit;
    else buttons &= ~bit;
    if (!(mask & bit) || (bit & (bit - 1))) return;
    static const uint16_t chars[] = {0x131, 0x132, 0x133, 0x134, 0x135, 0x136,
        0, 0, 0x108, 0, 0, 0x1b04, 0x1b05, 0x1b06, 0x1b07, 0x1b08, 0x1b09};
    if (bit < 0x8000) return;
    uint16_t c = chars[__builtin_ctz(bit) - 15];
    if (!c) return;
    uint8_t *e = push(down ? 4 : 0x4000);
    memcpy(e + 8, &c, 2);
    e[12] = 8;
}
static void touch(int x, int y) {
    bool active = x >= 0 && y >= 0 && x < WIDTH && y < HEIGHT;
    if (!active && !pen) return;
    if (active) {
        pen_x = x;
        pen_y = y;
    }
    uint8_t *e = push(active ? (pen ? 3 : 1) : 2);
    e[2] = pen = active;
    memcpy(e + 4, &pen_x, 2);
    memcpy(e + 6, &pen_y, 2);
}

static void command(const int32_t *c) {
    if (c[0] == 'S') {
        const char *message = slot_busy() ? "ScummVM is saving. Resume the game and wait for it to finish." :
                              flush_storage() ? "" : "Cannot save Zodiac card";
        packet('s', message, strlen(message));
    } else if (c[0] == 'P') {
        if (c[1] && !paused) {
            pause_start = clock_ms();
            paused = true;
            count = 0;
            for (uint32_t bit = 1; bit; bit <<= 1) key(bit, false);
            stick_x = stick_y = 0;
            touch(-1, 0);
            if (!flush_storage()) fail("Cannot save Zodiac card");
            packet('P', NULL, 0);
        } else if (!c[1] && paused) {
            paused_ms += clock_ms() - pause_start;
            paused = false;
        }
    } else if (!paused) {
        if (c[0] == 'K') key(c[1], c[2] != 0);
        if (c[0] == 'T') touch(c[1], c[2]);
        if (c[0] == 'J') {
            stick_x = c[1];
            stick_y = c[2];
        }
    }
}

void pump(int timeout) {
    static int32_t input[3];
    static size_t received;
    static int fd = STDIN_FILENO;
    struct pollfd p = {fd, POLLIN, 0};
    while (poll(&p, 1, paused ? -1 : timeout) > 0) {
        if (p.revents & (POLLERR | POLLNVAL)) exit(0);
        ssize_t n = read(fd, (uint8_t *)input + received, sizeof input - received);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) {
            if (paused || (p.revents & POLLHUP)) exit(0);
            fd = -1; // CLI with stdin redirected from /dev/null
            break;
        }
        received += n;
        if (received == sizeof input) {
            received = 0;
            command(input);
        }
        timeout = 0;
    }
    callbacks();
    static uint32_t last;
    if (ticks() - last >= 16) {
        last = ticks();
        present();
    }
}

static void event(uint32_t address, int32_t timeout) {
    uint32_t start = ticks();
    pump(0);
    while (!count && (timeout < 0 || ticks() - start < (uint32_t)timeout)) pump(1);
    uint8_t *dst = span(address, 28);
    if (!count) {
        memset(dst, 0, 28);
        dst[2] = pen;
    } else {
        memcpy(dst, queue[head], 28);
        head = (head + 1) % 64;
        --count;
    }
}

static uint32_t field(uint32_t tag, unsigned serial) {
    if (tag >= 274 && tag <= 277) return (buttons >> (28 + tag - 274)) & 1;
    if (tag >= 284 && tag <= 288) return (buttons >> (16 + tag - 284)) & 1;
    switch (tag) {
        case 256: return pen ? pen_x : 0;
        case 257: return pen ? pen_y : 0;
        case 258: return pen ? 32767 : 0;
        case 259: return stick_x ? stick_x : buttons & 0x40000 ? -32767 : buttons & 0x80000 ? 32767 : 0;
        case 260: return stick_y ? stick_y : buttons & 0x10000 ? -32767 : buttons & 0x20000 ? 32767 : 0;
        case 261: return buttons;
        case 270: return !!(buttons & 0x800000);
        case 273: return !!(buttons & 0x8000);
        case 282: return !!(buttons & 0x4000000);
        case 283: return !!(buttons & 0x8000000);
        case 294: return ticks();
        case 295: return serial;
        default: return 0;
    }
}

uint32_t controls(unsigned id, const uint32_t *a) {
    static uint32_t format[32], bytes, serial;
    uint32_t x = a[0], y = a[1], z = a[2];
    switch (id) {
        case 65: case 553: {
            uint16_t type = read16(x);
            if (id == 553)
                for (unsigned i = 0; i < count; ++i) {
                    uint8_t *e = queue[(head + i) % 64];
                    if (memcmp(e, &type, 2)) continue;
                    if (z) memcpy(e, span(x, 28), 28);
                    return 0;
                }
            memcpy(push(type), span(x, 28), 28);
            return 0;
        }
        case 67: pump(0); return count != 0;
        case 68: event(x, y); return 0;
        case 69: case 554:
            pump(0);
            if (id == 554) ++a;
            if (a[0]) write16(a[0], pen_x);
            if (a[1]) write16(a[1], pen_y);
            if (a[2]) *(uint8_t *)span(a[2], 1) = pen;
            return 0;
        case 70: case 71: return 0; // No auto-off timer.
        case 117: return handler ? invoke(handler, x, 0, 0, 0) & 255 : 0;
        case 125: pump(0); return buttons;
        case 126: { uint32_t old = mask; mask = x; return old; }
        case 156:
            if (read16(x) == 4 && read16(x + 8) == 0x108) {
                push(22);
                return 1;
            }
            return 0;
        case 324: bytes = serial = 0; write32(x, 1); return 0;
        case 325: case 326: case 327: return 0;
        case 328: write32(y, 10); return 0;
        case 330: write32(y, 0); return 0;
        case 332:
            if (!z) return 0x502;
            if (y && read32(z) >= bytes) memcpy(span(y, bytes), format, bytes);
            write32(z, bytes);
            return 0;
        case 333:
            if (z > sizeof format || (z & 3)) return 0x502;
            if (z) memcpy(format, span(y, z), z);
            bytes = z;
            return 0;
        case 334: case 335: return 11;
        case 336:
            pump(0);
            if (z < bytes) return 0x502;
            serial++;
            for (unsigned i = 0; i < bytes / 4; ++i) write32(y + 4 * i, field(format[i], serial));
            return 0;
        case 377:
            handler = x;
            push(23);
            push(24);
            push(5);
            return 0;
        case 378: handler = 0; return 0;
        case 379: case 467: {
            uint32_t ev = id == 379 ? x : STATE + 512;
            do {
                event(ev, id == 379 ? y : x ? read32(x) : UINT32_MAX);
                uint32_t next[9] = {ev};
                if (controls(156, next) || controls(117, next)) {
                    if (id == 379) write16(ev, 0);
                }
            } while (id == 467 && read16(ev) != 22);
            return 0;
        }
        default: fail("Unsupported Zodiac input service %u", id);
    }
}
