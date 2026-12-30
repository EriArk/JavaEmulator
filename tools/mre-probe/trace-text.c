/* SPDX-License-Identifier: GPL-3.0-only */
// Linux probe only. Link with --wrap=graphics. Keep guest requests separate
// from the read-only width queries made here while the string is still live.
#include "api.h"
#include <stdio.h>

uint32_t __real_graphics(Service id, const uint32_t *args);

static const char *const names[NUM_SERVICES] = {
#define VM_SERVICE(name, impl) [API_##name] = "vm_" #name,
#include "services.def"
#undef VM_SERVICE
};

static void string_arg(uint32_t addr, unsigned count) {
    fputc('"', stderr);
    for (unsigned i = 0; i < count && i < 80; ++i) {
        unsigned ch = read16(addr + 2*i);
        if (ch >= 32 && ch <= 126 && ch != '"' && ch != '\\') fputc(ch, stderr);
        else fprintf(stderr, "\\u%04x", ch);
    }
    fputs(count > 80 ? "...\"" : "\"", stderr);
}

// The observer can copy a full-size layer immediately before and after
// each draw. It never needs a writable pointer into the guest.
typedef void (*Observer)(unsigned call, int after, const uint8_t *pixels,
                         const uint8_t *text, unsigned length);
static Observer observe;
void observe_text(Observer callback) { observe = callback; }

static void snapshot(unsigned call, const uint32_t *a, int after) {
    if (!observe || a[0] - 1 >= LAYERS || a[4] > 80 || !range(a[3], 2*a[4])) return;
    const Layer *l = &vm.layer[a[0] - 1];
    if (l->width == MRE_WIDTH && l->height == MRE_HEIGHT &&
        range(l->data + l->prefix, sizeof(vm.frame)))
        observe(call, after, mem(l->data + l->prefix), mem(a[3]), a[4]);
}

uint32_t __wrap_graphics(Service id, const uint32_t *a) {
    static unsigned calls;
    unsigned n = ++calls;
    bool draw = id == API_graphic_textout_to_layer || id == API_graphic_textout_to_layer_by_baseline;
    if (draw) snapshot(n, a, 0);
    uint32_t result = __real_graphics(id, a);
    if (draw) snapshot(n, a, 1);
    switch (id) {
        case API_graphic_get_screen_width: case API_graphic_get_screen_height:
        case API_graphic_get_character_height:
            fprintf(stderr, "%u %s -> %u\n", n, names[id], result);
            break;
        case API_graphic_set_font: case API_font_set_font_size:
        case API_graphic_get_character_width: case API_graphic_get_character_height_ex:
            fprintf(stderr, "%u %s %u -> %u\n", n, names[id], a[0], result);
            break;
        case API_graphic_get_string_width: case API_graphic_get_string_height:
        case API_graphic_get_string_baseline:
            fprintf(stderr, "%u %s ", n, names[id]);
            string_arg(a[0], vm_length(a[0], 2));
            fprintf(stderr, " -> %u\n", result);
            break;
        case API_graphic_textout: case API_graphic_textout_to_layer:
        case API_graphic_textout_to_layer_by_baseline: {
            unsigned len = vm_length(a[3], 2);
            fprintf(stderr, "%u %s %u %d %d %u color=%04x ", n, names[id], a[0],
                    (int32_t)a[1], (int32_t)a[2], a[4],
                    id == API_graphic_textout ? a[5] & 65535 : vm.foreground);
            string_arg(a[3], a[4] < len ? a[4] : len);
            fprintf(stderr, " -> %u\n", result);
            if (len == a[4] && len <= 80) {
                uint32_t arg[9] = {a[3]};
                unsigned width = __real_graphics(API_graphic_get_string_width, arg), sum = 0;
                for (unsigned i = 0; i < len; ++i) {
                    arg[0] = read16(a[3] + 2*i);
                    sum += __real_graphics(API_graphic_get_character_width, arg);
                }
                fprintf(stderr, "probe %u string=%u characters=%u\n", n, width, sum);
            }
            break;
        }
        default: break;
    }
    return result;
}
