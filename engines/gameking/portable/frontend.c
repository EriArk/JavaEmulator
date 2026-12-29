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

static bool restore_checkpoint(const void *data, size_t size) {
    if (!pocket_is_early_handheld()) return retro_unserialize(data, size);
    // checkpoint.h holds core_lock. A frame submitted before a successful
    // rewind must not reach the screen or its FPS counter after resume.
    pthread_mutex_lock(&frame_lock);
    bool restored = retro_unserialize(data, size);
    if (restored) fresh = false;
    pthread_mutex_unlock(&frame_lock);
    return restored;
}

#define FRONTEND_STATE_FILE "slot.pocketstate"
#define retro_unserialize restore_checkpoint
#include "../../handheld/native/checkpoint.h"
#undef retro_unserialize

// Keep a tap visible through a scan and a release between two taps.
// The Leapster ADC and Game.com matrix use different coordinates and timing.
static pthread_mutex_t pen_lock = PTHREAD_MUTEX_INITIALIZER;
static int pen_events[64], pen_head, pen_count, pen_hold, pen_cell;
static bool leapster_panel;
static atomic_int display_slot;
static char fault_message[144]; // protected by frame_lock

static bool load_image(const char *path) {
    atomic_store(&pending_paddle, -1);
    atomic_store(&display_slot, 0);
    const bool loaded = pocket_open_with_saves(path, save_dir, &screen_width, &screen_height);
    pthread_mutex_lock(&pen_lock);
    leapster_panel = loaded && pocket_is_leapster();
    pen_head = pen_count = pen_hold = 0;
    pen_cell = -1;
    pthread_mutex_unlock(&pen_lock);
    return loaded;
}
static bool flush_image(void) {
    const bool ok = pocket_flush();
    if (!ok && atomic_load(&stopping) && pocket_is_leapster())
        __android_log_print(ANDROID_LOG_ERROR, CORE_TAG, "Could not preserve Leapster settings or saves");
    return ok;
}
static void release_image(void) {
    pocket_close();
    atomic_store(&display_slot, 0);
    pthread_mutex_lock(&frame_lock);
    fault_message[0] = 0;
    fresh = false;
    pthread_mutex_unlock(&frame_lock);
}

JNIEXPORT jstring JNICALL JNI_METHOD(error)(JNIEnv *env, jclass cls) {
    char message[sizeof(fault_message)];
    pthread_mutex_lock(&frame_lock);
    memcpy(message, fault_message, sizeof(message));
    pthread_mutex_unlock(&frame_lock);
    return message[0] ? (*env)->NewStringUTF(env, message) : NULL;
}

JNIEXPORT jint JNICALL JNI_METHOD(displaySlot)(JNIEnv *env, jclass cls) {
    return atomic_load(&display_slot);
}
JNIEXPORT void JNICALL JNI_METHOD(pen)(JNIEnv *env, jclass cls, jint cell) {
    pthread_mutex_lock(&pen_lock);
    if (leapster_panel) {
        if (cell < 0 || cell > 0x9f9f || (cell & 255) >= 160) cell = -1;
    } else if (cell < 0 || cell > 0x9c || (cell & 15) > 12) cell = -1;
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
        pen_hold = next < 0 ? (leapster_panel ? 8 : 2) : pen_cell < 0 ? (leapster_panel ? 6 : 5) : 1;
        pen_cell = next;
        if (!leapster_panel) pocket_pen(pen_cell);
    }
    // A checkpoint can contain a previous touch. Sample the current panel
    // every frame so a restored press cannot stick after the player lets go.
    if (leapster_panel) pocket_pen(pen_cell);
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
    const char *reason = pocket_fault_detail(&address, &opcode);
    if (reason) {
        pthread_mutex_lock(&frame_lock);
        if (pocket_is_leapster())
            snprintf(fault_message, sizeof(fault_message),
                     "Leapster stopped at byte 0x%08x (%s, instruction 0x%08x).", address, reason, opcode);
        else
            snprintf(fault_message, sizeof(fault_message),
                     "V.Smile stopped at word 0x%06x (%s 0x%04x).", address, reason, opcode);
        pthread_mutex_unlock(&frame_lock);
        atomic_store(&paused, true);
        return;
    }
    // Only completed frames set fresh for HandheldScreen and the shared FPS counter.
    atomic_store(&display_slot, pocket_slot());
    video(frame, W, H, W * sizeof(*frame));
    pcm(stereo, RATE / 60);
}
