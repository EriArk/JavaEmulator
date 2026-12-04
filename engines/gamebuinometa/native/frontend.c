// SPDX-License-Identifier: GPL-3.0-only
#include <stdbool.h>
#include <stdint.h>
extern bool meta_open(const char *, const char *);
extern bool meta_flush(void);
extern void meta_close(void);
extern const uint16_t *meta_frame(uint8_t mask, int16_t *mono);
#ifdef ABYSS_TINY_ARCADE
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_tinyarcade_TinyCore_##name
#define CORE_TAG "AbyssTinyArcade"
enum { W = 96, H = 64, RATE = 48000 };
#else
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_gamebuinometa_MetaCore_##name
#define CORE_TAG "AbyssGamebuinoMeta"
enum { W = 160, H = 128, RATE = 48000 };
#endif
#define FRONTEND_DIRECT_CORE
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_FRAME_PERIOD_NS 16742706LL
#include "../../handheld/native/frontend.h"
static bool load_image(const char *path) { return meta_open(path, save_dir); }
static bool flush_image(void) { return meta_flush(); }
static void release_image(void) { meta_close(); }
static void run_machine_frame(void) {
    static const int ids[] = {5,6,7,4,8,0,3,2}; // down, left, right, up, A, B, menu, home
    poll();
    uint8_t held = 0;
    for (int i = 0; i < 8; i++) if (polled_buttons & (1 << ids[i])) held |= 1 << i;
    int16_t mono[804], stereo[1608];
    const uint16_t *screen = meta_frame(held,mono);
    if (screen) video(screen,W,H,W * sizeof(*screen));
    for (int i = 0; i < 804; i++) stereo[2*i] = stereo[2*i+1] = mono[i];
    pcm(stereo,804);
}
