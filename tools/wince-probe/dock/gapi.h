// SPDX-License-Identifier: MIT
// Dock Push display and controls for the two PocketHLE host probes.
// game.c, draw.h and the edge detector come from the original cartridge.
#include <stdint.h>

#define W 80
#define H 64
enum { DOWN=1, LEFT=2, RIGHT=4, UP=8, A=16, B=32 };
static uint8_t pixels[H][W];
#define put(i,j,c) (pixels[j][i]=(c))
#include "draw.h"

typedef struct { int16_t vk; int x, y; } Key;
typedef struct { Key key[8]; } KeyList;
typedef struct { int width, height, dx, dy, bpp, format; } Display;
_Static_assert(sizeof(KeyList) == 96 && sizeof(Display) == 24, "GAPI return ABI");

// Link directly to the IAT. Include the terminating null entry for gx.dll.
extern const struct {
    int (*open_display)(void *, unsigned);
    int (*open_input)(void);
    KeyList (*default_keys)(int);
    Display (*properties)(void);
    void *(*begin_draw)(void);
    int (*end_draw)(void);
    void *separator;
    int16_t (*key_state)(int);
} imports;
static KeyList buttons;
static Display display;

// Clang lowers a large struct assignment to this call. No target CRT.
void __aeabi_memcpy4(void *dest, const void *src, unsigned size) {
    for (unsigned i = 0; i < size; ++i)
        ((uint8_t *)dest)[i] = ((const uint8_t *)src)[i];
}

static void init(void) {
    if (!imports.open_display(0, 1) || !imports.open_input()) __builtin_trap();
    buttons = imports.default_keys(2);
    display = imports.properties();
    if (display.bpp != 16 || !(display.format & 0x80) || display.dx != 2 ||
        display.width < 2*W || display.height < 2*H || display.dy < display.width*2 ||
        (display.width | display.dy) & 3) __builtin_trap();
}

static unsigned keys(void) {
    static const unsigned bits[] = {UP, DOWN, LEFT, RIGHT, A, B};
    unsigned held = 0;
    for (int i = 0; i < 6; i++)
        if (imports.key_state(buttons.key[i].vk) < 0) held |= bits[i];
    return held;
}

static void present(void) {
    uint8_t *dst = imports.begin_draw();
    if (!dst) __builtin_trap();
    dst += (display.height/2 - H)*display.dy + display.width - 2*W;
    for (int y = 0; y < H; y++, dst += 2*display.dy) {
        uint32_t *first = (uint32_t *)dst;
        uint32_t *second = (uint32_t *)(dst + display.dy);
        for (int x = 0; x < W; x++) {
            // Match the cartridge's RGB332 to RGB565 expansion, two pixels per word.
            unsigned c = pixels[y][x];
            unsigned p = ((c & 224) << 8) | ((c & 28) << 6) | ((c & 3) << 3);
            first[x] = second[x] = p | (p << 16);
        }
    }
    if (!imports.end_draw()) __builtin_trap();
}
