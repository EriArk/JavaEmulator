/* SPDX-License-Identifier: GPL-3.0-only */
#include <stdbool.h>
#include <stdint.h>
#include <stddef.h>
extern bool pico_open(const char *, const char *);
extern bool pico_flush(void);
extern void pico_close(void);
extern const uint32_t *pico_step(int);
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_picosystem_PicoCore_##name
#define CORE_TAG "AbyssPicoSystem"
#define FRONTEND_DIRECT_CORE
#define FRONTEND_XRGB8888
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_FRAME_PERIOD_NS 16000000LL
enum { W = 240, H = 240, RATE = 48000 };
#include "../../handheld/native/frontend.h"
static bool load_image(const char *path) { return pico_open(path, save_dir); }
static bool flush_image(void) { return pico_flush(); }
static void release_image(void) { pico_close(); }
void pico_pcm(const int16_t *data, size_t frames) { pcm(data, frames); }
static void run_machine_frame(void) {
    poll();
    const uint32_t *lcd = pico_step(polled_buttons);
    if (lcd) video(lcd, W, H, W * sizeof(*lcd));
}
