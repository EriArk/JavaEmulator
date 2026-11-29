// SPDX-License-Identifier: GPL-3.0-only
#ifndef ABYSS_BREW_SCREEN_H
#define ABYSS_BREW_SCREEN_H
#include "resources.h"
enum { WIDTH = 240, HEIGHT = 320 };
typedef struct {
    uint8_t pixels[HEIGHT][WIDTH][3];
} Screen;
int bitmap_size(Image image, int *width, int *height);
void blit(Screen *s, Image image, int x, int y, int w, int h, int sx, int sy, int transparent);
void draw_rect(Screen *s, int x, int y, int w, int h, uint32_t frame, uint32_t fill, unsigned flags);
void draw_line(Screen *s, int x, int y, int ex, int ey, uint32_t color);
int write_screen(const Screen *s, const char *path);
#endif
