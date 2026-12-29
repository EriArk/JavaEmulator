// SPDX-License-Identifier: GPL-3.0-only
// Deliberately limited libretro endpoint for the production runner's pipe protocol.
#include "libretro.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static retro_environment_t environment;
static retro_video_refresh_t display;
static uint32_t screen[640 * 480];
static int keys, frames;
static FILE *events;

static void key(bool down, unsigned code, uint32_t character, uint16_t modifiers) {
    fprintf(events, "%c%u\n", down ? 'D' : 'U', code);
    fflush(events);
    keys += down ? 1 : -1;
}

void retro_set_environment(retro_environment_t cb) { environment = cb; }
void retro_set_video_refresh(retro_video_refresh_t cb) { display = cb; }
void retro_set_audio_sample(retro_audio_sample_t cb) {}
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) {}
void retro_set_input_poll(retro_input_poll_t cb) {}
void retro_set_input_state(retro_input_state_t cb) {}
void retro_set_controller_port_device(unsigned port, unsigned device) {
    if (port || device != RETRO_DEVICE_KEYBOARD)
        abort();
}
void retro_init(void) {
    struct retro_keyboard_callback keyboard = {key};
    enum retro_pixel_format format = RETRO_PIXEL_FORMAT_XRGB8888;
    environment(RETRO_ENVIRONMENT_SET_PIXEL_FORMAT, &format);
    environment(RETRO_ENVIRONMENT_SET_KEYBOARD_CALLBACK, &keyboard);
}
bool retro_load_game(const struct retro_game_info *info) {
    char config[1024] = {0};
    FILE *f = fopen(info->path, "rb");
    if (!f || !fread(config, 1, sizeof(config) - 1, f))
        return false;
    fclose(f);
    if (!strstr(config, "imgmount c portable.img") || !strstr(config, "LOADER.EXE"))
        return false;
    events = fopen("events.txt", "w");
    return events != NULL;
}
void retro_get_system_av_info(struct retro_system_av_info *av) {
    av->timing.fps = 30;
    av->timing.sample_rate = 44100;
}
void retro_run(void) {
    if (++frames > 300)
        exit(2);
    display(NULL, 640, 480, 640 * 4);
    if (frames <= 2 || keys) {
        screen[0] = keys ? 0x123456 : 0xfedcba;
        screen[640 * 200 - 1] = 0x112233;
        screen[640 * 200] = 0x999999;
        display(screen, 640, 480, 640 * 4);
    }
}
void retro_unload_game(void) {
    fprintf(events, "closed %d\n", keys);
    fclose(events);
}
void retro_deinit(void) {}
