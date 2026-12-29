/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <strings.h>

static uint32_t load_resource(uint32_t name, uint32_t size) {
    if (!vm.resource_size || !range(name, 1) || !range(size, 4)) return 0;
    unsigned chars = vm_length(name, 1);
    if (!chars || chars > 255 || !range(name, chars + 1)) return 0;
    const uint8_t *directory = mem(vm.resources);
    unsigned at = 0;
    for (unsigned i = 0; i < 4096 && at < vm.resource_size; ++i) {
        const uint8_t *key = directory + at;
        unsigned remaining = vm.resource_size - at;
        if (!*key) break;
        const uint8_t *end = memchr(key, 0, remaining < 256 ? remaining : 256);
        if (!end || end - key + 9 > remaining) break;
        unsigned offset = u32(end + 1) - vm.resource_offset, count = u32(end + 5);
        if (offset > vm.resource_size || count > vm.resource_size - offset) return 0;
        if (!strcasecmp((const char *)key, (const char *)mem(name))) {
            uint32_t result = vm_alloc(count);
            if (!result) return 0;
            memcpy(mem(result), directory + offset, count);
            write32(size, count);
            return result;
        }
        at += (unsigned)(end - key) + 9;
    }
    return 0;
}

typedef struct { const uint8_t *source; unsigned bits, next; } Stream;
static bool fetch(Stream *s, unsigned width, unsigned *value) {
    if (width > s->bits - s->next) return false;
    unsigned result = 0;
    for (unsigned i = 0; i < width; ++i) {
        result |= ((s->source[s->next / 8] >> (s->next % 8)) & 1u) << i;
        ++s->next;
    }
    *value = result;
    return true;
}

// A single-frame indexed resource (type 0x34). Each packet starts with
// an 8-bit count minus one. Bit 7 selects literal indices instead of a run.
static uint32_t indexed(const uint8_t *data, unsigned size) {
    if (size < 21 || data[0] != 0x34 || data[1] != 1 || (u32(data + 2) & 0xffffff) != size - 8)
        return -1;
    unsigned height = u16(data + 5) & 4095, width = u16(data + 6) >> 4;
    unsigned count = u16(data + 16);
    unsigned start = 18 + 2 * (count + 1);
    if (!count || count > 255 || !width || width > 1024 || !height || height > 1024 ||
        start >= size || (u16(data + 8) & 0x7fff) != width) return -1;
    unsigned bits = 1;
    while ((1u << bits) <= count) ++bits;
    Stream in = {data + start, 8 * (size - start), 0};
    uint32_t handle = graphics(API_graphic_create_canvas, (uint32_t[]){width, height});
    if (handle - 1 >= LAYERS) return -1;
    uint32_t output = vm.layer[handle - 1].data;
    unsigned pixels = width * height;
    for (unsigned n = 0; n < pixels;) {
        unsigned tag, index = 0;
        if (!fetch(&in, 8, &tag)) goto invalid;
        unsigned run = (tag & 127) + 1;
        if (run > pixels - n) goto invalid;
        for (unsigned j = 0; j < run; ++j) {
            if ((!j || (tag & 128)) && (!fetch(&in, bits, &index) || index > count)) goto invalid;
            write16(output + n++ * 2, u16(data + 18 + index * 2));
        }
    }
    return handle;
invalid:
    graphics(API_graphic_release_canvas, &handle);
    return -1;
}

uint32_t resources(Service id, const uint32_t *a) {
    if (id == API_load_resource) return load_resource(a[0], a[1]);
    if (id == API_graphic_load_image && range(a[0], a[1])) return indexed(mem(a[0]), a[1]);
    return -1;
}
