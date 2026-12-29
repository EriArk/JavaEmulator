// SPDX-License-Identifier: GPL-3.0-only
// SPG2xx sound registers and sample formats. See NOTICE.txt.
#include "spg.h"
#include <algorithm>

namespace pocket::spg {
namespace {
uint16_t decode(Voice &voice, int nibble) {
    // Standard IMA ADPCM step sizes, independent predictor per channel.
    constexpr int steps[] = {
        7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,
        66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,
        371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,
        1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,
        5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,
        16818,18500,20350,22385,24623,27086,29794,32767
    };
    const int step = steps[voice.index], magnitude = nibble & 7;
    int diff = step / 8;
    for (int bit = 0; bit < 3; ++bit)
        if (magnitude & (1 << bit)) diff += step >> (2 - bit);
    voice.index = std::clamp(voice.index + (magnitude < 4 ? -1 : 2 * (magnitude - 3)), 0, 88);
    voice.predictor = int16_t(std::clamp(voice.predictor + (nibble & 8 ? -diff : diff), -32768, 32767));
    return voice.predictor + 32768;
}

unsigned phase(const uint16_t *p) { return ((p[0] & 7u) << 16) | p[4]; }
void setPhase(uint16_t *p, unsigned value) {
    p[0] = (value >> 16) & 7;
    p[4] = uint16_t(value);
}

void stop(uint16_t *m, unsigned i) {
    m[0x340b] |= 1u << i;
    m[0x340a] &= ~(1u << i);
    m[0x3416] &= ~(1u << i);
}
} // namespace

void Machine::enableVoices(uint16_t mask) {
    auto &m = s.m;
    const unsigned changed = (mask ^ m[0x3400]) & ~m[0x340b];
    m[0x3400] = mask;
    for (unsigned i = 0; i < 16; ++i) {
        const unsigned bit = 1u << i;
        if (!(changed & bit)) continue;
        if (!(mask & bit)) stop(m, i);
        else {
            s.voice[i] = {};
            auto *channel = m + 0x3000 + 16 * i;
            if (!(m[0x3415] & bit))
                channel[5] = (channel[5] & 127) | ((channel[6] & 255) << 8);
        }
    }
}

void Machine::sample(unsigned channel) {
    auto &m = s.m;
    auto *wave = m + 0x3000 + channel * 16;
    auto &voice = s.voice[channel];
    const unsigned mode = wave[1], playback = (mode >> 12) & 3;
    const unsigned bit = 1u << channel;
    m[0x3403] |= m[0x3402] & bit;
    wave[9] = wave[11];
    if (!playback) return;
    unsigned addr = ((mode & 63) << 16) | wave[0];
    const uint16_t word = peek(addr);
    const unsigned bits = mode & 0x8000 ? 4 : mode & 0x4000 ? 16 : 8;
    const unsigned part = word >> voice.shift;
    if (bits == 8 ? (part & 255) == 255 : word == 0xffff) {
        if (playback != 2) {
            stop(m, channel);
            return;
        }
        addr = (((mode >> 6) & 63) << 16) | wave[2];
        voice = {};
    } else {
        if (bits == 4) wave[11] = decode(voice, part & 15);
        else if (bits == 8) wave[11] = (part & 255) * 257;
        else wave[11] = word;
        voice.shift += bits;
        if (voice.shift >= 16) {
            ++addr;
            voice.shift = 0;
        }
    }
    wave[0] = uint16_t(addr);
    wave[1] = (mode & ~63u) | ((addr >> 16) & 63);
}

void Machine::mix() {
    auto &m = s.m;
    int left = 0, right = 0;
    const unsigned playing = m[0x3400] & ~m[0x340b];
    for (unsigned i = 0; i < 16 && (playing >> i); ++i) {
        if (!(playing & (1u << i))) continue;
        auto *p = m + 0x3200 + 16 * i;
        const auto *wave = p - 0x200;
        const unsigned total = phase(p + 1) + phase(p);
        setPhase(p + 1, total);
        if (total >= 0x80000) sample(i);
        const int fraction = int(total & 0x7ffff);
        int pcm = int(wave[11]) - 32768;
        if (!(m[0x340d] & 0x200)) {
            const int64_t delta = int(wave[11]) - int(wave[9]);
            pcm = int(wave[9]) - 32768 + int(delta * fraction / 0x80000);
        }
        const int pan = (wave[3] >> 8) & 127;
        const int volume = wave[3] & 127;
        const int level = pcm * (wave[5] & 127) / 128;
        left += level * volume * std::min(127, 256 - 2 * pan) / 16384;
        right += level * volume * std::min(127, 2 * pan) / 16384;
    }
    const int divisor = 16 >> ((m[0x340d] >> 6) & 3);
    auto output = [&](int sum, int input) {
        const int signal = (sum / divisor + input - 32768) * (m[0x3401] & 127) / 128;
        return uint16_t(std::clamp(signal, -32768, 32767) + 32768);
    };
    m[0x3412] = output(left, m[0x3410]);
    m[0x3413] = output(right, m[0x3411]);
}

void Machine::envelope() {
    auto &m = s.m;
    if (s.beat && !--s.beat) {
        s.beat = m[0x3404] & 4095;
        if (m[0x3405] & 0x3fff) --m[0x3405];
        if ((m[0x3405] & 0xbfff) == 0x8000) m[0x3405] |= 0x4000;
    }
    const unsigned ticks = s.soundTicks >> 2;
    const unsigned playing = m[0x3400] & ~m[0x340b];
    for (unsigned i = 0; i < 16 && (playing >> i); ++i) {
        const unsigned mask = 1u << i;
        if (!(playing & mask)) continue;
        auto *w = m + 0x3000 + 16 * i;
        auto *p = w + 0x200;
        if ((m[0x3418] & mask) && !(ticks & ((8u << (p[7] >> 13)) - 1))) {
            const int target = phase(p + 2), current = phase(p), step = p[7] & 4095;
            setPhase(p, p[7] & 4096 ? std::max(current - step, target) : std::min(current + step, target));
        }
        int gain = w[5] & 127;
        if (m[0x340a] & mask) {
            const unsigned divider = std::min(13u, 2 + 2 * (p[3] & 7u));
            if (!(ticks % (13u << divider))) {
                gain = std::max(0, gain - (w[10] >> 9));
                w[5] = (w[5] & 0xff00) | gain;
                if (!gain) stop(m, i);
            }
            continue;
        }
        const unsigned clock = (m[0x3406 + i / 4] >> (4 * (i % 4))) & 15;
        if ((m[0x3415] & mask) || (ticks & ((1u << std::min(13u, 2 + clock)) - 1))) continue;
        if (w[5] >= 256) w[5] -= 256;
        if (w[5] >= 256) continue;
        const int target = (w[4] >> 8) & 127, step = w[4] & 127;
        gain = w[4] & 128 ? std::max(gain - step, target) : std::min(gain + step, target);
        if (gain == target) {
            const bool repeat = w[6] & 256;
            if (repeat && w[6] >= 512) w[6] -= 512;
            if (!repeat || w[6] < 512) {
                const unsigned base = ((w[7] & 63u) << 16) | w[8];
                const unsigned offset = w[10] & 511;
                w[4] = peek(base + offset);
                w[6] = peek(base + offset + 1);
                const unsigned next = repeat ? peek(base + offset + 2) : offset + 2;
                w[10] = (w[10] & ~511u) | (next & 511);
                if ((w[7] & 64) && ((w[7] >> 7) == (next & 511))) m[0x3417] |= mask;
            }
        }
        w[5] = ((w[6] & 255) << 8) | gain;
    }
}
} // namespace pocket::spg
