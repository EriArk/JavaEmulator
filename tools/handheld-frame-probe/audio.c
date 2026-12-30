// SPDX-License-Identifier: GPL-3.0-only
// Drive the shared runner's real audio helpers with the strict Linux sink.
#include <aaudio/AAudio.h>
#include <assert.h>

enum Scenario {
    ASYNC, IMMEDIATE, REJECT_PAUSE, PAUSE_TIMEOUT, INTERRUPTED_PAUSE,
    REJECT_FLUSH, FLUSH_TIMEOUT, INTERRUPTED_FLUSH
};
static enum Scenario scenario;
static int flushes, waits;

static int request_pause(AAudioStream *s) {
    if (scenario == REJECT_PAUSE) return -2;
    int code = AAudioStream_requestPause(s);
    if (scenario == IMMEDIATE) s->state = AAUDIO_STREAM_STATE_PAUSED;
    return code;
}
static int request_flush(AAudioStream *s) {
    ++flushes;
    assert(s->state == AAUDIO_STREAM_STATE_PAUSED);
    if (scenario == REJECT_FLUSH) return -3;
    int code = AAudioStream_requestFlush(s);
    if (scenario == IMMEDIATE) s->state = AAUDIO_STREAM_STATE_FLUSHED;
    return code;
}

static int wait_for_change(AAudioStream *s, aaudio_stream_state_t from,
        aaudio_stream_state_t *next, int64_t timeout_ns) {
    ++waits;
    assert(0 < timeout_ns && timeout_ns <= 50000000);
    int pause = from == AAUDIO_STREAM_STATE_PAUSING;
    assert(pause || from == AAUDIO_STREAM_STATE_FLUSHING);
    if (scenario == (pause ? PAUSE_TIMEOUT : FLUSH_TIMEOUT)) return AAUDIO_ERROR_TIMEOUT;
    if (scenario == (pause ? INTERRUPTED_PAUSE : INTERRUPTED_FLUSH)) {
        *next = s->state = AAUDIO_STREAM_STATE_UNKNOWN;
        return AAUDIO_OK;
    }
    return AAudioStream_waitForStateChange(s, from, next, timeout_ns);
}
#define AAudioStream_requestPause request_pause
#define AAudioStream_requestFlush request_flush
#define AAudioStream_waitForStateChange wait_for_change
#define JNI_METHOD(name) probe_##name
#define CORE_TAG "AudioTest"
enum { W = 320, H = 240, RATE = 48000 };
#include "engines/handheld/native/frontend.h"

int main(void) {
    const int16_t pair[] = {47, -82};
    atomic_store(&speed, 100);
    for (scenario = ASYNC; scenario <= INTERRUPTED_FLUSH; ++scenario) {
        flushes = waits = 0;
        assert(start_audio());
        assert(pcm(pair, 1) == 1);
        pause_audio();
        assert(flushes == (scenario < REJECT_PAUSE || scenario >= REJECT_FLUSH));
        assert(waits == (scenario == REJECT_PAUSE ? 0 :
                scenario >= PAUSE_TIMEOUT && scenario <= REJECT_FLUSH ? 1 : 2));
        if (scenario <= IMMEDIATE) {
            assert(audio && audio->state == AAUDIO_STREAM_STATE_FLUSHED);
        } else {
            assert(!audio && discard.state == AAUDIO_STREAM_STATE_CLOSED);
        }
        assert(start_audio());
        assert(audio && audio->state == AAUDIO_STREAM_STATE_STARTED);
        assert(pcm(pair, 1) == 1);
        AAudioStream_close(audio);
        audio = NULL;
    }
    puts("Shared output pause, flush and restart passed 8 scenarios");
}
