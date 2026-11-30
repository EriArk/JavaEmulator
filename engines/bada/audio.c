/* SPDX-License-Identifier: GPL-3.0-only */
/* Standalone probe. Compile against miniaudio 0.11.23. */
#define MINIAUDIO_IMPLEMENTATION
#include "miniaudio.h"
#include <stdlib.h>
#include <stdatomic.h>
#include <string.h>

enum { CHANNELS = 16, MUSIC = CHANNELS };
typedef struct {
    ma_decoder decoder;
    ma_sound sound;
    void *data;
    int plays;
    ma_uint64 loop_from;
} Voice;

static ma_engine engine;
static Voice voices[CHANNELS + 1];

static atomic_int peak;
static void meter(void *unused, float *samples, ma_uint64 frames) {
    (void)unused;
    int maximum = 0;
    for (ma_uint64 i = 0; i < frames * 2; i++) {
        int level = (int)(fabsf(samples[i]) * 32767);
        if (level > maximum) maximum = level;
    }
    if (maximum > atomic_load(&peak)) atomic_store(&peak, maximum);
}

int audio_peak(void) {
    return atomic_load(&peak);
}

int audio_open(void) {
    ma_engine_config cfg = ma_engine_config_init();
    cfg.channels = 2;
    cfg.onProcess = meter;
    atomic_store(&peak, 0);
    return ma_engine_init(&cfg, &engine) == MA_SUCCESS;
}

void voice_stop(int ch) {
    if (ch < 0 || ch > MUSIC || !voices[ch].data) return;
    Voice *v = &voices[ch];
    ma_sound_uninit(&v->sound);
    ma_decoder_uninit(&v->decoder);
    free(v->data);
    memset(v, 0, sizeof(*v));
}

int voice_play(int ch, const void *data, size_t size, int plays, unsigned loop_from) {
    if (ch < 0 || ch > MUSIC || !data || !size || plays < 0) return 1;
    voice_stop(ch);
    Voice *v = &voices[ch];
    void *copy = malloc(size);
    if (!copy) return 1;
    memcpy(copy, data, size);
    if (ma_decoder_init_memory(copy, size, NULL, &v->decoder) != MA_SUCCESS) {
        free(copy);
        return 1;
    }
    if (ma_sound_init_from_data_source(&engine, &v->decoder, MA_SOUND_FLAG_NO_SPATIALIZATION,
                                       NULL, &v->sound) != MA_SUCCESS) {
        ma_decoder_uninit(&v->decoder);
        free(copy);
        return 1;
    }
    v->data = copy;
    v->plays = plays;
    v->loop_from = loop_from;
    ma_data_source_set_loop_point_in_pcm_frames(&v->decoder, loop_from, (ma_uint64)-1);
    ma_sound_set_looping(&v->sound, plays == 0);
    if (ma_sound_start(&v->sound) == MA_SUCCESS) return 0;
    voice_stop(ch);
    return 1;
}

int voice_status(int ch) {
    if (ch < 0 || ch > MUSIC || !voices[ch].data) return 0;
    Voice *v = &voices[ch];
    if (ma_sound_at_end(&v->sound)) {
        if (v->plays <= 1) return 0;
        v->plays--;
        ma_sound_seek_to_pcm_frame(&v->sound, v->loop_from);
        ma_sound_start(&v->sound);
    }
    return ma_sound_is_playing(&v->sound) ? 1 : 2;
}

void voice_pause(int ch, int pause) {
    if (ch < 0 || ch > MUSIC || !voices[ch].data) return;
    if (pause) ma_sound_stop(&voices[ch].sound);
    else if (voice_status(ch) == 2) ma_sound_start(&voices[ch].sound);
}

void voice_mix(int ch, float gain, float pan, float pitch) {
    if (ch < 0 || ch > MUSIC || !voices[ch].data) return;
    ma_sound_set_volume(&voices[ch].sound, gain);
    ma_sound_set_pan(&voices[ch].sound, pan);
    ma_sound_set_pitch(&voices[ch].sound, pitch);
}

void audio_close(void) {
    for (int i = 0; i <= MUSIC; i++) voice_stop(i);
    ma_engine_uninit(&engine);
}

void audio_suspend(int pause) {
    if (pause) ma_engine_stop(&engine);
    else ma_engine_start(&engine);
}
