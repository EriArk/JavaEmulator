/* SPDX-License-Identifier: GPL-3.0-only */
#include <stdbool.h>
#include <stdint.h>
#include <stddef.h>
#include <jni.h>
extern bool pico_open(const char *, const char *, const uint8_t *);
static bool open_with_boot(JNIEnv *env, const char *game, const char *dir, jbyteArray image) {
    uint8_t boot[16384];
    if (!image || (*env)->GetArrayLength(env, image) != sizeof(boot)) return false;
    (*env)->GetByteArrayRegion(env, image, 0, sizeof(boot), (jbyte *)boot);
    return !(*env)->ExceptionCheck(env) && pico_open(game, dir, boot);
}
#define FRONTEND_IMAGE_WITH_BOOT open_with_boot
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
static bool flush_image(void) { return pico_flush(); }
static void release_image(void) { pico_close(); }
void pico_pcm(const int16_t *data, size_t frames) { pcm(data, frames); }
static void run_machine_frame(void) {
    poll();
    const uint32_t *lcd = pico_step(polled_buttons);
    if (lcd) video(lcd, W, H, W * sizeof(*lcd));
}
