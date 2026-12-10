// SPDX-License-Identifier: GPL-3.0-only
#include "panel.h"

// GC9107 and ST7735 both expose column/row windows and RGB565 RAM writes.
static uint32_t pixels[128 * 128];
static unsigned generation;
static unsigned x0, x1 = 127, y0, y1 = 127, x, y;
static unsigned command, count, word;

static unsigned left, top;
void panel_origin(unsigned x_offset, unsigned y_offset) {
    left = x_offset;
    top = y_offset;
}

void panel_byte(int data, uint8_t value) {
    if (!data) {
        command = value;
        count = word = 0;
        if (command == 0x2c) { x = x0; y = y0; }
        return;
    }
    if (command == 0x2a || command == 0x2b) {
        if (count >= 4) return;
        word = (word << 8) | value;
        if (++count == 4) {
            if (command == 0x2a) { x0 = word >> 16; x1 = word & 65535; }
            else { y0 = word >> 16; y1 = word & 65535; }
        }
    } else if (command == 0x2c || command == 0x3c) {
        if (!count) { word = value << 8; count = 1; return; }
        word |= value;
        count = 0;
        if (x - left < 128 && y - top < 128) {
            unsigned r = word >> 11, g = (word >> 5) & 63, b = word & 31;
            pixels[(y - top) * 128 + x - left] = 0xff000000 | ((b << 3 | b >> 2) << 16)
                    | ((g << 2 | g >> 4) << 8) | (r << 3 | r >> 2);
            generation++;
        }
        if (++x > x1) { x = x0; if (++y > y1) y = y0; }
    }
}

uint32_t *board_pixels(void) { return pixels; }
unsigned board_generation(void) { return generation; }
