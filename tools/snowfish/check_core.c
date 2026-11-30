/* SPDX-License-Identifier: GPL-3.0-only */
#include "libretro.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
static unsigned frames, width, height;
static size_t audio_frames;
static bool env(unsigned cmd, void *data) {
    if (cmd == RETRO_ENVIRONMENT_SET_PIXEL_FORMAT)
        return *(enum retro_pixel_format *)data == RETRO_PIXEL_FORMAT_XRGB8888;
    return cmd == RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS;
}
static void video(const void *pixels, unsigned w, unsigned h, size_t pitch) {
    if (pixels && pitch >= w * 4) {
        frames++;
        width = w;
        height = h;
    }
}
static void sample(int16_t l, int16_t r) { audio_frames++; }
static size_t batch(const int16_t *samples, size_t count) { audio_frames += count; return count; }
static void poll(void) {}
static int16_t input(unsigned port, unsigned type, unsigned index, unsigned key) { return 0; }
int main(int argc, char **argv) {
    if (argc != 2) return 2;
    retro_set_environment(env);
    retro_set_video_refresh(video);
    retro_set_audio_sample(sample);
    retro_set_audio_sample_batch(batch);
    retro_set_input_state(input);
    retro_set_input_poll(poll);
    retro_init();
    struct retro_game_info game = {.path = argv[1]};
    if (!retro_load_game(&game)) { fprintf(stderr, "load rejected\n"); return 3; }
    for (int i = 0; i < 12; i++) retro_run();
    size_t size = retro_serialize_size();
    void *state = size ? malloc(size) : NULL;
    bool restored = state && retro_serialize(state, size) && retro_unserialize(state, size);
    retro_run();
    printf("video=%u %ux%u audio_frames=%zu state_size=%zu restored=%d\n", frames, width, height, audio_frames, size, (int)restored);
    free(state);
    retro_unload_game();
    retro_deinit();
    return !(frames && width == 240 && height == 320 && restored);
}
