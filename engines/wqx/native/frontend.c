// SPDX-License-Identifier: GPL-3.0-only
#include <jni.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdatomic.h>
#include <limits.h>
#include <stdio.h>
#include <string.h>

enum { W = 160, H = 80, RATE = 44100, KEY_COUNT = 600 };
static char sysdir[PATH_MAX];
typedef void (*keyboard_fn)(bool, unsigned, uint32_t, uint16_t);
static keyboard_fn keyboard;
static atomic_bool held[KEY_COUNT], tapped[KEY_COUNT];
static bool active[KEY_COUNT];
static unsigned char ticks[KEY_COUNT];

static bool wqx_environment(unsigned cmd, void *data) {
    if (cmd == 9) { *(const char **)data = sysdir; return true; }
    if (cmd == 12) { keyboard = *(keyboard_fn *)data; return true; }
    return false;
}

static void poll_keyboard(int buttons) {
    if (!keyboard) return;
    for (unsigned i = 0; i < KEY_COUNT; i++) {
        if (atomic_exchange(&tapped[i], false)) ticks[i] = 4;
        bool down = atomic_load(&held[i]) || ticks[i];
        if (ticks[i]) --ticks[i];
        if (down == active[i]) continue;
        keyboard(down, i, 0, 0);
        active[i] = down;
    }
}

#define JNI_METHOD(n) Java_io_github_eriark_abyssme_wqx_WqxCore_##n
#define CORE_TAG "AbyssWQX"
#define FRONTEND_ENVIRONMENT wqx_environment
#define FRONTEND_POLL poll_keyboard
#define FRONTEND_FRAME_PERIOD_NS 33333333LL
#define FRONTEND_XRGB8888
#include "../../handheld/native/frontend.h"
#define FRONTEND_STATE_FILE "slot.wqxstate"
#include "../../handheld/native/checkpoint.h"

JNIEXPORT void JNICALL JNI_METHOD(system)(JNIEnv *env, jclass cls, jstring path) {
    const char *dir = (*env)->GetStringUTFChars(env, path, NULL);
    if (!dir) return;
    snprintf(sysdir, sizeof(sysdir), "%s", dir);
    (*env)->ReleaseStringUTFChars(env, path, dir);
    memset(ticks, 0, sizeof(ticks));
    memset(active, 0, sizeof(active));
    for (unsigned i = 0; i < KEY_COUNT; i++) {
        atomic_store(&held[i], false);
        atomic_store(&tapped[i], false);
    }
}

JNIEXPORT void JNICALL JNI_METHOD(key)(JNIEnv *env, jclass cls, jint id, jboolean down) {
    if (id < 0 || id >= KEY_COUNT) return;
    atomic_store(&held[id], down);
    if (down) atomic_store(&tapped[id], true);
}
