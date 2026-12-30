/* SPDX-License-Identifier: GPL-3.0-only */
#include "vm.h"
enum { W = MRE_WIDTH, H = MRE_HEIGHT, RATE = 44100 };
#define FRONTEND_DIRECT_CORE
#define FRONTEND_FRAME_PERIOD_NS 33333333LL
#define FRONTEND_OPEN_CARTRIDGE start_game
#define FRONTEND_CLOSE_CARTRIDGE close_game
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_mre_MreCore_##name
#define CORE_TAG "AbyssMRE"
static bool start_game(const char *path, const char *saves);
static void close_game(void);
#include "../../handheld/native/frontend.h"

// Callbacks can redraw the whole screen. Keep ARM execution off the UI
// thread and coalesce consecutive pointer moves without dropping taps.
enum { QUEUE = 64, CAPACITY = 2 * QUEUE };
typedef struct { int event, x, y; bool pen; } Input;
typedef struct { int key; bool pen, refused; } Press;
static Input inputs[CAPACITY];
static Press pressed[QUEUE];
static unsigned head, count, presses;
static pthread_mutex_t queue_lock = PTHREAD_MUTEX_INITIALIZER;

static void clear_input(void) {
    pthread_mutex_lock(&queue_lock);
    head = count = presses = 0;
    pthread_mutex_unlock(&queue_lock);
}

static bool down(Input event) {
    return event.event == (event.pen ? 1 : 2);
}

static void dispatch(Input input) {
    if (input.pen) mre_pen(input.event, input.x, input.y);
    else if (input.event) mre_key(input.event, input.x);
}

// The session worker holds core_lock. The machine slot stores guest RAM but
// not the FIFO. Finish releases for already delivered presses before saving
// or a cold load can leave the guest holding a key or the pen indefinitely.
static bool snapshot(void *data, size_t bytes) {
    if (atomic_load(&paused)) {
        Input pending[CAPACITY];
        unsigned n = 0;
        int balance = 0;
        pthread_mutex_lock(&queue_lock);
        // Pause follows release of all controls. The suffix beginning with
        // the first new press must consist entirely of paired taps. Never
        // consume part of a tap or move its release ahead of an older one.
        for (unsigned i = 0; i < count; ++i) {
            Input e = inputs[(head + i) % CAPACITY];
            if (n == i && !down(e)) pending[n++] = e;
            else if (e.event != 3) balance += down(e) ? 1 : -1;
        }
        if (presses || balance) {
            pthread_mutex_unlock(&queue_lock);
            return false;
        }
        head = (head + n) % CAPACITY;
        count -= n;
        pthread_mutex_unlock(&queue_lock);
        // No callback on the UI thread, under queue_lock or with a timer tick.
        for (unsigned i = 0; i < n; ++i) dispatch(pending[i]);
    }
    return retro_serialize(data, bytes);
}

static bool restore(const void *data, size_t bytes) {
    if (!retro_unserialize(data, bytes)) return false;
    clear_input();
    // Replace any queued pre-load frame without ticking the restored machine.
    video(vm.frame, W, H, W * sizeof(*vm.frame));
    return true;
}

#define FRONTEND_STATE_FILE "slot.mrestate"
#define retro_serialize snapshot
#define retro_unserialize restore
#include "../../handheld/native/checkpoint.h"
#undef retro_unserialize
#undef retro_serialize

static void close_game(void) {
    mre_close();
    if (*mre_error()) core_log(3, "%s", mre_error());
}

static bool start_game(const char *path, const char *saves) {
    clear_input();
    bool ok = mre_open(path, saves);
    if (!ok) core_log(3, "%s", mre_error());
    return ok;
}

// Under queue_lock, track the producer's presses, including undelivered ones.
// Beyond 64 entries only a matching release can append, once per accepted
// press. Refused presses suppress their moves and release even after a drain.
static bool admit(Input event) {
    bool room = count < QUEUE;
    bool up = event.event == (event.pen ? 2 : 1);
    for (unsigned i = 0; i < presses; ++i) {
        Press p = pressed[i];
        if (p.pen != event.pen || (!p.pen && p.key != event.x)) continue;
        if (up) pressed[i] = pressed[--presses];
        return !p.refused && (room || up);
    }
    if (down(event)) {
        if (presses == QUEUE) return false;
        pressed[presses++] = (Press){event.x, event.pen, !room};
    }
    return room;
}

static void enqueue(Input event) {
    pthread_mutex_lock(&queue_lock);
    unsigned last = (head + count + CAPACITY - 1) % CAPACITY;
    if (event.pen && event.event == 3 && count && inputs[last].pen && inputs[last].event == 3)
        inputs[last] = event;
    else if (admit(event)) inputs[(head + count++) % CAPACITY] = event;
    pthread_mutex_unlock(&queue_lock);
}

JNIEXPORT void JNICALL JNI_METHOD(key)(JNIEnv *env, jclass cls, jint code, jboolean down) {
    enqueue((Input){down ? 2 : 1, code, 0, false});
}

JNIEXPORT void JNICALL JNI_METHOD(pen)(JNIEnv *env, jclass cls, jint event, jint x, jint y) {
    if (event > 0 && event <= 3 && x >= 0 && y >= 0 && x < W && y < H)
        enqueue((Input){event, x, y, true});
}

static void run_machine_frame(void) {
    static uint16_t rgb[W * H];
    static int16_t samples[2 * MRE_SAMPLES];
    pthread_mutex_lock(&queue_lock);
    Input input = {0};
    if (count) {
        input = inputs[head];
        head = (head + 1) % CAPACITY;
        --count;
    }
    pthread_mutex_unlock(&queue_lock);
    dispatch(input);
    if (!mre_frame(rgb, samples)) {
        if (*mre_error()) core_log(3, "%s", mre_error());
        atomic_store(&exited, true);
        return;
    }
    video(rgb, W, H, W * sizeof(*rgb));
    pcm(samples, MRE_SAMPLES);
}
