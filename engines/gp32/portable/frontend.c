/* SPDX-License-Identifier: GPL-3.0-only */
#include "machine.h"

enum { W = GP_WIDTH, H = GP_HEIGHT, RATE = 44100 };
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_DIRECT_CORE
#define FRONTEND_XRGB8888
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_gp32_Gp32Core_##name
#define CORE_TAG "AbyssGP32"
#include "../../handheld/native/frontend.h"
#define FRONTEND_STATE_FILE "slot.gp32portable"
#include "../../handheld/native/checkpoint.h"

static bool load_image(const char *path) { return gp_open(path, save_dir); }
static bool flush_image(void) { return card_flush(); }
static void release_image(void) { gp_close(); }

static void run_machine_frame(void) {
    static uint32_t frame[W * H];
    static int16_t stereo[2 * GP_SAMPLES];
    poll();
    gp_frame(polled_buttons, frame, stereo);
    video(frame, W, H, W * sizeof(*frame));
    pcm(stereo, GP_SAMPLES);
}
