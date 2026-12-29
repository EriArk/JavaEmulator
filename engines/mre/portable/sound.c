/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#define MINIMP3_ONLY_MP3
#define MINIMP3_NO_SIMD
#define MINIMP3_IMPLEMENTATION
#include "minimp3.h"

typedef struct {
    unsigned frames;
    uint64_t phase;
    int16_t *out;
} Decode;

static bool push(Decode *s, unsigned rate, int16_t left, int16_t right) {
    s->phase += 44100;
    while (s->phase >= rate) {
        if (s->frames == SOUND_FRAMES) return false;
        if (s->out) {
            s->out[s->frames * 2] = left;
            s->out[s->frames * 2 + 1] = right;
        }
        ++s->frames;
        s->phase -= rate;
    }
    return true;
}

static bool wave(Decode *s, const uint8_t *data, unsigned length) {
    if (length < 44 || memcmp(data, "RIFF", 4) || memcmp(data + 8, "WAVE", 4)) return false;
    unsigned channels = 0, rate = 0, width = 0;
    for (unsigned i = 12; i + 8 <= length; ) {
        unsigned n = u32(data + i + 4);
        if (n > length - i - 8) return false;
        const uint8_t *chunk = data + i + 8;
        if (!memcmp(data + i, "fmt ", 4)) {
            if (n < 16 || u16(chunk) != 1) return false;
            channels = u16(chunk + 2);
            rate = u32(chunk + 4);
            width = u16(chunk + 14);
            if (rate < 4000 || rate > 96000 || (channels != 1 && channels != 2)
                || (width != 8 && width != 16)) return false;
        } else if (!memcmp(data + i, "data", 4) && channels) {
            unsigned step = width / 8 * channels;
            for (unsigned j = 0; j + step <= n; j += step) {
                const uint8_t *p = chunk + j;
                int16_t left = width == 16 ? u16(p) : (p[0] - 128) * 256;
                int16_t right = channels == 1 ? left : width == 16 ? u16(p + 2) : (p[1] - 128) * 256;
                if (!push(s, rate, left, right)) return false;
            }
            return s->frames > 0;
        }
        i += 8 + n + (n & 1);
    }
    return false;
}

static bool mp3(Decode *s, const uint8_t *data, unsigned length) {
    mp3dec_t decoder = {0};
    int16_t frame[MINIMP3_MAX_SAMPLES_PER_FRAME];
    mp3dec_init(&decoder);
    while (length) {
        mp3dec_frame_info_t info = {0};
        int frames = mp3dec_decode_frame(&decoder, data, length, frame, &info);
        if (info.frame_bytes <= 0 || (unsigned)info.frame_bytes > length) break;
        data += info.frame_bytes;
        length -= info.frame_bytes;
        if (!frames) continue;
        if (info.hz < 8000 || info.hz > 48000 || (info.channels != 1 && info.channels != 2) ||
            frames > MINIMP3_MAX_SAMPLES_PER_FRAME / info.channels) return false;
        for (int i = 0; i < frames; ++i) {
            const int16_t *p = frame + i * info.channels;
            if (!push(s, info.hz, p[0], p[info.channels - 1])) return false;
        }
    }
    return s->frames > 0;
}

static void stop(void) {
    uint32_t volume = vm.voice.volume;
    memset(&vm.voice, 0, sizeof(vm.voice));
    vm.voice.volume = volume;
}

uint32_t sound(Service id, const uint32_t *a) {
    Voice *v = &vm.voice;
    switch (id) {
        case API_audio_play_bytes: case API_audio_play_bytes_no_block: case API_audio_bytes_duration: {
            if (a[1] > 4 * 1024 * 1024 || !range(a[0], a[1]) || !a[1]) return -1;
            bool play = id != API_audio_bytes_duration;
            if (play) stop();
            Decode s = {0, 0, play ? v->stereo : NULL};
            if (a[2] == 5) {
                if (!mp3(&s, mem(a[0]), a[1])) return -1;
            } else if (a[2] == 13) {
                if (!wave(&s, mem(a[0]), a[1])) return -1;
            } else return -1;
            if (!play) return (uint64_t)s.frames * 1000 / 44100;
            uint64_t start = id == API_audio_play_bytes ? (uint64_t)a[3] * 44100 / 1000 : 0;
            uint32_t callback = a[id == API_audio_play_bytes ? 5 : 4];
            if (start >= s.frames || (callback && !program(callback))) return -1;
            v->length = s.frames;
            v->position = start;
            v->callback = callback;
            return 0;
        }
        case API_audio_get_time: return (uint64_t)v->position * 1000 / 44100;
        case API_audio_stop: case API_audio_stop_all: stop(); return 0;
        case API_audio_pause: case API_audio_resume:
            if (!v->length) return -1;
            v->paused = id == API_audio_pause;
            return 0;
        case API_get_volume: return v->volume;
        case API_set_volume: v->volume = a[0] > 6 ? 6 : a[0]; return 0;
        default: return -1;
    }
}

uint32_t mix_frame(int16_t *audio) {
    Voice *v = &vm.voice;
    memset(audio, 0, 2 * MRE_SAMPLES * sizeof(*audio));
    if (!v->length || v->paused) return 0;
    unsigned count = v->length - v->position;
    if (count > MRE_SAMPLES) count = MRE_SAMPLES;
    for (unsigned i = 0; i < count * 2; ++i)
        audio[i] = v->stereo[v->position * 2 + i] * (int)v->volume / 6;
    v->position += count;
    if (v->position != v->length) return 0;
    unsigned callback = v->callback;
    stop();
    return callback;
}
