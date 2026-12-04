/* SPDX-License-Identifier: GPL-3.0-only */
#include <libretro.h>
#include <stdio.h>
#include <stdlib.h>

static unsigned frames;

static bool environment(unsigned command, void *data) {
    return command == RETRO_ENVIRONMENT_SET_PIXEL_FORMAT &&
           *(enum retro_pixel_format *)data == RETRO_PIXEL_FORMAT_RGB565;
}

static void video(const void *data, unsigned width, unsigned height, size_t pitch) {
    if (data && width && height && pitch >= width * sizeof(uint16_t)) frames++;
}

static size_t audio(const int16_t *samples, size_t count) { return count; }
static void poll_input(void) {}
static int16_t input(unsigned port, unsigned device, unsigned index, unsigned id) { return 0; }

/* Pass raw or compressed MGW files. Prefix a path with ! to expect Lua
 * initialization failure after retro_load_game has accepted the archive. */
static bool check_cabinet(const char *path) {
    bool expect_frames = *path != '!';
    if (!expect_frames) path++;
    FILE *file = fopen(path, "rb");
    if (!file) return false;
    bool ok = false;
    if (fseek(file, 0, SEEK_END) == 0) {
        long size = ftell(file);
        rewind(file);
        void *data = size > 0 ? malloc(size) : NULL;
        struct retro_game_info info = { .path = path, .data = data, .size = size };
        bool loaded = data && fread(data, 1, size, file) == (size_t)size && retro_load_game(&info);
        free(data);
        if (loaded) {
            frames = 0;
            retro_run();
            retro_run();
            ok = frames == (expect_frames ? 2 : 0);
            retro_unload_game();
        }
    }
    fclose(file);
    return ok;
}

int main(int argc, char **argv) {
    if (argc < 2) return 2;
    retro_set_environment(environment);
    retro_set_video_refresh(video);
    retro_set_audio_sample_batch(audio);
    retro_set_input_poll(poll_input);
    retro_set_input_state(input);
    for (int pass = 0; pass < 3; ++pass) {
        for (int i = 1; i < argc; ++i) {
            retro_init();
            bool ok = check_cabinet(argv[i]);
            retro_deinit();
            if (!ok) {
                fprintf(stderr, "Cabinet check failed on pass %d: %s\n", pass + 1, argv[i]);
                return 1;
            }
        }
    }
    return 0;
}
