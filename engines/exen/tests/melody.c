// SPDX-License-Identifier: GPL-3.0-only
#include <assert.h>
#include <stdlib.h>
#define RATE 44100
#include "../native/melody.h"

int main(void) {
    int16_t frame[2];
    uint8_t stream[] = {130, 4, 131, 125, 131, 0, 132, 12, 133, 0, 69, 13, 133, 255, 69, 13, 0, 0};
    load_melody(stream, sizeof stream);
    synthesize(frame, 1);
    assert(voice.samples == 48 * 15 * RATE / 1000 - 1);
    assert(abs(frame[0]) == 984 && frame[1] == 0);
    while (voice.samples) synthesize(frame, 1);
    synthesize(frame, 1);
    assert(voice.samples == 2 * 15 * RATE / 1000 - 1);
    assert(frame[0] == 0 && abs(frame[1]) == 984);
    while (voice.samples) synthesize(frame, 1);
    synthesize(frame, 1);
    assert(frame[0] == 0 && frame[1] == 0);

    static uint8_t long_stream[UINT16_MAX];
    memset(long_stream, 128, sizeof long_stream);
    uint8_t tail[] = {131, 75, 69, 13, 0xff};
    memcpy(long_stream + sizeof long_stream - sizeof tail, tail, sizeof tail);
    load_melody(long_stream, sizeof long_stream);
    synthesize(frame, 1);
    assert(voice.samples == 2 * 25 * RATE / 1000 - 1 && frame[0] == frame[1]);
    uint8_t levels[] = {132, 0, 69, 13, 132, 255, 69, 13};
    load_melody(levels, sizeof levels);
    synthesize(frame, 1);
    assert(!frame[0] && !frame[1]);
    while (voice.samples) synthesize(frame, 1);
    synthesize(frame, 1);
    assert(abs(frame[0]) == 20910 && frame[0] == frame[1]);
    exen_silence();
    synthesize(frame, 1);
    assert(!frame[0] && !frame[1]);
    load_melody(tail + 4, 1);
    synthesize(frame, 1);
    assert(!frame[0] && !frame[1]);
}
