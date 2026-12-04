// SPDX-License-Identifier: GPL-3.0-only
#include <math.h>
#include <stdint.h>
#include <string.h>

typedef struct {
    uint8_t events[UINT16_MAX + 1u];
    uint32_t length, offset, samples, phase, increment, balance, volume, tempo_ms;
} Voice;
static Voice voice;
void exen_silence(void) {
    voice.length = voice.offset = voice.samples = voice.phase = voice.increment = 0;
    voice.tempo_ms = 15;
    voice.volume = 5200;
    voice.balance = 128;
}
static void load_melody(const uint8_t *bytes,size_t length) {
    exen_silence();
    voice.length = length <= UINT16_MAX ? length : 0;
    if (voice.length) memcpy(voice.events, bytes, voice.length);
}
static void next_note(void) {
    static const unsigned durations[] = {192,128,96,64,48,32,24,16,12,8,6,4,3,2};
    unsigned next_duration = 0;
    while (voice.offset + 2 <= voice.length) {
        unsigned op = voice.events[voice.offset++], arg = voice.events[voice.offset++];
        unsigned duration = durations[arg % 14];
        switch (op) {
            case 0: voice.offset = voice.length; return;
            case 130: next_duration = duration; continue;
            case 131: if (arg) voice.tempo_ms = 1875 / arg; continue;
            case 132: voice.volume = arg * 41; continue;
            case 133: voice.balance = arg; continue;
        }
        if (op >= 128) continue;
        voice.samples = (uint64_t)(next_duration ? next_duration : duration) * voice.tempo_ms * RATE / 1000;
        voice.increment = (uint32_t)(440.0 * exp2(((int)op - 69) / 12.0) * 4294967296.0 / RATE);
        return;
    }
}
static void synthesize(int16_t *samples, size_t frames) {
    for (size_t i=0;i<frames;i++) {
        if (!voice.samples) next_note();
        int v = 0;
        if (voice.samples) {
            voice.samples--;
            voice.phase += voice.increment;
            // Keep the guest's dynamics with headroom at maximum volume (20910/32767).
            int amplitude = 2 * (int)voice.volume;
            v = (voice.phase >> 31) ? amplitude : -amplitude;
        }
        samples[2*i] = voice.balance > 128 ? 0 : v;
        samples[2*i+1] = voice.balance < 128 ? 0 : v;
    }
}
