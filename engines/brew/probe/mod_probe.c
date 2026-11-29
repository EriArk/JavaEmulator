// SPDX-License-Identifier: GPL-3.0-only
// Standalone BREW module startup check. All addresses below are guest addresses.
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <limits.h>
#include "screen.h"

#include <unicorn/unicorn.h>

enum {
    CODE = 0x100000, RUNTIME = 0x2000000, TRAPS = 0x2010000,
    SHELL = RUNTIME + 0x4000, DISPLAY = SHELL + 4, GRAPHICS = SHELL + 8, HEAP = 0x3000000,
    STACK = 0x4000000, OUT = STACK, RETURN_PC = TRAPS + 0x4000,
    PAGE = 4096, HEAP_BYTES = 4 * 1024 * 1024, MAX_IMAGE = 16 * 1024 * 1024
};

typedef struct {
    uint32_t dib;
    Image bitmap;
} LoadedImage;

typedef struct {
    uc_engine *cpu;
    uint32_t heap_used;
    uint32_t shell_refs;
    Image bar;
    const char *bar_name;
    LoadedImage images[128];
    size_t image_count;
    Screen screen;
    uint32_t time_ms, timer_delay, timer_callback, timer_context;
    unsigned updates, blits;
    uint32_t graphics_color, random_state;
    unsigned ticks, key_count;
    struct { unsigned tick, key; } keys[64];
    const char *capture;
    int stopped;
} Guest;

static Image read_image(const char *path) {
    Image img = {0};
    FILE *fp = fopen(path, "rb");
    if (!fp) return img;
    if (fseek(fp, 0, SEEK_END) == 0) {
        long size = ftell(fp);
        if (size > 0 && size <= MAX_IMAGE && fseek(fp, 0, SEEK_SET) == 0) {
            img.bytes = malloc((size_t)size);
            if (img.bytes && fread(img.bytes, 1, (size_t)size, fp) == (size_t)size)
                img.size = (size_t)size;
        }
    }
    fclose(fp);
    return img;
}

static void checked(uc_err status) {
    if (status != UC_ERR_OK) {
        fprintf(stderr, "Guest engine: %s\n", uc_strerror(status));
        exit(EXIT_FAILURE);
    }
}

static uint32_t word(Guest *g, uint32_t address) {
    uint8_t buf[4];
    checked(uc_mem_read(g->cpu, address, buf, sizeof(buf)));
    return le32(buf);
}

static void put(Guest *g, uint32_t address, uint32_t value) {
    uint8_t buf[] = {value, value >> 8, value >> 16, value >> 24};
    checked(uc_mem_write(g->cpu, address, buf, sizeof(buf)));
}

static void setreg(Guest *g, int reg, uint32_t value) {
    checked(uc_reg_write(g->cpu, reg, &value));
}

static uint32_t reg(Guest *g, int which) {
    uint32_t value;
    checked(uc_reg_read(g->cpu, which, &value));
    return value;
}

static uint32_t allocate(Guest *g, size_t size) {
    if (!size || size > HEAP_BYTES - g->heap_used) return 0;
    uint32_t address = HEAP + g->heap_used;
    g->heap_used += (size + 7) & ~7u;
    return address;
}

static void store(Guest *g, uint32_t dst, const void *bytes, size_t length) {
    uint64_t end = (uint64_t)dst + length;
    if (!((dst >= HEAP && end <= HEAP + g->heap_used) ||
          (dst >= STACK && end <= STACK + 0x10000))) {
        fprintf(stderr, "Invalid guest output pointer 0x%x\n", dst);
        exit(1);
    }
    checked(uc_mem_write(g->cpu, dst, bytes, length));
}

static void store_word(Guest *g, uint32_t dst, uint32_t value) {
    uint8_t bytes[] = {value, value >> 8, value >> 16, value >> 24};
    store(g, dst, bytes, sizeof(bytes));
}

static int guest_string(Guest *g, uint32_t address, char *buf, size_t size) {
    for (size_t i = 0; i < size; i++) {
        if (uc_mem_read(g->cpu, address + i, &buf[i], 1) != UC_ERR_OK) break;
        if (!buf[i]) return 1;
    }
    return 0;
}

static int matches_archive(Guest *g, uint32_t name) {
    char filename[256];
    return guest_string(g, name, filename, sizeof(filename)) && !strcasecmp(filename, g->bar_name);
}

static unsigned load_text(Guest *g, uint32_t dst, unsigned capacity, unsigned id) {
    Image source = resource(g->bar, 1, id);
    size_t units = capacity / 2;
    if (!source.size || !units) return 0;
    int wide = source.size >= 2 && le16(source.bytes) == 0xfeff;
    size_t length = wide ? (source.size - 2) / 2 : source.size;
    if (length >= units) length = units - 1;
    for (size_t i = 0; i < length; i++) {
        uint8_t pair[] = {source.bytes[wide ? 2 + 2*i : i], wide ? source.bytes[3 + 2*i] : 0};
        store(g, dst + 2*i, pair, 2);
    }
    uint8_t end[2] = {0, 0};
    store(g, dst + length * 2, end, 2);
    return length;
}

static uint32_t load_resource(Guest *g, uint32_t name, unsigned type, unsigned id) {
    if (!matches_archive(g, name)) return 0;
    Image res = resource(g->bar, type, id);
    if (!res.size || g->image_count == sizeof(g->images)/sizeof(g->images[0])) return 0;
    uint32_t addr = allocate(g, res.size);
    if (!addr) return 0;
    store(g, addr, res.bytes, res.size);
    if (type == 6 && res.size >= 2) {
        unsigned header = le16(res.bytes);
        if (header < res.size) {
            LoadedImage *entry = &g->images[g->image_count++];
            entry->dib = addr + header;
            entry->bitmap = (Image){res.bytes + header, res.size - header};
        }
    }
    return addr;
}

static Image bitmap(Guest *g, uint32_t address) {
    for (size_t i = 0; i < g->image_count; i++)
        if (g->images[i].dib == address) return g->images[i].bitmap;
    return (Image){0};
}

static int debug_format(Guest *g, uint32_t dst, uint32_t source, int number) {
    char fmt[128], output[148];
    if (!guest_string(g, source, fmt, sizeof(fmt))) return -1;
    const char *conversion = strchr(fmt, '%');
    if (!conversion || conversion[1] != 'd' || strchr(conversion + 2, '%')) return -1;
    int n = snprintf(output, sizeof(output), "%.*s%d%s", (int)(conversion - fmt),
                     fmt, number, conversion + 2);
    if (n < 0 || (size_t)n >= sizeof(output)) return -1;
    store(g, dst, output, (size_t)n + 1);
    return n;
}

static void trap(uc_engine *cpu, uint64_t address, uint32_t size, void *opaque) {
    (void)size;
    Guest *g = opaque;
    unsigned table = (address - TRAPS) / PAGE, slot = (address % PAGE) / 4;
    uint32_t r0 = reg(g, UC_ARM_REG_R0), r1 = reg(g, UC_ARM_REG_R1);
    uint32_t r2 = reg(g, UC_ARM_REG_R2), r3 = reg(g, UC_ARM_REG_R3), sp = reg(g, UC_ARM_REG_SP);
    uint32_t result = 0;
    if (table == 0 && slot == 26) {
        result = allocate(g, r0);
    } else if (table == 0 && slot == 25) {
        int w, h;
        if (bitmap_size(bitmap(g, r1), &w, &h)) {
            uint8_t keep_source = 0;
            store_word(g, r2, (uint32_t)w | (uint32_t)h << 16);
            store(g, r3, &keep_source, 1);
            result = r1;
        }
    } else if (table == 0 && slot == 5) {
        for (; result < 65536; ++result) {
            uint8_t c;
            checked(uc_mem_read(cpu, r0 + result, &c, 1));
            if (!c) break;
        }
        if (result == 65536) goto unsupported;
    } else if (table == 0 && slot == 17 && r2 > 0 && r2 <= 65536) {
        for (; result + 1 < r2; ++result) {
            uint8_t pair[2];
            checked(uc_mem_read(cpu, r0 + 2*result, pair, 2));
            if (!le16(pair)) break;
            if (le16(pair) > 255) goto unsupported;
            store(g, r1 + result, pair, 1);
        }
        uint8_t end = 0;
        store(g, r1 + result, &end, 1);
    } else if (table == 0 && slot == 42 && r1 <= 65536) {
        // Deterministic bytes allow two input sequences to be compared.
        for (uint32_t i = 0; i < r1; i++) {
            g->random_state = 1664525u * g->random_state + 1013904223u;
            uint8_t v = g->random_state >> 24;
            store(g, r0 + i, &v, 1);
        }
    } else if (table == 0 && slot == 8) {
        int n = debug_format(g, r0, r1, r2);
        if (n < 0) goto unsupported;
        result = n;
    } else if (table == 0 && slot == 44) {
        result = g->time_ms;
    } else if (table == 1 && r0 == SHELL && slot == 0) {
        result = ++g->shell_refs;
    } else if (table == 1 && r0 == SHELL && slot == 1 && g->shell_refs > 1) {
        result = --g->shell_refs;
    } else if (table == 1 && r0 == SHELL && slot == 2) {
        if (r1 == 0x01001001) store_word(g, r2, DISPLAY);
        else if (r1 == 0x01002001) store_word(g, r2, GRAPHICS);
        else { store_word(g, r2, 0); result = 3; } // class not supported
    } else if (table == 1 && r0 == SHELL && slot == 4) {
        store_word(g, r1, WIDTH | HEIGHT << 16);
    } else if (table == 1 && r0 == SHELL && slot == 17 && matches_archive(g, r1)) {
        result = load_text(g, r3, word(g, sp), r2);
    } else if (table == 1 && r0 == SHELL && slot == 18) {
        result = load_resource(g, r1, r3, r2);
    } else if (table == 1 && r0 == SHELL && slot == 11 && !g->timer_callback) {
        g->timer_delay = r1; g->timer_callback = r2; g->timer_context = r3;
    } else if (table == 3 && r0 == GRAPHICS && slot == 4) {
        // Retain the current drawing color for subsequent graphics operations.
        g->graphics_color = (r1 & 255) << 24 | (r2 & 255) << 16 | (r3 & 255) << 8;
    } else if (table == 3 && r0 == GRAPHICS && slot == 21) {
        uint8_t points[8];
        checked(uc_mem_read(cpu, r1, points, sizeof(points)));
        draw_line(&g->screen, (int16_t)le16(points), (int16_t)le16(points+2),
                  (int16_t)le16(points+4), (int16_t)le16(points+6), g->graphics_color);
    } else if (table == 2 && r0 == DISPLAY && slot == 5) {
        int x = 0, y = 0, w = WIDTH, h = HEIGHT;
        if (r1) {
            uint8_t rect[8];
            checked(uc_mem_read(cpu, r1, rect, sizeof(rect)));
            x = (int16_t)le16(rect); y = (int16_t)le16(rect+2);
            w = (int16_t)le16(rect+4); h = (int16_t)le16(rect+6);
        }
        draw_rect(&g->screen, x, y, w, h, r2, r3, word(g, sp));
    } else if (table == 2 && r0 == DISPLAY && slot == 6) {
        Image src = bitmap(g, word(g, sp + 4));
        uint32_t rop = word(g, sp + 16);
        if (!src.size || (rop != 2 && rop != 7)) goto unsupported;
        int width, height;
        if (!bitmap_size(src, &width, &height)) goto unsupported;
        blit(&g->screen, src, r1, r2, r3 == UINT32_MAX ? width : (int)r3,
             word(g, sp) == UINT32_MAX ? height : (int)word(g, sp), word(g, sp+8), word(g, sp+12), rop == 7);
        g->blits++;
    } else if (table == 2 && r0 == DISPLAY && slot == 7) {
        if (g->updates++ == 0 && g->capture && !write_screen(&g->screen, g->capture)) {
            perror("Cannot save the guest frame");
            exit(1);
        }
    } else {
unsupported: ;
        static const char *const tables[] = {"standard library", "IShell", "IDisplay", "IGraphics"};
        printf("First unimplemented service: %s offset 0x%x, caller 0x%x",
            tables[table], slot * 4, reg(g, UC_ARM_REG_LR));
        if (table == 1 && slot == 2) printf(", requested class 0x%08x", r1);
        puts("");
        g->stopped = 1;
        checked(uc_emu_stop(cpu));
        return;
    }
    setreg(g, UC_ARM_REG_R0, result);  // the guest trap instruction returns via LR
}

static int invoke(Guest *g, uint32_t pc, uint32_t a, uint32_t b, uint32_t c, uint32_t d) {
    setreg(g, UC_ARM_REG_R0, a); setreg(g, UC_ARM_REG_R1, b);
    setreg(g, UC_ARM_REG_R2, c); setreg(g, UC_ARM_REG_R3, d);
    setreg(g, UC_ARM_REG_SP, STACK + 0xfff0);
    setreg(g, UC_ARM_REG_LR, RETURN_PC);
    uc_err err = uc_emu_start(g->cpu, pc, RETURN_PC, 2000000, 2000000);
    if (g->stopped) return 2;
    if (err != UC_ERR_OK || reg(g, UC_ARM_REG_PC) != RETURN_PC) {
        fprintf(stderr, "Guest stopped at 0x%x (%s)\n", reg(g, UC_ARM_REG_PC), uc_strerror(err));
        return 1;
    }
    return 0;
}

static int inspect(Guest *g, Image mod, uint32_t cls) {
    size_t code_size = (mod.size + PAGE - 1) & ~(size_t)(PAGE - 1);
    checked(uc_mem_map(g->cpu, CODE - PAGE, PAGE + code_size, UC_PROT_READ | UC_PROT_EXEC));
    checked(uc_mem_write(g->cpu, CODE, mod.bytes, mod.size));
    put(g, CODE - 8, 0x10000);
    put(g, CODE - 4, RUNTIME);
    checked(uc_mem_map(g->cpu, RUNTIME, 5 * PAGE, UC_PROT_READ));
    checked(uc_mem_map(g->cpu, TRAPS, 5 * PAGE, UC_PROT_READ | UC_PROT_EXEC));
    checked(uc_mem_map(g->cpu, HEAP, HEAP_BYTES, UC_PROT_READ | UC_PROT_WRITE));
    checked(uc_mem_map(g->cpu, STACK, 0x10000, UC_PROT_READ | UC_PROT_WRITE));
    for (unsigned table = 0; table < 4; table++) {
        for (unsigned slot = 0; slot < PAGE / 4; slot++) {
            unsigned off = table * PAGE + slot * 4;
            put(g, RUNTIME + off, TRAPS + off);
            put(g, TRAPS + off, 0xe12fff1e); // ARM BX LR
        }
    }
    put(g, SHELL, RUNTIME + PAGE); put(g, DISPLAY, RUNTIME + 2 * PAGE);
    put(g, GRAPHICS, RUNTIME + 3 * PAGE);
    uc_hook hook;
    checked(uc_hook_add(g->cpu, &hook, UC_HOOK_CODE, (void *)trap, g, TRAPS, RETURN_PC - 1));
    int status = invoke(g, CODE, SHELL, RUNTIME, OUT, 0);
    if (status) return status;
    if (reg(g, UC_ARM_REG_R0) || !word(g, OUT)) { fputs("Module load failed\n", stderr); return 1; }
    uint32_t module = word(g, OUT);
    puts("Guest returned IModule");
    put(g, OUT, 0);
    status = invoke(g, word(g, word(g, module) + 8), module, SHELL, cls, OUT);
    if (status) return status;
    if (reg(g, UC_ARM_REG_R0) || !word(g, OUT)) { fputs("Applet creation failed\n", stderr); return 1; }
    uint32_t app = word(g, OUT);
    printf("Guest returned IApplet for 0x%08x; dispatching EVT_APP_START\n", cls);
    status = invoke(g, word(g, word(g, app) + 8), app, 0, 0, 0);
    if (!status) printf("Event handler returned %u\n", reg(g, UC_ARM_REG_R0));
    for (unsigned tick = 0; !status && g->timer_callback && tick < g->ticks; tick++) {
        for (unsigned i = 0; !status && i < g->key_count; ++i) {
            uint32_t handler = word(g, word(g, app) + 8);
            if (g->keys[i].tick == tick) {
                status = invoke(g, handler, app, 0x101, g->keys[i].key, 0);
                if (!status) status = invoke(g, handler, app, 0x100, g->keys[i].key, 0);
            } else if (tick && g->keys[i].tick == tick - 1) {
                status = invoke(g, handler, app, 0x102, g->keys[i].key, 0);
            }
        }
        if (status) break;
        uint32_t callback = g->timer_callback, context = g->timer_context;
        g->timer_callback = 0;
        g->time_ms += g->timer_delay;
        status = invoke(g, callback, context, 0, 0, 0);
    }
    printf("Display updates: %u; bitmap draws: %u; elapsed guest time: %u ms\n",
           g->updates, g->blits, g->time_ms);
    return status;
}

int main(int argc, char **argv) {
    if (argc < 3) {
        fprintf(stderr, "Usage: %s game.mif game.mod [game.bar] [--ticks N] [--press tick:hexkey] "
                        "[--first first.ppm] [--last last.ppm]\n", argv[0]);
        return 1;
    }
    Guest g = {.shell_refs = 1, .random_state = 1, .ticks = 30, .bar_name = ""};
    const char *last_path = NULL;
    int option = 3;
    if (option < argc && argv[option][0] != '-') {
        const char *path = argv[option++], *slash = strrchr(path, '/');
        g.bar_name = slash ? slash + 1 : path;
        g.bar = read_image(path);
        if (!g.bar.size) { fprintf(stderr, "Could not read BAR\n"); return 1; }
    }
    for (; option + 1 < argc; option += 2) {
        const char *value = argv[option + 1];
        char extra;
        if (!strcmp(argv[option], "--first")) g.capture = value;
        else if (!strcmp(argv[option], "--last")) last_path = value;
        else if (!strcmp(argv[option], "--ticks") && sscanf(value, "%u%c", &g.ticks, &extra) == 1 && g.ticks <= 1200) continue;
        else if (!strcmp(argv[option], "--press") && g.key_count < 64 &&
                sscanf(value, "%u:%x%c", &g.keys[g.key_count].tick, &g.keys[g.key_count].key, &extra) == 2 &&
                g.keys[g.key_count].key <= UINT16_MAX) g.key_count++;
        else { fprintf(stderr, "Invalid option %s %s\n", argv[option], value); return 1; }
    }
    if (option != argc) { fputs("Missing option value\n", stderr); return 1; }
    Image mif = read_image(argv[1]), mod = read_image(argv[2]);
    Image meta = resource(mif, 0x5000, 2);
    uint32_t cls = meta.size >= 4 ? le32(meta.bytes) : 0;
    int status = 1;
    if (cls && mod.size) {
        checked(uc_open(UC_ARCH_ARM, UC_MODE_ARM | UC_MODE_LITTLE_ENDIAN, &g.cpu));
        status = inspect(&g, mod, cls);
        if (last_path && g.updates && !write_screen(&g.screen, last_path)) status = 1;
        checked(uc_close(g.cpu));
    } else {
        fputs("Expected a classic MIF with an applet class and a nonempty MOD\n", stderr);
    }
    free(mif.bytes); free(mod.bytes); free(g.bar.bytes);
    return status;
}
