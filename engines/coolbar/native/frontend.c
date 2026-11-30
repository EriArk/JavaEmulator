// SPDX-License-Identifier: GPL-3.0-only
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stddef.h>

static int lcd_width = 240, lcd_height = 400;
static atomic_int geometry = (240 << 16) | 400;
static atomic_int digits, pending_digits, pen_x, pen_y;
static atomic_bool pen_down, pending_pen;
static int active_digits, active_x, active_y;
static bool active_pen;
static int pen_ticks;
static void render_lcd(const void *, unsigned, unsigned, size_t);
static short handset_input(unsigned, unsigned, unsigned, unsigned);
static void poll_handset(int);
static bool open_handset(const char *, const char *);
#define FRONTEND_OPEN_CARTRIDGE open_handset

#define JNI_METHOD(n) Java_io_github_eriark_abyssme_coolbar_CoolbarCore_##n
#define CORE_TAG "AbyssCoolbar"
#define W lcd_width
#define H lcd_height
enum { RATE = 44100, MAX_SIDE = 400 };
#define FRONTEND_PIXEL_CAPACITY (MAX_SIDE * MAX_SIDE)
#define FRONTEND_XRGB8888
#define FRONTEND_INPUT 1
#define frontend_input handset_input
#define FRONTEND_POLL poll_handset
#define FRONTEND_VIDEO render_lcd
#include "../../handheld/native/frontend.h"
#define STATE_MAGIC "CBARSTAT"
#define STATE_FILENAME "slot.cbestate"
#include "../../handheld/native/lz4-checkpoint.h"

static bool open_handset(const char *path, const char *directory) {
    atomic_store(&geometry, (240 << 16) | 400);
    lcd_width = 240;
    lcd_height = 400;
    memset(pixels, 0, sizeof(pixels));
    pen_ticks = 0;
    atomic_store(&digits, 0);
    atomic_store(&pending_digits, 0);
    atomic_store(&pen_x, 0);
    atomic_store(&pen_y, 0);
    atomic_store(&pending_pen, false);
    atomic_store(&pen_down, false);
    return retro_load_game(&(struct retro_game_info){.path = path});
}
static void render_lcd(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data || !w || !h || w > MAX_SIDE || h > MAX_SIDE || pitch < w * sizeof(uint32_t)) return;
    pthread_mutex_lock(&frame_lock);
    bool changed = w != (unsigned)W || h != (unsigned)H;
    for (unsigned y = 0; y < h; y++) {
        const char *row = (const char *)data + y * pitch;
        uint32_t *dest = pixels + y * w;
        if (changed || memcmp(dest, row, w * sizeof(*dest))) {
            memcpy(dest, row, w * sizeof(*dest));
            changed = true;
        }
    }
    W = (int)w;
    H = (int)h;
    atomic_store(&geometry, (w << 16) | h);
    fresh |= changed;
    pthread_mutex_unlock(&frame_lock);
}
static void poll_handset(int unused) {
    active_digits = atomic_load(&digits) | atomic_exchange(&pending_digits, 0);
    // The core polls at 60 Hz but handset code samples its pointer at 10 Hz.
    if (atomic_exchange(&pending_pen, false)) pen_ticks = 6;
    active_pen = pen_ticks > 0 || atomic_load(&pen_down);
    if (pen_ticks > 0) --pen_ticks;
    active_x = atomic_load(&pen_x);
    active_y = atomic_load(&pen_y);
}
static short handset_input(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port || index) return 0;
    if (device == 1 && id < 16) return (polled_buttons >> id) & 1;
    if (device == 3 && id >= '0' && id <= '9') return (active_digits >> (id - '0')) & 1;
    if (device == 6) {
        if (id == 0) return active_x;
        if (id == 1) return active_y;
        if (id == 2) return active_pen;
    }
    return 0;
}
JNIEXPORT jint JNICALL JNI_METHOD(geometry)(JNIEnv *env, jclass cls) { return atomic_load(&geometry); }
JNIEXPORT void JNICALL JNI_METHOD(digit)(JNIEnv *env, jclass cls, jint id, jboolean down) {
    if (id < 0 || id > 9) return;
    if (down) {
        atomic_fetch_or(&digits, 1 << id);
        atomic_fetch_or(&pending_digits, 1 << id);
    } else atomic_fetch_and(&digits, ~(1 << id));
}
JNIEXPORT void JNICALL JNI_METHOD(pointer)(JNIEnv *env, jclass cls, jint x, jint y, jboolean down) {
    if (down) {
        atomic_store(&pen_x, x);
        atomic_store(&pen_y, y);
        if (!atomic_exchange(&pen_down, true)) atomic_store(&pending_pen, true);
    } else atomic_store(&pen_down, false);
}
