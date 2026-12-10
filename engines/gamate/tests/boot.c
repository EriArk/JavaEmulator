/* SPDX-License-Identifier: GPL-3.0-only
 * External fixtures: XGomoku, X-T-Rex, Brick Blaster, BIT or UMC BIOS.
 * The first path must be absent. No fixture is modified.
 */
#include "../native/machine.h"
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

typedef struct {
    uint32_t pixels[GAMATE_WIDTH * GAMATE_HEIGHT];
    int16_t samples[800 * 2];
} Output;

static void play(const char *cart, const char *boot, Output *out) {
    assert(gamate_open(cart, boot));
    unsigned changes = 0, audible = 0;
    Output *previous = calloc(1, sizeof(*previous));
    assert(previous);
    for (int i = 0; i < 780; i++) {
        unsigned keys = 0;
        if (i >= 310) {
            unsigned step = i % 120;
            if (step < 16) keys = 64;
            else if (step >= 32 && step < 47) keys = 16;
            else if (step >= 67 && step < 82) keys = 8;
            else if (step >= 82 && step < 99) keys = 32;
        }
        size_t n = gamate_run(keys, out->pixels, out->samples);
        assert(n > 0 && n <= 800);
        if (i > 300 && memcmp(previous->pixels, out->pixels, sizeof(out->pixels))) changes++;
        if (i > 300) {
            for (size_t j = 0; j < n * 2; j++) if (out->samples[j]) audible++;
        }
        memcpy(previous->pixels, out->pixels, sizeof(out->pixels));
    }
    assert(changes > 2 && audible > 0);
    printf("%s: %u changing frames, %u nonzero PCM samples\n", cart, changes, audible);
    free(previous);
}

static void check_unsupported_service(const char *missing, Output *out) {
    /* A cartridge calling an unimplemented entry must still request a factory ROM. */
    char path[] = "./gamate-unsupported-XXXXXX";
    int fd = mkstemp(path);
    assert(fd >= 0);
    uint8_t image[16384] = {0};
    image[0x20] = 0x4c;  /* JMP $F02D */
    image[0x21] = 0x2d;
    image[0x22] = 0xf0;
    assert(write(fd, image, sizeof(image)) == sizeof(image));
    assert(!close(fd));
    bool opened = gamate_open(path, missing);
    assert(!unlink(path) && opened);
    for (unsigned i = 0; i < 60; ++i)
        if (!gamate_run(0, out->pixels, out->samples)) return;
    assert(0 && "unsupported BIOS service unexpectedly ran");
}

int main(int argc, char **argv) {
    assert(argc == 6 && access(argv[1], F_OK) == -1);
    Output *out = calloc(1, sizeof(*out)), *saved = calloc(1, sizeof(*saved));
    size_t size = gamate_state_size();
    void *state = malloc(size);
    assert(out && saved && state);
    for (int i = 2; i <= 4; i++) {
        play(argv[i], argv[1], out);
        assert(gamate_state(state, size, true));
        size_t n = gamate_run(16, saved->pixels, saved->samples);
        assert(gamate_open(argv[i], argv[1]) && gamate_state(state, size, false));
        assert(n && n == gamate_run(16, out->pixels, out->samples));
        assert(!memcmp(out->samples, saved->samples, n * 2 * sizeof(int16_t)));
        assert(!memcmp(out->pixels, saved->pixels, sizeof(out->pixels)));
        assert(gamate_open(argv[i], argv[5]) && !gamate_state(state, size, false));
    }
    play(argv[4], argv[5], out);
    check_unsupported_service(argv[1], out);
    gamate_close();
    free(out); free(saved); free(state);
    puts("Checkpoint replay, mismatched BIOS rejection and Brick Blaster gameplay passed.");
}
