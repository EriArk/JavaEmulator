/* SPDX-License-Identifier: GPL-3.0-only */
// Linux only. Compile the actual adapter and step the runner one frame at a time.
#include <assert.h>
#include FRONTEND
#ifdef NDEBUG
#error This probe requires assertions
#endif

_Static_assert(QUEUE == 64, "Update the boundary cases if the admission limit changes");
#define DOWN(k) ((Input){2, (k), 0, false})
#define UP(k)   ((Input){1, (k), 0, false})
#define PEN(e, x, y) ((Input){(e), (x), (y), true})

Machine vm;
static Input expected[256], observed[256];
static unsigned sent, received, failures, ticks;

bool mre_open(const char *file, const char *saves) { return true; }
const char *mre_error(void) { return ""; }
bool mre_frame(uint16_t *rgb, int16_t *samples) { ++ticks; return true; }
bool retro_unserialize(const void *data, size_t bytes) {
    assert(bytes == 1);
    return *(const unsigned char *)data != 0;
}

static void record(Input e) {
    assert(received < 256 && pthread_mutex_trylock(&queue_lock) == 0);
    pthread_mutex_unlock(&queue_lock);
    observed[received++] = e;
}

void mre_key(unsigned event, int key) { record(((Input){event, key, 0, false})); }
void mre_pen(unsigned event, int x, int y) { record(PEN(event, x, y)); }

// post() alone is for invalid, superseded or deliberately refused input.
static void post(Input e) {
    if (e.pen) JNI_METHOD(pen)(NULL, NULL, e.event, e.x, e.y);
    else JNI_METHOD(key)(NULL, NULL, e.x, e.event == 2);
    assert(count <= sizeof(inputs) / sizeof(inputs[0]));
}

static void send(Input e) {
    assert(sent < 256);
    expected[sent++] = e;
    post(e);
}

static void taps(unsigned n) {
    while (n--) { send(DOWN('5')); send(UP('5')); }
}

static void step(unsigned frames) {
    assert(!atomic_load(&paused));
    while (frames--) {
        unsigned before = received, pending = count, frame = ticks;
        run_machine_frame();
        assert(ticks == frame + 1 && received == before + (pending != 0));
    }
}

static void load_paused(unsigned char valid) {
    unsigned pending = count, frame = ticks;
    assert(atomic_load(&paused));
    pthread_mutex_lock(&core_lock);
    bool ok = frontend_unserialize(restore, &valid, 1);
    pthread_mutex_unlock(&core_lock);
    assert(ok == !!valid && ticks == frame && count == (valid ? 0 : pending));
    if (ok) assert(fresh && pixels[0] == 0xff00ff00u);
}

static void begin(void) {
    assert(start_game("test", "test") && count == 0);
    JNI_METHOD(pause)(NULL, NULL, false);
    sent = received = 0;
}

static void check(const char *name) {
    step(count + 1); // Also check a neutral frame after the last callback.
    assert(count == 0);
    unsigned i = 0;
    while (i < sent && i < received) {
        Input a = expected[i], b = observed[i];
        if (a.pen != b.pen || a.event != b.event || a.x != b.x || a.y != b.y) break;
        ++i;
    }
    if (i == sent && i == received) {
        printf("PASS %s (%u callbacks)\n", name, received);
        return;
    }
    ++failures;
    printf("FAIL %s (%u callbacks, expected %u) at %u", name, received, sent, i + 1);
    if (i < sent) printf(" expected %s(%d,%d,%d)", expected[i].pen ? "pen" : "key",
            expected[i].event, expected[i].x, expected[i].y);
    if (i < received) printf(" got %s(%d,%d,%d)", observed[i].pen ? "pen" : "key",
            observed[i].event, observed[i].x, observed[i].y);
    putchar('\n');
}

int main(void) {
    begin();
    step(1);
    post(PEN(0, 0, 0)); post(PEN(1, W, 0)); post(PEN(2, 0, -1));
    send(DOWN(-3)); send(PEN(1, 0, 0));
    post(PEN(3, 1, 2)); send(PEN(3, 3, 4));
    send(DOWN(-5)); send(PEN(3, W - 1, H - 1)); send(UP(-5));
    send(PEN(2, W - 1, H - 1)); send(UP(-3)); taps(2);
    check("neutral, bounds, chord, adjacent moves and repeated taps");

    begin();
    // Raw JNI calls can bypass the Java sink's per-key reference count.
    send(DOWN(-5)); send(DOWN(-5)); send(UP(-5)); send(UP(-5));
    check("raw duplicate calls below capacity pass through unchanged");

    begin();
    send(DOWN(-3)); step(1);
    taps(32);
    assert(count == QUEUE);
    send(UP(-3));
    step(count);
    send(DOWN(-3)); send(UP(-3));
    check("held key release before re-press");

    begin();
    taps(31); send(DOWN(-5)); send(PEN(1, 10, 20));
    assert(count == QUEUE);
    send(UP(-5)); send(PEN(2, 10, 20));
    check("presses still pending at capacity");

    begin();
    send(DOWN(-3)); send(PEN(1, 9, 8)); step(2);
    taps(31); send(DOWN(-5)); post(PEN(3, 7, 6));
    assert(count == QUEUE);
    send(PEN(3, 5, 4)); // Even a full queue can replace the tail move.
    // ACTION_CANCEL becomes liftPen() at the last coordinates, then keys clear.
    send(PEN(2, 5, 4)); send(UP(-5)); send(UP(-3));
    JNI_METHOD(pause)(NULL, NULL, true);
    load_paused(0);
    JNI_METHOD(pause)(NULL, NULL, false);
    check("pen cancel, ordered releases and rejected load");

    begin();
    taps(32);
    post(DOWN(-5)); post(PEN(1, 10, 20));
    step(4);
    post(PEN(3, 30, 40)); post(PEN(2, 30, 40)); post(UP(-5));
    step(count);
    send(DOWN(-5)); send(UP(-5)); send(PEN(1, 1, 2)); send(PEN(2, 1, 2));
    check("refused presses leave no orphan move or release");

    begin();
    taps(2); step(4); // Nonzero head. Synthetic codes stress the storage bound.
    for (int i = 1; i < QUEUE; ++i) send(DOWN(-i));
    send(PEN(1, 12, 13));
    for (int i = QUEUE - 1; i > 0; --i) send(UP(-i));
    send(PEN(2, 12, 13));
    for (int i = 0; i < 256; ++i) { post(DOWN(-1)); post(UP(-1)); }
    check("wrapped ring, 64 terminal edges and excess taps");

    begin();
    send(DOWN(-3)); step(1);
    taps(32); post(UP(-3)); post(DOWN(-5)); post(PEN(1, 2, 3));
    JNI_METHOD(pause)(NULL, NULL, true);
    vm.frame[0] = 0x07e0;
    load_paused(1);
    sent = received = 0;
    JNI_METHOD(pause)(NULL, NULL, false);
    step(1);
    // The restored guest can already be holding a control.
    send(UP(-3)); send(DOWN(-5)); send(PEN(1, 2, 3)); send(PEN(2, 2, 3)); send(UP(-5));
    check("successful load discards backlog and accepts fresh input");

    begin();
    taps(32); post(DOWN(-3));
    begin();
    send(DOWN(-3)); send(UP(-3));
    check("new open clears pending and refused input");
    return failures != 0;
}
