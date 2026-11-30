// SPDX-License-Identifier: GPL-3.0-only
#include <stdatomic.h>
#include <stdint.h>
#include <stdbool.h>
#include <stddef.h>
#include <string.h>
enum { MAX_W = 320, MAX_H = 240, RATE = 44100, KEYS = 320 };
static int lcd_width = 160, lcd_height = 80;
static atomic_int geometry = (160 << 16) | 80;
static atomic_bool held[KEYS], pending[KEYS], pen_down, pen_tap;
static uint8_t active[KEYS];
static atomic_int pen_x, pen_y;
static bool pen;
static void present(const void *, unsigned, unsigned, size_t);
static short read_input(unsigned, unsigned, unsigned, unsigned);
static void poll_keys(int);
static bool open_game(const char *, const char *);
#define JNI_METHOD(n) Java_io_github_eriark_abyssme_lavax_LavaCore_##n
#define CORE_TAG "AbyssLavaX"
#define W lcd_width
#define H lcd_height
#define FRONTEND_PIXEL_CAPACITY (MAX_W * MAX_H)
#define FRONTEND_INPUT 1
#define frontend_input read_input
#define FRONTEND_POLL poll_keys
#define FRONTEND_VIDEO present
#define FRONTEND_OPEN_CARTRIDGE open_game
#include "../../handheld/native/frontend.h"
#define STATE_MAGIC "LXST"
#define STATE_PREFIX_SIZE 8
#define STATE_INNER_HEADER_SIZE 14
#define STATE_PAYLOAD_OFFSET 6
#define STATE_FILENAME "slot.lavstate"
#include "../../handheld/native/lz4-checkpoint.h"

static bool open_game(const char *path, const char *dir) {
    for (int i = 0; i < KEYS; i++) {
        atomic_store(&held[i], false);
        atomic_store(&pending[i], false);
    }
    memset(active, 0, sizeof(active));
    atomic_store(&pen_down, false);
    atomic_store(&pen_tap, false);
    return retro_load_game(&(struct retro_game_info){.path = path});
}

static void present(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data || !w || !h || w > MAX_W || h > MAX_H || pitch < 2 * w) return;
    pthread_mutex_lock(&frame_lock);
    for (unsigned y = 0; y < h; y++) {
        const uint16_t *row = (const uint16_t *)((const char *)data + y * pitch);
        for (unsigned x = 0; x < w; x++) {
            unsigned c = row[x];
            pixels[y*w+x] = 0xff000000u | (((c >> 11) * 255 / 31) << 16)
                    | ((((c >> 5) & 63) * 255 / 63) << 8) | ((c & 31) * 255 / 31);
        }
    }
    W = (int)w;
    H = (int)h;
    atomic_store(&geometry, (w << 16) | h);
    fresh = true;
    pthread_mutex_unlock(&frame_lock);
}

static void poll_keys(int unused) {
    for (int i = 0; i < KEYS; i++) {
        if (atomic_exchange(&pending[i], false)) active[i] = 3;
        else if (active[i]) active[i]--;
    }
    bool tap = atomic_exchange(&pen_tap, false);
    pen = tap || atomic_load(&pen_down);
}
static short read_input(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port || index) return 0;
    if (device == 3 && id < KEYS) return active[id] || atomic_load(&held[id]);
    if (device == 6) {
        if (id == 0) return atomic_load(&pen_x);
        if (id == 1) return atomic_load(&pen_y);
        if (id == 2) return pen;
    }
    return 0;
}
JNIEXPORT jint JNICALL JNI_METHOD(geometry)(JNIEnv *env, jclass cls) { return atomic_load(&geometry); }
JNIEXPORT void JNICALL JNI_METHOD(key)(JNIEnv *env, jclass cls, jint id, jboolean down) {
    if (id < 0 || id >= KEYS) return;
    atomic_store(&held[id], down);
    if (down) atomic_store(&pending[id], true);
}
JNIEXPORT void JNICALL JNI_METHOD(pointer)(JNIEnv *env, jclass cls, jint x, jint y, jboolean down) {
    atomic_store(&pen_x, x);
    atomic_store(&pen_y, y);
    atomic_store(&pen_down, down);
    if (down) atomic_store(&pen_tap, true);
}
