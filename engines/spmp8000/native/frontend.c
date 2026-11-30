// SPDX-License-Identifier: GPL-3.0-only
#include <stdbool.h>
#include <stdint.h>
#include <stddef.h>

static bool system_directory(unsigned, void *);
#define FRONTEND_ENVIRONMENT system_directory
#define JNI_METHOD(n) Java_io_github_eriark_abyssme_spmp8000_SpmpCore_##n
#define CORE_TAG "AbyssSPMP"
#define FRONTEND_XRGB8888
#define FRONTEND_FRAME_PERIOD_NS 33333333LL
enum { W = 320, H = 240, RATE = 22050 };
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
