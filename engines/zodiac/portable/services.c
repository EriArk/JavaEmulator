// SPDX-License-Identifier: GPL-3.0-only
// Sparse TwGlue implementation. Slot numbers are byte offsets divided by four.
#include "zodiac.h"
#include "arm.h"
#include <time.h>

static struct Feature { uint32_t owner, number, value; } features[64];
static unsigned feature_count;

static struct Feature *find(uint32_t owner, uint16_t number) {
    for (unsigned i = 0; i < feature_count; ++i)
        if (features[i].owner == owner && features[i].number == number) return features + i;
    return NULL;
}
static void put(uint32_t owner, uint16_t number, uint32_t value) {
    struct Feature *f = find(owner, number);
    if (!f) {
        if (feature_count >= 64) fail("Too many Zodiac features");
        f = &features[feature_count++];
    }
    *f = (struct Feature){owner, number, value};
}

const char *string_at(uint32_t address) {
    if (address - RAM >= RAM_SIZE) fail("Invalid Zodiac string address");
    unsigned limit = STACK - address;
    if (limit > 65536) limit = 65536;
    const char *s = span(address, limit);
    if (!memchr(s, 0, limit)) fail("Unterminated Zodiac string");
    return s;
}

static uint32_t duplicate(const char *s) {
    size_t n = strlen(s) + 1;
    uint32_t p = reserve(n);
    if (p) memcpy(span(p, n), s, n);
    return p;
}

void init_services(const char *argument) {
    put(0x54707776, 0, 0x0205); // Tpwv API
    put(0x54707776, 1, GLUE);
    put(0x70737973, 1, 0x05273002); // psys version
    put(0x70737973, 20, 0x54707776);
    put(0x70737973, 21, 0x52646f67);
    put(0x7666736d, 0, 200); // vfsm
    if (scumm) {
        // ScummVM 0.11.1 normally receives these features from its Palm
        // frontend. An optional Zarg resource names a local INI section.
        // It cannot pass options or paths to the guest.
        uint32_t target = resource(0x5a617267, 1);
        if (target && !argument) {
            uint32_t data = read32(target), size = allocation_size(data);
            if (size < 2 || size > 32) fail("Invalid ScummVM target");
            const char *name = span(data, size);
            if (name[size - 1] || strspn(name, "abcdefghijklmnopqrstuvwxyz0123456789_") != size - 1)
                fail("Invalid ScummVM target");
            argument = name;
        }
        uint32_t args = reserve(12), vars = reserve(68);
        if (!args || !vars) fail("Cannot allocate ScummVM launcher data");
        uint32_t program = duplicate("-");
        uint32_t option = duplicate(argument ? argument : "--themepath=/PALM/Programs/ScummVM/Themes");
        if (!program || !option) fail("Cannot allocate ScummVM arguments");
        write32(args, program);
        write32(args + 4, option);
        write32(vars, 6);
        write32(vars + 4, 12);
        write32(vars + 8, 32 << 10); // startupMemory in KiB
        write32(vars + 16, 0x11fb); // Zodiac, native display, Palm audio
        write32(vars + 20, WIDTH * 2);
        write16(vars + 32, 2);
        write16(vars + 40, WIDTH);
        write16(vars + 42, HEIGHT);
        write16(vars + 44, WIDTH);
        write16(vars + 46, HEIGHT);
        *(uint8_t *)span(vars + 59, 1) = 1; // stylus click
        *(uint8_t *)span(vars + 62, 1) = 50; // frontend PCM volume, percent
        *(uint8_t *)span(vars + 63, 1) = 3;  // read FM quality from the INI
        put(SCVM, 1300, args);
        put(SCVM, 1301, 2);
        put(SCVM, 1302, vars);
        put(SCVM, 1303, 256 << 10);
    }
}

static uint32_t resized(uint32_t address, uint32_t size) {
    uint32_t old = allocation_size(address), p = reserve(size);
    if (p && old) {
        uint32_t n = old < size ? old : size;
        memcpy(span(p, n), span(address, n), n);
        release(address);
    }
    return p;
}

// Timers and the sound mixer run on the emulation thread at safe points.
static struct Timer { uint32_t callback, user, due; bool armed; } timers[16];
static struct Lock { uint32_t initial, count; bool used; } locks[32];

void callbacks(void) {
    static bool running;
    if (running) return;
    for (unsigned i = 0; i < 32; ++i)
        if (locks[i].used && locks[i].count < locks[i].initial) return;
    running = true;
    for (unsigned i = 0; i < 16; ++i) {
        struct Timer *t = timers + i;
        if (t->armed && (int32_t)(ticks() - t->due) >= 0) {
            t->armed = false;
            invoke(t->callback, t->user, 0, 0, 0);
        }
    }
    mix();
    running = false;
}

static uint32_t sync_call(unsigned id, const uint32_t *a) {
    unsigned i = a[0] - 1;
    if (id >= DAL + 169) {
        if (id == DAL + 169) {
            for (i = 0; i < 16 && timers[i].callback; ++i) {}
            if (i == 16 || !a[2]) return 0x502;
            timers[i] = (struct Timer){a[2], a[3], 0, false};
            write32(a[0], i + 1);
        } else if (i >= 16 || !timers[i].callback) return 0x502;
        else if (id == DAL + 170) timers[i] = (struct Timer){0};
        else {
            timers[i].due = ticks() + a[1];
            timers[i].armed = true;
        }
        return 0;
    }
    bool mutex = id >= DAL;
    unsigned op = id - (mutex ? DAL + 146 : 468);
    if (op == 0) {
        for (i = 0; i < 32 && locks[i].used; ++i) {}
        if (i == 32) return 0x502;
        uint32_t count = mutex ? 1 : a[1];
        locks[i] = (struct Lock){count, count, true};
        write32(a[0], i + 1);
    } else if (i >= 32 || !locks[i].used) return 0x502;
    else if (op == 1) locks[i].used = false;
    else if (op == 2) {
        if (!locks[i].count) return 11;
        --locks[i].count;
    } else ++locks[i].count;
    return 0;
}

uint32_t dispatch(unsigned id, const uint32_t *a) {
    static unsigned polls;
    if (!(++polls % 512)) pump(0);
    uint32_t x = a[0], y = a[1], z = a[2];
    // Alternate calls observed in the native ScummVM library stubs.
    switch (id) {
        case BOOT + 20: case BOOT + 21: case BOOT + 23: case BOOT + 702:
        case BOOT + 708: case BOOT + 710: case BOOT + 726: case BOOT + 728:
        case BOOT + 730: case BOOT + 794:
        case 104: case 110: case 112: case 253: case 263: case 265:
        case 284: case 285: case 287: case 288: case 292: case 293:
        case 294: case 295: case 297: case 298: case 312:
            return palm_window(id, a);
        case BOOT + 302: id = 136; break;
        case BOOT + 342: id = 128; break;
        case BOOT + 353: id = 137; break;
        case BOOT + 359: id = 139; break;
        case BOOT + 361: return 0; // MemPtrUnlock, allocations stay pinned
        case BOOT + 364: id = 129; break;
        case BOOT + 382: id = 141; break;
        case BOOT + 503: // SysBatteryInfoV20, polled every 15 seconds by ScummVM.
            // Virtual external power. Only the observed read is supported.
            if (x || a[3] || a[4]) fail("Unsupported Zodiac battery request");
            if (y) write16(y, 350);
            if (z) write16(z, 330);
            if (a[5]) *(uint8_t *)span(a[5], 1) = 1;
            return 400;
        case BOOT + 518: id = 553; break;
        case BOOT + 582: id = 466; break;
        case BOOT + 585: id = 163; break;
        case BOOT + 586: id = 164; break;
        case BOOT + 587: id = 465; break;
        case BOOT + 661: id = 217; break;
        case BOOT + 662: id = 218; break;
        case BOOT + 666: id = 219; break;
        case BOOT + 670: id = 223; break;
        case BOOT + 671: id = 224; break;
        case BOOT + 675: id = 228; break;
        case BOOT + 678: id = 231; break;
        case BOOT + 680: id = 233; break;
        case BOOT + 691: id = 241; break;
    }
    switch (id) {
        case 1: // DbgMessage
            if (trace) fprintf(stderr, "%.200s\n", string_at(x));
            return 0;
        case 19: case 25: return resource(x, y);
        case 46: return 0; // Resources stay loaded with the PRC.
        case 119: {
            struct Feature *f = find(x, y);
            if (!f) return 0x0c02;
            if (z) write32(z, f->value);
            return 0;
        }
        case 123: put(x, y, z); return 0;
        case 124: {
            struct Feature *f = find(x, y);
            if (!f) return 0x0c02;
            *f = features[--feature_count];
            return 0;
        }
        case 127: return z ? (uint32_t)memcmp(span(x, z), span(y, z), z) : 0;
        case 128:
            if (z) memmove(span(x, z), span(y, z), z);
            return 0;
        case 129:
            if (y) memset(span(x, y), z, y);
            return 0;
        case 130:
            if (x) release(read32(x));
            release(x);
            return 0;
        case 131: return x ? read32(x) : 0;
        case 132: {
            uint32_t p = reserve(x), h = p ? reserve(4) : 0;
            if (!h) release(p);
            else write32(h, p);
            return h;
        }
        case 133: {
            uint32_t p = resized(read32(x), y);
            if (!p) return 0x102;
            write32(x, p);
            return 0;
        }
        case 134: return x ? allocation_size(read32(x)) : 0;
        case 135: return 0; // Handles are pinned.
        case 136: case 518: release(x); return 0;
        case 137: case 515: return reserve(x);
        case 139: return allocation_size(x);
        case 141: return 0; // system defaults
        case 161:
            while (x) {
                unsigned ms = x > 16 ? 16 : x;
                pump(ms);
                x -= ms;
            }
            return 0;
        case 163: return (uint32_t)time(NULL) + 2082844800u;
        case 164: return ticks();
        case 165: {
            const char *s = string_at(y);
            size_t n = strlen(s) + 1;
            memmove(span(x, n), s, n);
            return x;
        }
        case 169: return strlen(string_at(x));
        case 170: case 171: return strcmp(string_at(x), string_at(y));
        case 184: {
            const char *format = string_at(y);
            const char *mark = strchr(format, '%');
            if (!mark || strncmp(mark, "%ld", 3) || strchr(mark + 3, '%'))
                fail("Unsupported Zodiac number format");
            char result[256];
            int n = snprintf(result, sizeof result, "%.*s%d%s", (int)(mark - format), format,
                             (int32_t)z, mark + 3);
            if (n < 0 || n >= (int)sizeof result) fail("Zodiac formatted string is too long");
            memcpy(span(x, n + 1), result, n + 1);
            return n;
        }
        case 464: {
            uint64_t us = (uint64_t)ticks() * 1000;
            arm_registers()[1] = us >> 32;
            return (uint32_t)us;
        }
        case 465: { // Palm date fields, seconds since 1904 in UTC
            time_t unix_time = (int64_t)x - 2082844800;
            struct tm date;
            if (!gmtime_r(&unix_time, &date)) return 0x502;
            const int16_t parts[] = {date.tm_sec, date.tm_min, date.tm_hour, date.tm_mday,
                                     date.tm_mon + 1, date.tm_year + 1900, date.tm_wday};
            memcpy(span(y, sizeof parts), parts, sizeof parts);
            return 0;
        }
        case 466: {
            int16_t parts[6];
            memcpy(parts, span(x, sizeof parts), sizeof parts);
            struct tm date = {.tm_year = parts[5] - 1900, .tm_mon = parts[4] - 1,
                              .tm_mday = parts[3], .tm_hour = parts[2], .tm_min = parts[1],
                              .tm_sec = parts[0]};
            return (uint32_t)timegm(&date) + 2082844800u;
        }
        case 500: return 1; // TwThreadCurrent
        case 514: return x && y <= UINT32_MAX / x ? reserve(x * y) : 0;
        case 516: return resized(x, y);
        case 517: return duplicate(string_at(x));
        case 519: return 0; // Guest debug output is not part of the pipe.
        case 532: fail("Zodiac security services are unsupported");
    }
    if ((id >= DAL + 146 && id <= DAL + 149) || (id >= DAL + 169 && id <= DAL + 171) ||
        (id >= 468 && id <= 471)) return sync_call(id, a);
    if (id == 140 || id == 142 || (id >= 212 && id <= 248) || id == 472 || id == 474)
        return storage(id, a);
    if ((id >= 144 && id <= 155) || id == 501 || id == 533) return sound(id, a);
    if ((id >= 65 && id <= 71) || id == 117 || id == 125 || id == 126 || id == 156 ||
        (id >= 324 && id <= 337) || (id >= 377 && id <= 379) || id == 553 || id == 467 || id == 554)
        return controls(id, a);
    if ((id >= 249 && id <= 323) || (id >= 350 && id <= 389) || id == 580)
        return graphics(id, a);
    fail("Unsupported Zodiac service %u", id);
}
