/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <stdlib.h>

extern const uint8_t mre_glyphs[]; // Indexed, digest-checked GNU Unifont BMP
enum { CANVAS_HEADER = 32, VM_BUF = 3 };

static bool valid(int32_t x, int32_t y, unsigned w, unsigned h) {
    return x >= -4096 && x <= 4096 && y >= -4096 && y <= 4096 &&
           w > 0 && w <= 1024 && h > 0 && h <= 1024;
}

static uint32_t create(int32_t x, int32_t y, unsigned w, unsigned h, int32_t transparent, unsigned prefix) {
    if (!valid(x, y, w, h)) return -1;
    for (unsigned i = 0; i < LAYERS; ++i) {
        if (vm.layer[i].data) continue;
        uint32_t data = vm_alloc(prefix + w * h * 2);
        if (!data) return -1;
        vm.layer[i] = (Layer){x, y, w, prefix, 0, h, transparent, data};
        return i + 1;
    }
    return -1;
}

static bool bound_to(const Layer *l, const Layer *canvas) {
    return !l->prefix && canvas->data && !canvas->owner && canvas->prefix == CANVAS_HEADER &&
           canvas->width == l->width && canvas->height == l->height && l->data == canvas->data + CANVAS_HEADER;
}

static bool mapped(unsigned handle) {
    for (unsigned i = 0; i < LAYERS; ++i) if (vm.layer[i].owner == handle) return true;
    return false;
}

// VM_BUF is a view of an existing RGB565 canvas. A guest cannot supply
// an arbitrary memory region or map the same canvas to multiple layers.
static uint32_t bind_canvas(const uint32_t *a) {
    if (!valid(a[1], a[2], a[3], a[4]) || a[8] < a[3] * a[4] * 2) return -1;
    Layer view = {a[1], a[2], a[3], 0, 0, a[4], -1, a[7]};
    for (unsigned i = 0; i < LAYERS; ++i) {
        if (!bound_to(&view, vm.layer + i) || mapped(i + 1)) continue;
        view.owner = i + 1;
        for (unsigned j = 0; j < LAYERS; ++j) {
            if (vm.layer[j].data) continue;
            vm.layer[j] = view;
            return j + 1;
        }
    }
    return -1;
}

bool valid_layers(const Machine *m) {
    if (m->current > LAYERS) return false;
    for (unsigned i = 0; i < LAYERS; ++i) {
        const Layer *l = &m->layer[i];
        if (!l->data) {
            if (l->owner || l->prefix) return false;
            continue;
        }
        if (!valid(l->x, l->y, l->width, l->height)) return false;
        for (unsigned j = 0; j < i; ++j) if (m->layer[j].data == l->data) return false;
        if (l->owner) {
            if (l->owner > LAYERS || !bound_to(l, &m->layer[l->owner - 1])) return false;
            continue;
        }
        if (l->prefix && l->prefix != CANVAS_HEADER) return false;
        bool found = false;
        for (unsigned j = 0; j < m->count; ++j) {
            Allocation b = m->blocks[j];
            if (b.address == l->data && b.size >= l->prefix + (unsigned)l->width * l->height * 2) found = true;
        }
        if (!found) return false;
    }
    return true;
}

static Layer *layer(unsigned handle) {
    return handle - 1 < LAYERS && vm.layer[handle - 1].data ? &vm.layer[handle - 1] : NULL;
}
static Layer *buffer(uint32_t ptr) {
    if (ptr) for (unsigned i = 0; i < LAYERS; ++i)
        if (vm.layer[i].data == ptr) return &vm.layer[i];
    return NULL;
}

static uint32_t position(const Layer *l, int x, int y) {
    return l->data + l->prefix + 2 * (y * l->width + x);
}

static void point(const Layer *l, int x, int y, uint16_t color) {
    if (x < 0 || y < 0 || x >= l->width || y >= l->height ||
        x < vm.clip[0] || y < vm.clip[1] || x > vm.clip[2] || y > vm.clip[3]) return;
    write16(position(l, x, y), color);
}

static void line(const Layer *l, int x, int y, int x2, int y2, uint16_t color) {
    if (!valid(x, y, 1, 1) || !valid(x2, y2, 1, 1)) return;
    int dx = abs(x2 - x), dy = -abs(y2 - y), err = dx + dy;
    int sx = x2 > x ? 1 : -1, sy = y2 > y ? 1 : -1;
    for (;;) {
        point(l, x, y, color);
        if (x == x2 && y == y2) break;
        int delta = 2 * err;
        if (delta >= dy) { err += dy; x += sx; }
        if (delta <= dx) { err += dx; y += sy; }
    }
}

static void rectangle(const Layer *l, int x, int y, int w, int h, int outline, int fill) {
    if (w < 1 || h < 1) return;
    int64_t right = (int64_t)x + w - 1, bottom = (int64_t)y + h - 1;
    int left = x < 0 ? 0 : x, top = y < 0 ? 0 : y;
    if (left < vm.clip[0]) left = vm.clip[0];
    if (top < vm.clip[1]) top = vm.clip[1];
    int x2 = right >= l->width ? l->width - 1 : (int)right;
    int y2 = bottom >= l->height ? l->height - 1 : (int)bottom;
    if (x2 > vm.clip[2]) x2 = vm.clip[2];
    if (y2 > vm.clip[3]) y2 = vm.clip[3];
    for (int row = top; row <= y2; row++) {
        for (int col = left; col <= x2; col++) {
            int color = (col == x || col == right || row == y || row == bottom) ? outline : fill;
            if (color >= 0) write16(position(l, col, row), color);
        }
    }
}

static int flush(uint32_t layers, unsigned count) {
    if (!count || count > LAYERS || !range(layers, count * 4)) return -1;
    for (unsigned i = 0; i < count; ++i) if (!layer(read32(layers + 4*i))) return -1;
    memset(vm.frame, 0, sizeof(vm.frame));
    for (unsigned i = 0; i < count; ++i) {
        const Layer *l = layer(read32(layers + 4*i));
        for (int row = 0; row < l->height; ++row) {
            int y = row + l->y;
            if (y < 0 || y >= MRE_HEIGHT) continue;
            for (int col = 0; col < l->width; ++col) {
                int x = col + l->x;
                if (x < 0 || x >= MRE_WIDTH) continue;
                unsigned color = read16(position(l, col, row));
                if ((int)color != l->transparent) vm.frame[y * MRE_WIDTH + x] = color;
            }
        }
    }
    return 0;
}

static const uint8_t *glyph(uint16_t code) {
    uint32_t offset = u32(mre_glyphs + 4 * code);
    if (!offset) offset = u32(mre_glyphs + 4 * '?');
    return mre_glyphs + offset;
}

static int text(const Layer *l, int x, int y, uint32_t addr, unsigned length) {
    if (!range(addr, 2) || !valid(x, y, 1, 1)) return 0;
    unsigned available = vm_length(addr, 2);
    if (length > available) length = available;
    int start = x;
    for (unsigned i = 0; i < length; ++i) {
        const uint8_t *g = glyph(read16(addr + i * 2));
        unsigned w = *g + 1;
        if (l && x < l->width) {
            for (unsigned row = 0; row < 16; ++row) {
                for (unsigned col = 0; col < w; ++col) {
                    unsigned bit = row * w + col;
                    if (g[2 + bit / 8] & (0x80 >> (bit % 8)))
                        point(l, x + (int)col, y + (int)row, vm.foreground);
                }
            }
        }
        x += w;
    }
    return x - start;
}

uint32_t graphics(Service id, const uint32_t *a) {
    Layer *l = layer(a[0]);
    switch (id) {
        case API_graphic_get_screen_width: return MRE_WIDTH;
        case API_graphic_get_screen_height: return MRE_HEIGHT;
        case API_graphic_create_layer: return create(a[0], a[1], a[2], a[3], a[4], 0);
        case API_graphic_create_canvas: return create(0, 0, a[0], a[1], -1, 0);
        case API_graphic_create_layer_cf:
            if (a[0]) return -1;
            if (a[6] == VM_BUF) return bind_canvas(a);
            return create(a[1], a[2], a[3], a[4], -1, 0);
        case API_graphic_create_canvas_cf:
            return a[0] ? UINT32_MAX : create(0, 0, a[1], a[2], -1, CANVAS_HEADER);
        case API_graphic_delete_layer: case API_graphic_release_canvas: {
            if (!l || mapped(a[0])) return -1;
            uint32_t addr = l->owner ? 0 : l->data;
            *l = (Layer){0};
            if (vm.current == a[0]) vm.current = 0;
            vm_free(addr);
            return 0;
        }
        case API_graphic_active_layer:
            if (!l) return -1;
            vm.current = a[0];
            return 0;
        case API_graphic_get_layer_buffer: case API_graphic_get_canvas_buffer:
            return l ? l->data : 0;
        case API_graphic_get_canvas_buffer_size: return l ? l->prefix + l->width * l->height * 2 : 0;
        case API_graphic_flush_layer: case API_graphic_flush_layer_non_block: return flush(a[0], a[1]);
        case API_graphic_set_clip: memcpy(vm.clip, a, sizeof(vm.clip)); return 0;
        case API_graphic_reset_clip:
            vm.clip[0] = vm.clip[1] = 0;
            vm.clip[2] = MRE_WIDTH - 1;
            vm.clip[3] = MRE_HEIGHT - 1;
            return 0;
        case API_graphic_get_character_height: case API_graphic_get_character_height_ex:
        case API_graphic_get_string_height: return 16;
        case API_graphic_get_string_baseline: return 13;
        case API_graphic_set_font: case API_font_set_font_size: return 0;
        case API_graphic_get_character_width: return *glyph(a[0]) + 1;
        case API_graphic_get_string_width: return text(NULL, 0, 0, a[0], 65536);
        case API_graphic_setcolor: vm.foreground = read32(a[0]) & 65535; return 0;
        case API_graphic_rect: case API_graphic_fill_rect: case API_graphic_line:
        case API_graphic_textout: case API_graphic_set_pixel: case API_graphic_get_pixel:
            l = buffer(a[0]);
            break;
        default: break;
    }
    if (!l) return -1;
    switch (id) {
        case API_graphic_fill_rect: case API_graphic_rect:
            rectangle(l, a[1], a[2], a[3], a[4], a[5] & 65535,
                      id == API_graphic_rect ? -1 : (int)(a[6] & 65535));
            break;
        case API_graphic_rect_ex: case API_graphic_fill_rect_ex:
            rectangle(l, a[1], a[2], a[3], a[4], vm.foreground,
                      id == API_graphic_rect_ex ? -1 : (int)vm.foreground);
            break;
        case API_graphic_line: case API_graphic_line_ex:
            line(l, a[1], a[2], a[3], a[4], id == API_graphic_line ? a[5] : vm.foreground);
            break;
        case API_graphic_set_pixel: case API_graphic_set_pixel_ex:
            point(l, a[1], a[2], id == API_graphic_set_pixel ? a[3] : vm.foreground);
            break;
        case API_graphic_get_pixel:
            if (a[1] >= (uint32_t)l->width || a[2] >= (uint32_t)l->height) return 0;
            return read16(position(l, a[1], a[2]));
        case API_graphic_textout_to_layer: case API_graphic_textout_to_layer_by_baseline:
            text(l, a[1], a[2], a[3], a[4]);
            break;
        case API_graphic_textout: {
            uint32_t color = vm.foreground;
            vm.foreground = a[5] & 65535;
            text(l, a[1], a[2], a[3], a[4]);
            vm.foreground = color;
            break;
        }
        default: return -1;
    }
    return 0;
}
