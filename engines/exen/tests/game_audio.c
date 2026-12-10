// SPDX-License-Identifier: GPL-3.0-only
// Exercise the guest-to-mixer path with an externally supplied EXN and simulator.
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#define RATE 44100
#include "../native/melody.h"

extern bool exen_open(const char *path), exen_done(void);
extern void exen_step(unsigned ms), exen_key(int code, bool down), exen_close(void);
extern unsigned exen_period(void);
extern const uint32_t *exen_lcd(unsigned *width, unsigned *height);

static uint8_t eeprom[2048];
static unsigned requests, peak;

bool exen_read_eeprom(uint8_t *out) {
    memcpy(out, eeprom, sizeof eeprom);
    return true;
}

bool exen_store_eeprom(const uint8_t *in) {
    memcpy(eeprom, in, sizeof eeprom);
    return true;
}

void exen_melody(const uint8_t *bytes, size_t length) {
    ++requests;
    load_melody(bytes, length);
}

static void mix(unsigned frames) {
    int16_t pcm[1024];
    while (frames) {
        unsigned n = frames < 512 ? frames : 512;
        synthesize(pcm, n);
        for (unsigned i = 0; i < 2 * n; ++i) {
            unsigned magnitude = abs(pcm[i]);
            if (magnitude > peak) peak = magnitude;
        }
        frames -= n;
    }
}

static void controls(unsigned tick) {
    // Select through the title, campaign menu and instructions; then move and act.
    static const unsigned presses[] = {33, 68, 100, 139, 175, 220, 265, 310, 350, 400,
                                       720, 840, 960, 1080};
    for (size_t i = 0; i < sizeof presses / sizeof presses[0]; ++i) {
        if (tick == presses[i]) exen_key(-8, true);
        if (tick == presses[i] + 2) exen_key(-8, false);
    }
    static const int buttons[] = {'4', '6', '5', '8'};
    if (tick >= 430 && (tick % 32 == 0 || tick % 32 == 12))
        exen_key(buttons[tick / 32 % 4], tick % 32 == 0);
}

int main(int argc, char **argv) {
    if (argc != 3 || (strcmp(argv[1], "quiet") && strcmp(argv[1], "audible"))) {
        fprintf(stderr, "Usage: %s quiet|audible /path/to/game.exn\n", argv[0]);
        return 2;
    }
    if (!exen_open(argv[2])) {
        fprintf(stderr, "Could not start game. Check the EXN and simulator directory.\n");
        return 1;
    }
    unsigned tick = 0, remainder = 0, changes = 0;
    uint32_t previous = 0;
    for (; tick < 1200 && !exen_done(); ++tick) {
        controls(tick);
        unsigned ms = exen_period();
        exen_step(ms);
        unsigned scaled = ms * RATE + remainder;
        mix(scaled / 1000);
        remainder = scaled % 1000;
        unsigned width, height;
        const uint32_t *pixels = exen_lcd(&width, &height);
        if (pixels) {
            uint32_t hash = 2166136261u;
            for (size_t i = 0; i < (size_t)width * height; ++i)
                hash = (hash ^ pixels[i]) * 16777619u;
            if (hash != previous) ++changes;
            previous = hash;
        }
    }
    exen_close();
    printf("ticks=%u changed_frames=%u melody_requests=%u pcm_peak=%u\n", tick, changes, requests, peak);
    bool audio_ok = strcmp(argv[1], "quiet") == 0 ? (requests == 0 && peak == 0) : (requests > 0 && peak > 0);
    return tick == 1200 && changes > 1 && audio_ok ? 0 : 1;
}
