// SPDX-License-Identifier: GPL-3.0-only
// Linux diagnostic link only. Forward the samples to the unmodified host runner.
#include <libretro.h>
#include <stdio.h>

void __real_retro_set_audio_sample_batch(retro_audio_sample_batch_t callback);
static retro_audio_sample_batch_t downstream;

static size_t observe(const int16_t *samples, size_t frames) {
    int low = 0, high = 0;
    size_t rises = 0, unequal = 0;
    for (size_t i = 0; i < frames; ++i) {
        int left = samples[2 * i];
        if (left < low)
            low = left;
        if (left > high)
            high = left;
        if (i && left > 0 && samples[2 * (i - 1)] <= 0)
            ++rises;
        if (left != samples[2 * i + 1])
            ++unequal;
    }
    size_t used = downstream(samples, frames);
    fprintf(stderr, "GEOS_PCM %zu %zu %d %d %zu %zu\n", frames, used, low, high, rises, unequal);
    return used;
}

void __wrap_retro_set_audio_sample_batch(retro_audio_sample_batch_t callback) {
    downstream = callback;
    __real_retro_set_audio_sample_batch(observe);
}
