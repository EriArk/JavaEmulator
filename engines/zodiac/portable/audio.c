// SPDX-License-Identifier: GPL-3.0-only
// One Palm PCM output stream. Run the callback on its guest ARM stack.
#include "zodiac.h"

static struct Stream {
    uint32_t fn, user, buffer, capacity, format, channels, rate;
    uint32_t pos, available, phase, next;
    int volume, pan;
    bool extended, running, busy;
} stream;

uint32_t sound(unsigned id, const uint32_t *a) {
    struct Stream *s = &stream;
    if (id == 533) return 1024;
    if (id == 145) {
        for (int i = 0; i < 3; ++i)
            if (a[i]) write16(a[i], 64);
        return 0;
    }
    if (id == 147 || id == 501) {
        bool ext = id == 501;
        const uint32_t *p = a + 2 + ext;
        uint32_t rate = p[0], format = p[1], channels = p[2] + 1;
        if (s->fn || a[1] != 1 || (ext && a[2]) || !rate || rate > 48000 || !p[3] ||
            p[2] > 1 || (format != 1 && format != 2 && format != 0x11 && format != 0x12))
            return 0x801;
        uint32_t stride = (format & 15) * channels;
        uint32_t frames = !p[5] ? 1024 : ext ? p[5] / stride : p[5];
        if (frames < 16 || frames > 16384) return 0x801;
        uint32_t buf = reserve(frames * stride + 4);
        if (!buf) return 0x801;
        *s = (struct Stream){.fn = p[3], .user = p[4], .buffer = buf, .capacity = frames,
                             .format = format, .channels = channels, .rate = rate,
                             .volume = 1024, .extended = ext};
        write32(a[0], 1);
        if (trace) fprintf(stderr, "PCM %u Hz %u channels type %x, %u frames\n", rate, channels, format, frames);
        return 0;
    }
    if (a[0] != 1 || !s->fn) return 0x802;
    switch (id) {
        case 148:
            if (s->busy) return 0x802;
            release(s->buffer);
            *s = (struct Stream){0};
            break;
        case 149: write32(a[1], s->pan); break;
        case 150: write32(a[1], s->volume); break;
        case 151: s->running = !a[1]; s->next = ticks(); break;
        case 152:
            if ((int32_t)a[1] < -1024 || (int32_t)a[1] > 1024) return 0x801;
            s->pan = (int32_t)a[1];
            break;
        case 153: s->volume = a[1] > 1024 ? 1024 : (int)a[1]; break;
        case 154: s->running = true; s->next = ticks(); break;
        case 155: s->running = false; s->pos = s->available = s->phase = 0; break;
        default: return 0x801;
    }
    return 0;
}

static int sample(uint32_t address, unsigned format) {
    if (format == 2) return (int16_t)__builtin_bswap16(read16(address));
    if (format == 0x12) return (int16_t)read16(address);
    int value = *(uint8_t *)span(address, 1);
    return (format == 1 ? (int8_t)value : value - 128) * 256;
}

void mix(void) {
    struct Stream *s = &stream;
    uint32_t now = ticks();
    if (!s->running || s->busy || (int32_t)(now - s->next) < 0) return;
    s->next = (now - s->next > 40 ? now : s->next) + 10;
    uint32_t step = s->format & 15, stride = step * s->channels;
    int16_t pcm[441 * 2] = {0};
    for (unsigned i = 0; i < 441; ++i) {
        while (s->pos >= s->available) {
            uint32_t bytes = stride * s->capacity, len = s->buffer + bytes;
            memset(span(s->buffer, bytes), s->format == 0x11 ? 128 : 0, bytes);
            write32(len, bytes);
            s->busy = true;
            uint32_t status = invoke(s->fn, s->user, 1, s->buffer, s->extended ? len : s->capacity);
            s->busy = false;
            if (status || !s->running) goto submit;
            // Above 44.1 kHz the next sample can skip the first frame of
            // the new buffer, even an entire one-frame extended callback.
            s->pos -= s->available;
            s->available = s->extended ? read32(len) / stride : s->capacity;
            if (s->available > s->capacity) fail("Invalid Zodiac sound callback size");
            if (!s->available) goto submit;
        }
        uint32_t at = s->buffer + s->pos * stride;
        int left = sample(at, s->format), right = s->channels == 2 ? sample(at + step, s->format) : left;
        pcm[i * 2] = left * s->volume / 1024 * (s->pan > 0 ? 1024 - s->pan : 1024) / 1024;
        pcm[i * 2 + 1] = right * s->volume / 1024 * (s->pan < 0 ? 1024 + s->pan : 1024) / 1024;
        s->phase += s->rate;
        s->pos += s->phase / 44100;
        s->phase %= 44100;
    }
submit:
    packet('A', pcm, sizeof pcm);
}
