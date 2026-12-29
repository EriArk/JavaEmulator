/* SPDX-License-Identifier: GPL-3.0-only */
#include "pocket.h"
#include <stdatomic.h>

static unsigned screen_width, screen_height;
static atomic_int pending_paddle = -1;

#define W screen_width
#define H screen_height
#define FRONTEND_PIXEL_CAPACITY (493 * 360)
#define FRONTEND_DIRECT_CORE
#define FRONTEND_XRGB8888
#define FRONTEND_FLASH_IMAGE
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_gameking_PocketCore_##name
#define CORE_TAG "AbyssPocket"
enum { RATE = 48000 };
#include "../../handheld/native/frontend.h"

#define FRONTEND_STATE_FILE "slot.pocketstate"
#include "../../handheld/native/checkpoint.h"

// The Game.com matrix is scanned over several frames. Keep a tap visible
// through a scan and keep a release between two taps, even on a fast phone.
static pthread_mutex_t pen_lock = PTHREAD_MUTEX_INITIALIZER;
static int pen_events[64], pen_head, pen_count, pen_hold, pen_cell;
static atomic_int display_slot;
static atomic_int_fast64_t fault = -1;

static bool load_image(const char *path) {
    atomic_store(&fault, -1);
    atomic_store(&pending_paddle, -1);
    atomic_store(&display_slot, 0);
    pthread_mutex_lock(&pen_lock);
    pen_head = pen_count = pen_hold = 0;
    pen_cell = -1;
    pthread_mutex_unlock(&pen_lock);
    return pocket_open_with_saves(path, save_dir, &screen_width, &screen_height);
}
static bool flush_image(void) { return pocket_flush(); }
static void release_image(void) {
    pocket_close();
    atomic_store(&display_slot, 0);
    atomic_store(&fault, -1);
    pthread_mutex_lock(&frame_lock);
    fresh = false;
    pthread_mutex_unlock(&frame_lock);
}

JNIEXPORT jstring JNICALL JNI_METHOD(error)(JNIEnv *env, jclass cls) {
    const int64_t value = atomic_load(&fault);
    if (value < 0) return NULL;
    char message[96];
    snprintf(message, sizeof(message), "V.Smile stopped at word 0x%06x (unsupported opcode 0x%04x).",
             (unsigned)(value >> 16), (unsigned)(value & 0xffff));
    return (*env)->NewStringUTF(env, message);
}

JNIEXPORT jint JNICALL JNI_METHOD(displaySlot)(JNIEnv *env, jclass cls) {
    return atomic_load(&display_slot);
}
JNIEXPORT void JNICALL JNI_METHOD(pen)(JNIEnv *env, jclass cls, jint cell) {
    if (cell < 0 || cell > 0x9c || (cell & 15) > 12) cell = -1;
    pthread_mutex_lock(&pen_lock);
    int last = (pen_head + pen_count + 63) % 64;
    if (pen_count == 64 || (pen_count && ((pen_events[last] < 0) == (cell < 0))))
        pen_events[last] = cell;
    else {
        pen_events[(pen_head + pen_count) % 64] = cell;
        ++pen_count;
    }
    pthread_mutex_unlock(&pen_lock);
}
static void poll_pen(void) {
    pthread_mutex_lock(&pen_lock);
    if (pen_hold) --pen_hold;
    if (!pen_hold && pen_count) {
        int next = pen_events[pen_head];
        pen_head = (pen_head + 1) % 64;
        --pen_count;
        pen_hold = next < 0 ? 2 : pen_cell < 0 ? 5 : 1;
        pen_cell = next;
        pocket_pen(pen_cell);
    }
    pthread_mutex_unlock(&pen_lock);
}

JNIEXPORT void JNICALL JNI_METHOD(paddle)(JNIEnv *env, jclass cls, jint position) {
    if (position >= 0 && position <= 255) atomic_store(&pending_paddle, position);
}

static void run_machine_frame(void) {
    static uint32_t frame[FRONTEND_PIXEL_CAPACITY];
    static int16_t stereo[2 * RATE / 60];
    poll();
    int position = atomic_exchange(&pending_paddle, -1);
    if (position >= 0) pocket_paddle(position);
    if (pocket_uses_pen()) poll_pen();
    pocket_frame(polled_buttons, frame, stereo);
    unsigned address, opcode;
    if (pocket_fault(&address, &opcode)) {
        atomic_store(&fault, ((int64_t)address << 16) | opcode);
        atomic_store(&paused, true);
        return;
    }
    // Only completed frames set fresh for HandheldScreen and the shared FPS counter.
    atomic_store(&display_slot, pocket_slot());
    video(frame, W, H, W * sizeof(*frame));
    pcm(stereo, RATE / 60);
}
