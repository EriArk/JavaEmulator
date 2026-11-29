// SPDX-License-Identifier: GPL-3.0-only
#include "screen.h"
#include <stdio.h>
#include <stdlib.h>

int bitmap_size(Image bmp, int *width, int *height) {
    if (bmp.size < 54 || le16(bmp.bytes) != 0x4d42 || le32(bmp.bytes + 14) != 40 ||
        le16(bmp.bytes + 26) != 1 || le16(bmp.bytes + 28) != 8 || le32(bmp.bytes + 30)) return 0;
    int32_t w = (int32_t)le32(bmp.bytes + 18), h = (int32_t)le32(bmp.bytes + 22);
    uint32_t off = le32(bmp.bytes + 10);
    if (w <= 0 || w > 32767 || h <= 0 || h > 32767 || off < 54 || off > bmp.size ||
        ((w + 3u) & ~3u) * (uint64_t)h > bmp.size - off) return 0;
    *width = w;
    *height = h;
    return 1;
}

void blit(Screen *s, Image bmp, int x, int y, int w, int h, int sx, int sy, int transparent) {
    int bw, bh;
    if (!bitmap_size(bmp, &bw, &bh)) return;
    uint32_t off = le32(bmp.bytes + 10), pitch = (bw + 3u) & ~3u;
    for (int row = 0; row < HEIGHT; row++) {
        int64_t dy = (int64_t)row - y, by = dy + sy;
        if (dy < 0 || dy >= h || by < 0 || by >= bh) continue;
        for (int col = 0; col < WIDTH; col++) {
            int64_t dx = (int64_t)col - x, bx = dx + sx;
            if (dx < 0 || dx >= w || bx < 0 || bx >= bw) continue;
            unsigned color = 54 + 4 * bmp.bytes[off + (bh - 1 - by) * pitch + bx];
            if (color + 4 > off) continue;
            if (transparent && bmp.bytes[color] == 255 && bmp.bytes[color+1] == 0 &&
                bmp.bytes[color+2] == 255) continue;
            uint8_t *pixel = s->pixels[row][col];
            pixel[0] = bmp.bytes[color + 2]; pixel[1] = bmp.bytes[color + 1]; pixel[2] = bmp.bytes[color];
        }
    }
}

void draw_rect(Screen *s, int x, int y, int w, int h, uint32_t frame, uint32_t fill, unsigned flags) {
    for (int row = y < 0 ? 0 : y; row < HEIGHT && row < y + h; row++) {
        for (int col = x < 0 ? 0 : x; col < WIDTH && col < x + w; col++) {
            int edge = (flags & 1) && (row == y || row == y+h-1 || col == x || col == x+w-1);
            if (!edge && !(flags & 2)) continue;
            uint32_t rgb = edge ? frame : fill;
            uint8_t *pixel = s->pixels[row][col];
            pixel[0] = rgb >> 24; pixel[1] = rgb >> 16; pixel[2] = rgb >> 8;
        }
    }
}

int write_screen(const Screen *s, const char *path) {
    FILE *out = fopen(path, "wb");
    if (!out) return 0;
    int ok = fprintf(out, "P6\n%d %d\n255\n", WIDTH, HEIGHT) > 0 &&
        fwrite(s->pixels, 1, sizeof(s->pixels), out) == sizeof(s->pixels);
    return fclose(out) == 0 && ok;
}

void draw_line(Screen *s, int x, int y, int ex, int ey, uint32_t color) {
    int dx = abs(ex - x), dy = -abs(ey - y);
    int step_x = x < ex ? 1 : -1, step_y = y < ey ? 1 : -1, error = dx + dy;
    for (;;) {
        if (x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT) {
            uint8_t *p = s->pixels[y][x];
            p[0] = color >> 24; p[1] = color >> 16; p[2] = color >> 8;
        }
        if (x == ex && y == ey) break;
        int twice = 2 * error;
        if (twice >= dy) { error += dy; x += step_x; }
        if (twice <= dx) { error += dx; y += step_y; }
    }
}
