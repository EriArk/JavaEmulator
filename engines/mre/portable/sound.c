/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <stdlib.h>
#define MINIMP3_ONLY_MP3
#define MINIMP3_NO_SIMD
#define MINIMP3_IMPLEMENTATION
#include "minimp3.h"

typedef struct {
    unsigned frames;
    uint64_t phase;
    Voice *voice;
} Decode;

static bool push(Decode *s, unsigned rate, int16_t left, int16_t right) {
    s->phase += 44100;
    while (s->phase >= rate) {
        if (s->frames == SOUND_FRAMES) return false;
        if (s->voice) {
            s->voice->stereo[s->frames * 2] = left;
            s->voice->stereo[s->frames * 2 + 1] = right;
        }
        ++s->frames;
        s->phase -= rate;
    }
    return true;
}

static unsigned wave_stride(const WaveFormat *f) {
    if (f->rate < 4000 || f->rate > 96000 || (f->channels != 1 && f->channels != 2)
        || (f->width != 8 && f->width != 16)) return 0;
    return f->channels * (f->width / 8);
}

static unsigned wave_length(const WaveFormat *f) {
    return (uint64_t)f->frames * 44100 / f->rate;
}

bool valid_voice(const Voice *v) {
    if (v->position > v->length || v->paused > 1 || v->volume > 6 ||
        (v->callback && !program(v->callback))) return false;
    if (v->length <= SOUND_FRAMES) return true;
    const WaveFormat *f = &v->wave.format;
    unsigned stride = wave_stride(f);
    return stride && f->frames <= sizeof(v->wave.data) / stride && wave_length(f) == v->length;
}

static void render_wave(const WaveFormat *f, const uint8_t *data, unsigned position,
                        unsigned count, int16_t *out) {
    // Invert the cumulative output count floor(input_frames * 44100 / rate).
    // The absolute position preserves the fractional phase across seeks and loads.
    uint64_t phase = (uint64_t)(position + 1) * f->rate - 1;
    unsigned stride = wave_stride(f);
    for (unsigned i = 0; i < count; ++i, phase += f->rate) {
        const uint8_t *p = data + (phase / 44100) * stride;
        int16_t left = f->width == 16 ? u16(p) : (p[0] - 128) * 256;
        *out++ = left;
        *out++ = f->channels == 1 ? left : f->width == 16 ? u16(p + 2) : (p[1] - 128) * 256;
    }
}

static bool wave(Decode *s, const uint8_t *data, unsigned length) {
    if (length < 44 || memcmp(data, "RIFF", 4) || memcmp(data + 8, "WAVE", 4)) return false;
    WaveFormat f = {0};
    unsigned stride = 0;
    for (unsigned i = 12; i + 8 <= length; ) {
        unsigned n = u32(data + i + 4);
        if (n > length - i - 8) return false;
        const uint8_t *chunk = data + i + 8;
        if (!memcmp(data + i, "fmt ", 4)) {
            if (n < 16 || u16(chunk) != 1) return false;
            f.channels = u16(chunk + 2);
            f.rate = u32(chunk + 4);
            f.width = u16(chunk + 14);
            stride = wave_stride(&f);
            if (!stride) return false;
        } else if (!memcmp(data + i, "data", 4) && stride) {
            f.frames = n / stride;
            s->frames = wave_length(&f);
            if (s->frames > SOUND_FRAMES) {
                if (f.frames > sizeof(s->voice->wave.data) / stride) return false;
                if (s->voice) {
                    s->voice->wave.format = f;
                    memcpy(s->voice->wave.data, chunk, f.frames * stride);
                }
            } else if (s->voice) {
                render_wave(&f, chunk, 0, s->frames, s->voice->stereo);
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

static int clip(const uint8_t *data, unsigned size, unsigned format, bool play,
                uint32_t start_ms, uint32_t callback) {
    if (!data || !size || size > 4 * 1024 * 1024 || (callback && !program(callback))) return -1;
    if (play) stop();
    Decode s = {0, 0, play ? &vm.voice : NULL};
    if (format == 5) {
        if (!mp3(&s, data, size)) return -1;
    } else if (format == 13) {
        if (!wave(&s, data, size)) return -1;
    } else return -1;
    if (!play) return (uint64_t)s.frames * 1000 / 44100;
    uint64_t start = (uint64_t)start_ms * 44100 / 1000;
    if (start >= s.frames) return -1;
    vm.voice.length = s.frames;
    vm.voice.position = start;
    vm.voice.callback = callback;
    return 0;
}

uint32_t sound(Service id, const uint32_t *a) {
    Voice *v = &vm.voice;
    switch (id) {
        case API_audio_play_bytes: case API_audio_play_bytes_no_block: case API_audio_bytes_duration: {
            if (!range(a[0], a[1])) return -1;
            bool play = id != API_audio_bytes_duration;
            uint32_t start = id == API_audio_play_bytes ? a[3] : 0;
            uint32_t callback = play ? a[id == API_audio_play_bytes ? 5 : 4] : 0;
            return clip(mem(a[0]), a[1], a[2], play, start, callback);
        }
        case API_audio_play_file: case API_audio_play_file_ex: case API_audio_duration: {
            unsigned size = 0;
            uint8_t *data = read_drive_file(a[0], &size);
            if (!data) return -1;
            bool play = id != API_audio_duration;
            uint32_t start = id == API_audio_play_file_ex ? a[1] : 0;
            uint32_t callback = play ? a[id == API_audio_play_file_ex ? 3 : 1] : 0;
            unsigned format = size >= 4 && !memcmp(data, "RIFF", 4) ? 13 : 5;
            int result = clip(data, size, format, play, start, callback);
            free(data);
            // File duration is in seconds. Playback positions use milliseconds.
            return !play && result >= 0 ? result / 1000 : result;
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

void mix_frame(int16_t *audio, bool (*on_end)(uint32_t callback)) {
    Voice *v = &vm.voice;
    memset(audio, 0, 2 * MRE_SAMPLES * sizeof(*audio));
    // A guest can start the next track from its EOF handler. Bound guest
    // work for tiny looping clips and keep the last restart for the next tick.
    enum { MAX_EOF_CALLBACKS = 4 };
    unsigned filled = 0;
    for (unsigned i = 0; i < MAX_EOF_CALLBACKS && filled < MRE_SAMPLES; ++i) {
        if (!v->length || v->paused) break;
        unsigned count = v->length - v->position;
        if (count > MRE_SAMPLES - filled) count = MRE_SAMPLES - filled;
        int16_t *out = audio + filled * 2;
        if (v->length > SOUND_FRAMES)
            render_wave(&v->wave.format, v->wave.data, v->position, count, out);
        else
            memcpy(out, v->stereo + v->position * 2, count * 2 * sizeof(*out));
        if (v->volume != 6)
            for (unsigned j = 0; j < count * 2; ++j) out[j] = out[j] * (int)v->volume / 6;
        filled += count;
        v->position += count;
        if (v->position != v->length) break;
        uint32_t callback = v->callback;
        stop();
        if (!callback || !on_end(callback)) break;
    }
}
