// SPDX-License-Identifier: GPL-3.0-only
// Linux probe only. Link with portable.cpp and -Wl,--wrap=pico_step,--wrap=pico_pcm.
// Compare PICO_TRACE files from identical scripts on the same host and ABI.
#define _POSIX_C_SOURCE 200809L
#include "emulator.h"
#include "nvic.h"
#include "timer.h"
#include <inttypes.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

extern const uint32_t *__real_pico_step(int);
extern void __real_pico_pcm(const int16_t *, size_t);

static int16_t audio[768 * 2];
static int received;

void __wrap_pico_pcm(const int16_t *data, size_t frames) {
    if (received || frames != 768) abort();
    memcpy(audio, data, sizeof(audio));
    received = 1;
    __real_pico_pcm(data, frames);
}

static uint64_t cpu_ns(void) {
    struct timespec t;
    if (clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t)) abort();
    return (uint64_t)t.tv_sec * 1000000000 + t.tv_nsec;
}

static FILE *trace;
static void record(const void *data, size_t size) {
    if (fwrite(data, size, 1, trace) != 1) abort();
}

const uint32_t *__wrap_pico_step(int mask) {
    static uint64_t total;
    static unsigned step;
    if (!trace) {
        const char *path = getenv("PICO_TRACE");
        if (!path || !(trace = fopen(path, "wbx"))) {
            fputs("Set PICO_TRACE to a new scratch file\n", stderr);
            exit(2);
        }
    }
    received = 0;
    const uint64_t start = cpu_ns();
    const uint32_t *frame = __real_pico_step(mask);
    total += cpu_ns() - start;
    if (!received) abort();

    // Keep file I/O and comparison data outside the timed interval.
    const uint8_t video = frame != NULL;
    record(&mask, sizeof(mask));
    record(&timer_state.time_us, sizeof(timer_state.time_us));
    record(&timing_config, sizeof(timing_config));
    record(systick_states, sizeof(systick_states));
    for (unsigned i = 0; i < NUM_CORES; ++i) {
        record(&cores[i].step_count, sizeof(cores[i].step_count));
        record(cores[i].r, sizeof(cores[i].r));
    }
    record(audio, sizeof(audio));
    record(&video, sizeof(video));
    if (video) record(frame, 240 * 240 * sizeof(*frame));
    if (fflush(trace)) abort();
    fprintf(stderr, "step %u cpu_ns %" PRIu64 " timer_us %" PRIu64
            " instructions %u %u video %u\n", ++step, total, timer_state.time_us,
            cores[0].step_count, cores[1].step_count, video);
    return frame;
}
