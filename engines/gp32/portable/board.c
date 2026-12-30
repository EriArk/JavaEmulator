/* SPDX-License-Identifier: GPL-3.0-only */
// GP32 S3C2400. Register and LCD behaviour adapted from Tim Schuerewegen's
// BSD-3-Clause MAME gp32.cpp. See NOTICE.txt for the pinned reference.
#include "board.h"
#include <string.h>

GpBoard gp;
uint8_t gp_boot[GP_ROM_SIZE];

static uint32_t read_bus(uint32_t address, unsigned bytes);
static void write_bus(uint32_t address, uint32_t value, unsigned bytes);
static bool servicing_dma;

// Use constant sizes so instruction fetches and data transfers inline even
// with checked libc copies. A narrow read may end at the last byte of RAM.
static uint32_t memory(const uint8_t *p, unsigned bytes) {
    if (bytes == 4) {
        uint32_t word;
        memcpy(&word, p, sizeof(word));
        return word;
    }
    if (bytes == 2) {
        uint16_t half;
        memcpy(&half, p, sizeof(half));
        return half;
    }
    return *p;
}

static uint32_t cpu_hz(void) {
    uint32_t pll = gp.clock[1];
    uint64_t hz = ((pll >> 12 & 255) + 8) * 12000000ull / (((pll >> 4 & 63) + 2) << (pll & 3));
    return hz < 1000000 || hz > 200000000 ? 40000000 : (uint32_t)hz;
}

static uint32_t *reg(uint32_t address) {
#define REGION(base, field) if (address - (base) < sizeof(gp.field)) return &gp.field[(address - (base)) / 4]
    REGION(0x14400000, irq);
    REGION(0x14600000, dma);
    REGION(0x14800000, clock);
    REGION(0x14a00000, lcd);
    REGION(0x14a00400, palette);
    REGION(0x15000000, uart[0]);
    REGION(0x15004000, uart[1]);
    REGION(0x15100000, pwm);
    REGION(0x15300000, watchdog);
    REGION(0x15400000, iic);
    REGION(0x15508000, iis);
    REGION(0x15600000, gpio);
    REGION(0x15700040, rtc);
#undef REGION
    return NULL;
}

static void interrupt(void) {
    uint32_t requested = gp.irq[0] & ~(gp.irq[1] | gp.irq[2]);
    if (!gp.irq[4] && requested) {
        gp.irq[5] = __builtin_ctz(requested);
        gp.irq[4] = 1u << gp.irq[5];
    }
}

static void trigger(unsigned id) {
    gp.irq[0] |= 1u << id;
    interrupt();
}

static void reload(uint32_t *d) {
    d[3] = d[2] & 0xfffff;
    d[4] = d[0] & 0x1fffffff;
    d[5] = d[1] & 0x1fffffff;
}

static void transfer(unsigned channel) {
    uint32_t *d = gp.dma + 8*channel;
    unsigned width = 1u << (d[2] >> 20 & 3);
    if (servicing_dma || !(d[6] & 2) || !d[3] || width > 4) return;
    servicing_dma = true;
    unsigned count = d[2] & (1u << 26) ? d[3] : 1;
    while (count--) {
        write_bus(d[5], read_bus(d[4], width), width);
        if (!(d[0] & (1u << 29))) d[4] += width;
        if (!(d[1] & (1u << 29))) d[5] += width;
        --d[3];
    }
    if (!d[3]) {
        if (d[2] & (1u << 22)) d[6] &= ~2u;
        else reload(d);
        if (d[2] & (1u << 28)) trigger(17 + channel);
    }
    servicing_dma = false;
}

static const unsigned shifts[] = {0,8,12,16,20};
static void timers(unsigned clocks) {
    for (unsigned i = 0; i < 5; ++i) {
        unsigned cfg = gp.pwm[2] >> shifts[i];
        unsigned mux = gp.pwm[1] >> (4*i) & 15;
        if (!(cfg & 1) || (cfg & 2) || mux >= 4) continue;
        unsigned scale = 1 + ((gp.pwm[0] >> (i < 2 ? 0 : 8)) & 255);
        unsigned divider = scale * (2u << mux);
        gp.phase[i] += clocks;
        unsigned steps = gp.phase[i] / divider;
        gp.phase[i] %= divider;
        if (steps >= gp.count[i]) {
            steps -= gp.count[i];
            trigger(10 + i);
            unsigned period = gp.pwm[3 + 3*i] & 65535;
            if (!(cfg & (i == 4 ? 4 : 8)) || !period) {
                gp.pwm[2] &= ~(1u << shifts[i]);
                gp.count[i] = 0;
                continue;
            }
            gp.count[i] = period;
            steps %= period;
        }
        gp.count[i] -= steps;
    }
}

static uint32_t read_io(uint32_t a) {
    uint32_t *p = reg(a);
    uint32_t v = p ? *p : 0;
    switch (a) {
        case 0x14a00000: return (v & 0x3ffff) | ((319 - gp.scanline) << 18);
        case 0x15000010: case 0x15004010: return 6;
        case 0x15100014: case 0x15100020: case 0x1510002c:
        case 0x15100038: case 0x15100040: return gp.count[(a - 0x1510000c) / 12];
        case 0x15508000: return v & ~0xc0u;
        case 0x1550800c: return v & 0xf000;
        case 0x1560000c: return (v & ~0xffffu) | gp.keys | gp.nand.rx;
        case 0x15600024: return v | 0x240;
        case 0x15600030: return (v & ~0xc4u) | gp.menu | (card_present() ? 0 : 4);
        case 0x15800000: return 0x8000;
        case 0x15800004: return 0x3ff;
        default: return v;
    }
}

static uint32_t read_bus(uint32_t address, unsigned bytes) {
    uint32_t a = address & ~(bytes - 1);
    if (a - GP_RAM < GP_RAM_SIZE) return memory(gp.ram + (a - GP_RAM), bytes);
    if (a >= 0xffff0000) a &= 65535;
    if (a < GP_ROM_SIZE) return memory(gp_boot + a, bytes);
    uint32_t value = read_io(a & ~3u) >> (8 * (a & 3));
    return bytes == 4 ? value : value & ((1u << (bytes * 8)) - 1);
}

static void write_bus(uint32_t address, uint32_t value, unsigned bytes) {
    uint32_t a = address & ~(bytes - 1);
    if (a - GP_RAM < GP_RAM_SIZE) {
        uint8_t *dst = gp.ram + (a - GP_RAM);
        if (bytes == 4) memcpy(dst, &value, 4);
        else if (bytes == 2) memcpy(dst, &value, 2);
        else *dst = value;
        return;
    }
    unsigned bit = (a & 3) * 8;
    a &= ~3u;
    uint32_t *p = reg(a);
    if (!p) return;
    uint32_t mask = (0xffffffffu >> ((4 - bytes) * 8)) << bit;
    uint32_t data = (value << bit) & mask;
    uint32_t old = *p;
    if (a - 0x14600000 < sizeof(gp.dma)) {
        unsigned word = (a & 31) / 4;
        if (servicing_dma || (word >= 3 && word <= 5)) return;
    }
    *p = (old & ~mask) | data;
    if (a - 0x15600000 < sizeof(gp.gpio)) {
        card_signal(&gp.nand, gp.gpio, (a - 0x15600000) / 4, old);
    } else if (a - 0x14400000 < sizeof(gp.irq)) {
        if (a == 0x14400000 || a == 0x14400010) *p = old & ~data;
        interrupt();
    } else if (a - 0x14600000 < sizeof(gp.dma) && (a & 31) == 24) {
        if (*p & 4) *p = 0;
        if ((*p & 2) && !(old & 2)) reload(p - 6);
        if ((*p & 3) == 3) transfer((a >> 5) & 3);
    } else if (a == 0x15100008) {
        for (unsigned i = 0; i < 5; ++i) {
            unsigned cfg = *p >> shifts[i];
            if ((cfg & 2) || ((cfg & 1) && !gp.count[i])) {
                gp.phase[i] = 0;
                gp.count[i] = gp.pwm[3 + 3*i] & 65535;
            }
        }
    } else if (a == 0x15508010) {
        if (mask & 0xffff0000) gp.sound[gp.soundIndex++ & 1] = data >> 16;
        if (mask & 65535) gp.sound[gp.soundIndex++ & 1] = data;
    } else if (a == 0x15400004 || (a == 0x15400000 && !(data & 16))) {
        if (gp.iic[1] & 32) {
            gp.iic[0] |= 16;
            if (gp.iic[0] & 32) trigger(27);
        }
    }
}

static bool guest_range(uint32_t address, unsigned size) {
    return size <= GP_RAM_SIZE && address - GP_RAM <= GP_RAM_SIZE - size;
}

static void default_palette(void) {
    // RGB332 indices, using the GP32 colour levels from Gp32Library at 5 bits.
    static const uint8_t level[] = {0, 6, 10, 12, 15, 21, 25, 31};
    static const uint8_t blue[] = {0, 10, 21, 31};
    for (unsigned i = 0; i < 256; ++i) {
        gp.palette[i] = (level[i >> 5] << 11) | (level[(i >> 2) & 7] << 6) | (blue[i & 3] << 1);
    }
}

// The direct-boot interface uses service numbers and memory layouts observed
// with homebrew. All application pointers are addresses in ARM memory.
static void display(uint32_t *r) {
    if (r[0] == 8 || r[0] == 16) {
        gp.depth = r[0];
        // GpGraphicModeSet(8, NULL) makes the system palette readable by the guest.
        if (gp.depth == 8 && !r[1] && !r[2]) default_palette();
        gp.lcd[0] = gp.depth == 8 ? 0x377 : 0x379;
        gp.lcd[4] = gp.depth == 8 ? 2 : 1;
        gp.lcd[6] = 0; // Full surfaces must not wrap at the previous mode's DMA limit.
        gp.lcd[7] = gp.depth * GP_HEIGHT / 16;
        r[0] = gp.depth == 8 ? 4 : 2;
    } else if (guest_range(r[0], 28) && r[1] < (gp.depth == 8 ? 4u : 2u)) {
        uint32_t buffer = 0xc7b4000 + r[1] * (GP_WIDTH * GP_HEIGHT * gp.depth / 8 + 496);
        uint32_t surface[] = {buffer, gp.depth, GP_WIDTH, GP_HEIGHT, 0, 0, buffer};
        memcpy(gp.ram + (r[0] - GP_RAM), surface, sizeof(surface));
        r[0] = 0;
    } else r[0] = 0xffffffff;
}

static void timer_service(uint32_t *arg) {
    unsigned id = arg[1];
    if (id >= 2) return;
    unsigned shift = shifts[id];
    if (arg[0] == 1 && guest_range(arg[2], 4)) {
        gp.timerCallback[id] = arg[2];
        if (!id) write_bus(0xc7b039c, arg[2], 4);
        gp.pwm[3 + 3*id] = arg[4] ? (arg[3] / arg[4]) & 65535 : 0;
        gp.pwm[0] = (gp.pwm[0] & ~255u) | 104;
        gp.pwm[1] = (gp.pwm[1] & ~(15u << (4*id))) | (2u << (4*id));
    } else if (arg[0] == 2 && gp.timerCallback[id]) {
        gp.count[id] = gp.pwm[3 + 3*id];
        gp.pwm[2] |= 9u << shift;
        gp.irq[2] &= ~(1u << (10 + id));
    } else if (arg[0] == 3) {
        gp.pwm[2] &= ~(1u << shift);
    }
}

static void sound_service(const uint32_t *arg, uint32_t *r) {
    uint32_t *d = &gp.dma[16];
    r[0] = 1;
    switch (arg[0]) {
        case 0x1000:
            d[6] = 0;
            gp.iis[0] = 0;
            gp.soundCallback = 0;
            break;
        case 0x8010: {
            if (!guest_range(arg[3], 4) || !arg[5]) { r[0] = 0; break; }
            gp.soundCallback = arg[3];
            unsigned pclk = cpu_hz() >> ((gp.clock[5] & 1) + ((gp.clock[5] >> 1) & 1));
            unsigned div = (pclk / 256 + arg[5] / 2) / arg[5];
            if (!div) div = 1;
            if (div > 32) div = 32;
            gp.iis[2] = (div - 1) * 33;
            gp.iis[1] = 0x89;
            d[1] = 0x75508010;
            gp.irq[2] &= ~(1u << 19);
            r[0] = pclk / 256 / div;
            break;
        }
        case 0x180:
            if (!guest_range(arg[2], arg[4]) || arg[4] > 0x10000) { r[0] = 0; break; }
            d[0] = arg[2];
            d[2] = 0x50900000 | (arg[4] >> 1);
            break;
        case 0x4010:
            // A new DMA stream has no sample until its first transfer.
            if (!(gp.iis[0] & 1)) gp.sound[0] = gp.sound[1] = 0;
            reload(d);
            d[6] = 2;
            gp.iis[0] = 0x27;
            break;
        default: r[0] = 0; break;
    }
}

// GpFatInit requests 13 low-level SmartMedia callbacks. The guest implements
// the translation layer and FAT. Put the ARM stubs after the display callback.
enum { SMC_STUB = 0xc7b1408, SMC_SWI = 0xf10, SMC_COUNT = 13 };

static void smc_table(uint32_t table) {
    if ((table & 3) || !guest_range(table, 4 * SMC_COUNT)) return;
    for (unsigned i = 0; i < SMC_COUNT; ++i) {
        uint32_t fn = SMC_STUB + 8 * i;
        write_bus(table + 4 * i, fn, 4);
        write_bus(fn, 0xef000000 | (SMC_SWI + i), 4);
        write_bus(fn + 4, 0xe12fff1e, 4); // bx lr
    }
}

static void smc_service(unsigned op, uint32_t *r) {
    // Use the same GPIO latches and NAND state as guest bus transactions.
    uint32_t *g = gp.gpio;
    switch (op) {
        case 0: // Pulse nWE with a command, address or data byte.
            g[3] = (g[3] & ~255u) | (r[0] & 255);
            write_bus(0x15600030, g[12] & ~8u, 4);
            g[12] |= 8;
            break;
        case 1: // Pulse nRE.
            write_bus(0x15600024, g[9] & ~256u, 4);
            g[9] |= 256;
            r[0] = gp.nand.rx;
            break;
        case 2: r[0] = 1; break; // The NAND completes synchronously.
        case 3: g[2] &= ~1u; break; // Data input
        case 4: g[2] |= 1; break;   // Data output
        case 5: g[12] |= 16; break; // ALE
        case 6: g[12] &= ~16u; break;
        case 7: g[12] |= 32; break; // CLE
        case 8: g[12] &= ~32u; break;
        case 9: g[9] &= ~128u; break; // nCE
        case 10: g[9] |= 128; break;
        case 11: case 12: break; // Initial GPIO setup is done by gp_begin.
    }
}

static bool service(uint32_t number, uint32_t *r) {
    if (!gp.direct) return false;
    if (number - SMC_SWI < SMC_COUNT && card_present()) {
        smc_service(number - SMC_SWI, r);
        return true;
    }
    uint32_t args[6] = {0};
    if (guest_range(r[0], sizeof(args))) memcpy(args, gp.ram + (r[0] - GP_RAM), sizeof(args));
    switch (number) {
        case 5: { // Start an in-memory homebrew image with a byte-count prefix.
            uint32_t src = r[0] + 4, size = read_bus(r[0], 4);
            uint32_t dst = read_bus(src + 4, 4);
            if (size < 32 || size > GP_RAM_SIZE || src - GP_RAM > GP_RAM_SIZE - size ||
                dst - GP_RAM > GP_RAM_SIZE - size || (read_bus(src, 4) & 0xff000000) != 0xea000000) {
                r[0] = 0;
                break;
            }
            memmove(gp.ram + (dst - GP_RAM), gp.ram + (src - GP_RAM), size);
            r[0] = 0;
            r[1] = dst;
            r[2] = size;
            r[26] = 0xc7aff00;
            arm_jump(dst);
            break;
        }
        case 8: display(r); break;
        case 0xb: // System addresses. The application owns RAM below the stack area.
            if (r[0] == 3 && card_present()) smc_table(r[1]);
            r[0] = r[0] == 0 ? 0xc7b1400 : r[0] == 5 ? 0xc79c000 : r[0] == 6 ? 0xc7b0398 : 0;
            break;
        case 0xd:
            if (guest_range(r[0], 12)) {
                gp.clock[1] = read_bus(r[0] + 4, 4);
                gp.clock[5] = read_bus(r[0] + 8, 4) & 3;
            }
            break;
        case 0xe:
            if (guest_range(r[0], 8) && r[1] <= 256) {
                write_bus(r[0], 0xc7b3800, 4);
                write_bus(r[0] + 4, 0xc7b3900, 4);
            }
            break;
        case 0xf: // Empty launcher command line.
            if (guest_range(r[0], 4)) write_bus(r[0], 0, 4);
            r[0] = 0xc7b0c00;
            break;
        case 0x10:
            if (!r[0]) {
                r[0] = 0x1560000c;
                r[1] = 0x15600030;
            } else r[0] = 0xfffffc00 | (gp.keys >> 8) | (gp.menu << 2);
            break;
        case 0x11: r[0] = card_present(); break;
        case 0x13: timer_service(args); break;
        case 0x14: sound_service(args, r); break;
        case 0x15:
            if (guest_range(r[0], 4)) write_bus(r[0], 0, 4);
            break;
        case 0xf00:
            if (guest_range(r[0], 28)) gp.lcd[5] = read_bus(r[0], 4) >> 1;
            break;
        case 0xf01: { // IRQ entry. Audio callbacks own their exception return.
            unsigned line = gp.irq[5] & 31;
            gp.irq[0] &= ~(1u << line);
            gp.irq[4] = 0;
            if (line == 10) write_bus(0xc7b0398, read_bus(0xc7b0398, 4) + 1, 4);
            if (line == 19 && gp.soundCallback) arm_jump(gp.soundCallback);
            else if (line == 11 && gp.timerCallback[1]) arm_jump(gp.timerCallback[1]);
            else if (line != 10 || !gp.timerCallback[0]) arm_jump(0x30);
            break;
        }
        case 0xf02:
            r[0] = r[12] = gp.timerCallback[0];
            r[1] = 0xc7b0398;
            break;
        default: r[0] = 0; break;
    }
    return true;
}

static uint32_t rgb(uint32_t x) {
    return ((x & 0xf800) << 8) | ((x & 0x7c0) << 5) | ((x >> 1 & 31) << 3);
}

static void render(uint32_t *screen) {
    unsigned mode = gp.lcd[0] >> 1 & 15;
    if (!(gp.lcd[0] & 1) || mode < 8 || mode > 12) {
        memset(screen, 0, GP_WIDTH * GP_HEIGHT * sizeof(*screen));
        return;
    }
    unsigned bits = 1u << (mode-8);
    unsigned stride = ((gp.lcd[7] & 2047) + (gp.lcd[7] >> 11 & 2047)) * 2;
    if (!stride) stride = GP_HEIGHT * bits / 8;
    uint32_t base = gp.lcd[5] << 1;
    // LCDSADDR2 is an exclusive halfword address in LCDSADDR1's 4 MiB bank.
    // Direct-boot surfaces can leave it unset and use the whole display.
    uint32_t end = (base & ~0x3fffffu) | ((gp.lcd[6] & 0x1fffff) << 1);
    if (end <= base) end = UINT32_MAX;
    uint32_t line = base;
    for (unsigned x = 0; x < GP_WIDTH; ++x) {
        uint32_t addr = line;
        for (unsigned y = 0; y < GP_HEIGHT; ) {
            uint32_t data = addr - GP_RAM <= GP_RAM_SIZE - 4 ? memory(gp.ram + (addr - GP_RAM), 4) : 0;
            if (gp.lcd[4] & 2) data = __builtin_bswap32(data);
            if (gp.lcd[4] & 1) data = (data >> 16) | (data << 16);
            for (unsigned i = 0; i < 32 && y < GP_HEIGHT; i += bits, ++y) {
                unsigned sample = data >> (32 - bits);
                screen[(GP_HEIGHT - 1 - y) * GP_WIDTH + x] = rgb(bits < 16 ? gp.palette[sample] : sample);
                data <<= bits;
            }
            addr += 4;
            if (addr >= end) addr = base;
        }
        // A line runs up one screen column. Its stride includes OFFSIZE.
        line += stride;
        if (line >= end) line = base;
    }
}

void gp_begin(uint32_t entry) {
    gp.direct = entry != 0;
    gp.clock[1] = 0x20012;
    gp.clock[5] = 3;
    gp.irq[2] = 0xffffffff;
    gp.gpio[9] = 0x1c0;
    gp.gpio[12] = 8;
    gp.nand.rx = 0xff;
    gp.rtc[13] = gp.rtc[15] = 1;
    arm_begin((ArmBus){read_bus, write_bus, service}, entry,
              0xd3, 0xc7aff00);
    if (entry) {
        // Save ordinary registers around timer callbacks and return from IRQ.
        // svc, stmdb sp!, svc, mov lr,pc, bx ip, ldmia sp!, subs pc,lr,#4
        static const uint32_t handler[] = {0xef000f01,0xe92d5fff,0xef000f02,
            0xe1a0e00f,0xe12fff1c,0xe8bd5fff,0xe25ef004};
        memcpy(gp_boot + 0x18, handler, sizeof(handler));
        arm_registers()[24] = 0xc7ae800; // banked IRQ stack
        gp.depth = 8;
        gp.lcd[0] = 0x377;
        gp.lcd[4] = 2;
        gp.lcd[5] = 0x063da000;
        gp.lcd[7] = 120;
        write_bus(0xc7b1400, 0xef000f00, 4);
        write_bus(0xc7b1404, 0xe12fff1e, 4);
    }
}

void gp_frame(unsigned buttons, uint32_t *screen, int16_t *audio) {
    const uint8_t map[] = {6,5,7,4,10,0,8,11};
    gp.keys = 0xff00;
    for (unsigned i = 0; i < 8; ++i)
        if (buttons & (1u << map[i])) gp.keys &= ~(0x100u << i);
    gp.menu = (buttons & 8 ? 0 : 64) | (buttons & 4 ? 0 : 128);
    for (unsigned i = 0; i < GP_SAMPLES; ++i) {
        gp.scanline = i * 320 / GP_SAMPLES;
        unsigned f = cpu_hz();
        unsigned div = (gp.clock[5] & 1) + ((gp.clock[5] >> 1) & 1);
        unsigned p = f >> div;
        gp.peripheralPhase += p;
        timers(gp.peripheralPhase / 44100);
        gp.peripheralPhase %= 44100;
        // Approximate board memory wait states. Peripherals run from PCLK.
        gp.cpuPhase += f;
        arm_step(gp.cpuPhase / (2 * 44100), gp.irq[4] != 0);
        gp.cpuPhase %= 2 * 44100;
        if (gp.iis[0] & 1) {
            unsigned prescale = (gp.iis[0] & 2) ? 1 + (gp.iis[2] >> 5 & 31) : 1;
            uint64_t period = (uint64_t)44100 * prescale * (gp.iis[1] & 4 ? 384 : 256);
            gp.audioPhase += p;
            if (gp.audioPhase >= period) {
                unsigned count = gp.audioPhase / period;
                gp.audioPhase %= period;
                if ((gp.dma[18] & 0x3800000) == 0x800000)
                    for (unsigned j = 0; j < count * 2; ++j) transfer(2);
            }
            audio[2*i] = gp.sound[0];
            audio[2*i+1] = gp.sound[1];
        } else {
            // Keep guest FIFO writes available for a later IIS enable.
            audio[2*i] = audio[2*i+1] = 0;
        }
    }
    ++gp.frame;
    render(screen);
}
