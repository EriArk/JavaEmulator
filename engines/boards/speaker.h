// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdint.h>
#include <string.h>

// Sample the guest pin in its own time domain. Keep each drain bounded even
// if firmware sleeps for minutes between two guest GPIO writes.
static uint8_t pcm[4096], level;
static unsigned stored;
static uint64_t last_sample;
static void speaker_update(uint64_t us, uint8_t next) {
    uint64_t sample = us * 16 / 1000;
    if (sample > last_sample && stored < sizeof(pcm)) {
        uint64_t count = sample - last_sample;
        if (count > sizeof(pcm) - stored) count = sizeof(pcm) - stored;
        memset(pcm + stored, level, (unsigned)count);
        stored += count;
    }
    last_sample = sample;
    level = next;
}
#ifdef __cplusplus
extern "C" {
#endif
uint8_t *board_audio(void) { return pcm; }
unsigned board_audio_take(void) { unsigned n = stored; stored = 0; return n; }
#ifdef __cplusplus
}
#endif
