// SPDX-License-Identifier: GPL-3.0-only
#include <stdbool.h>
#include <stdint.h>
#include <stdatomic.h>
#include <stddef.h>

static bool system_directory(unsigned, void *);
#define FRONTEND_ENVIRONMENT system_directory
#define JNI_METHOD(n) Java_io_github_eriark_abyssme_spmp8000_SpmpCore_##n
#define CORE_TAG "AbyssSPMP"
#define FRONTEND_XRGB8888
#define FRONTEND_FRAME_PERIOD_NS 33333333LL
enum { MAX_W = 640, MAX_H = 480, RATE = 22050 };
static int lcd_width = 320, lcd_height = 240;
static atomic_int geometry = (320 << 16) | 240;
static void present(const void *, unsigned, unsigned, size_t);
#define W lcd_width
#define H lcd_height
#define FRONTEND_PIXEL_CAPACITY (MAX_W * MAX_H)
#define FRONTEND_VIDEO present
#include "../../handheld/native/frontend.h"
#define STATE_MAGIC "SPM8STAT"
#define STATE_PREFIX_SIZE 8
#define STATE_FILENAME "slot.spmpstate"
#include "../../handheld/native/lz4-checkpoint.h"

static bool system_directory(unsigned cmd, void *data) {
    static char directory[4096];
    if (cmd != 9 || !save_dir) return false;
    if (snprintf(directory, sizeof(directory), "%s/../../system", save_dir) >= sizeof(directory)) return false;
    *(const char **)data = directory;
    return true;
}

static void present(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data || !w || !h || w > MAX_W || h > MAX_H || pitch < w * sizeof(uint32_t)) return;
    pthread_mutex_lock(&frame_lock);
    for (unsigned y = 0; y < h; ++y) {
        const uint32_t *row = (const uint32_t *)((const char *)data + y * pitch);
        for (unsigned x = 0; x < w; ++x) pixels[y * w + x] = 0xff000000u | row[x];
    }
    lcd_width = (int)w;
    lcd_height = (int)h;
    atomic_store(&geometry, (w << 16) | h);
    fresh = true;
    pthread_mutex_unlock(&frame_lock);
}

JNIEXPORT jint JNICALL JNI_METHOD(geometry)(JNIEnv *env, jclass cls) {
    return atomic_load(&geometry);
}
