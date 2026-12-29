// SPDX-License-Identifier: GPL-3.0-only
// Dedicated process: DOSBox coroutines, keyboard callbacks and shutdown all use one thread.
#include "libretro.h"
#ifndef GEOS_HOST
#include <aaudio/AAudio.h>
#endif
#include <errno.h>
#include <fcntl.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

enum { WIDTH = 640, HEIGHT = 200 };
static uint32_t lcd[WIDTH * HEIGHT], previous[WIDTH * HEIGHT];
static FILE *display;
static int format, stopped, paused, first = 1, speed = 100;
static const char *directory;
static retro_keyboard_event_t keyboard;
#ifdef GEOS_PORTABLE
__attribute__((visibility("default"), used))
const char abyssme_nokiageos_portable_v1[] = "DOSBox-SVN cde336e8, interpreter, FAT16";
static bool held[RETROK_LAST];
#endif
#ifndef GEOS_HOST
static AAudioStream *audio;
#endif
static void log_core(enum retro_log_level level, const char *message, ...) {
    if (level < RETRO_LOG_WARN)
        return;
    va_list args;
    va_start(args, message);
    vfprintf(stderr, message, args);
    va_end(args);
}
static bool environment(unsigned cmd, void *data) {
    switch (cmd) {
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            ((struct retro_log_callback *)data)->log = log_core;
            return true;
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
        case RETRO_ENVIRONMENT_GET_CONTENT_DIRECTORY:
            *(const char **)data = directory;
            return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
            format = *(enum retro_pixel_format *)data;
            return true;
        case RETRO_ENVIRONMENT_SET_KEYBOARD_CALLBACK:
            keyboard = ((struct retro_keyboard_callback *)data)->callback;
            return true;
        case RETRO_ENVIRONMENT_GET_CAN_DUPE:
            *(bool *)data = true;
            return true;
        case RETRO_ENVIRONMENT_SET_GEOMETRY:
            return true;
        case RETRO_ENVIRONMENT_SHUTDOWN:
            stopped = 1;
            return true;
        default:
            return false;
    }
}
static void video(const void *frame, unsigned w, unsigned h, size_t pitch) {
    if (!frame || w != WIDTH || h < HEIGHT)
        return;
    // Nokia's DOS video driver puts the handset LCD at the top of its VGA surface.
    for (unsigned y = 0; y < HEIGHT; y++) {
        const uint8_t *row = (const uint8_t *)frame + y * pitch;
        for (unsigned x = 0; x < WIDTH; x++) {
            uint32_t c;
            if (format == RETRO_PIXEL_FORMAT_XRGB8888)
                c = ((const uint32_t *)row)[x];
            else {
                unsigned v = ((const uint16_t *)row)[x], six = format == RETRO_PIXEL_FORMAT_RGB565;
                c = (((v >> (six ? 11 : 10)) & 31) * 255 / 31) << 16;
                c |= (((v >> 5) & (six ? 63 : 31)) * 255 / (six ? 63 : 31)) << 8;
                c |= (v & 31) * 255 / 31;
            }
            lcd[y * WIDTH + x] = 0xff000000 | c;
        }
    }
    // A one-byte record still tells the shared FPS counter about a delivered frame.
    int changed = first || memcmp(lcd, previous, sizeof(lcd));
    if (fputc(changed ? (h == 480 ? 'G' : 'F') : '=', display) == EOF) {
        stopped = 1;
        return;
    }
    if (changed) {
        if (fwrite(lcd, 1, sizeof(lcd), display) != sizeof(lcd))
            stopped = 1;
        memcpy(previous, lcd, sizeof(lcd));
        first = 0;
    }
    fflush(display);
}
static size_t pcm(const int16_t *p, size_t n) {
#ifndef GEOS_HOST
    if (audio && !paused && speed == 100)
        AAudioStream_write(audio, p, n, 10000000);
#endif
    return n;
}
static void sample(int16_t left, int16_t right) {
    int16_t s[] = {left, right};
    pcm(s, 1);
}
static void poll_keys(void) {}
static int16_t input(unsigned p, unsigned d, unsigned i, unsigned id) {
    return 0;
}
static void open_audio(int rate) {
#ifndef GEOS_HOST
    AAudioStreamBuilder *b = NULL;
    if (AAudio_createStreamBuilder(&b) != AAUDIO_OK)
        return;
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setChannelCount(b, 2);
    AAudioStreamBuilder_setSampleRate(b, rate);
    AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_GAME);
    if (AAudioStreamBuilder_openStream(b, &audio) == AAUDIO_OK)
        AAudioStream_requestStart(audio);
    AAudioStreamBuilder_delete(b);
#endif
}
static void commands(void) {
    static unsigned char msg[3];
    static int used;
    ssize_t n;
    while ((n = read(STDIN_FILENO, msg + used, 3 - used)) > 0) {
        used += n;
        if (used < 3)
            continue;
        used = 0;
        unsigned v = (msg[1] << 8) | msg[2];
        switch (msg[0]) {
            case 'Q':
                stopped = 1;
                break;
            case 'P':
                paused = v;
#ifdef GEOS_PORTABLE
                if (paused) {
                    for (unsigned key = 0; key < RETROK_LAST; key++) {
                        if (held[key] && keyboard)
                            keyboard(false, key, 0, 0);
                        held[key] = false;
                    }
                    fflush(NULL);
                }
#endif
                break;
            case 'S':
                if (v >= 10 && v <= 1000)
                    speed = v;
                break;
            case 'D':
            case 'U':
#ifdef GEOS_PORTABLE
                if (v >= RETROK_LAST || paused)
                    break;
                held[v] = msg[0] == 'D';
#endif
                if (keyboard)
                    keyboard(msg[0] == 'D', v, 0, 0);
                break;
        }
    }
    if (n == 0 || (errno != EAGAIN && errno != EINTR))
        stopped = 1;
}
static int64_t nanoseconds(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (int64_t)t.tv_sec * 1000000000 + t.tv_nsec;
}
int main(int argc, char **argv) {
    if (argc != 3)
        return 2;
    display = fdopen(dup(STDOUT_FILENO), "wb");
    if (!display || dup2(STDERR_FILENO, STDOUT_FILENO) < 0)
        return 2;
    directory = argv[2];
    fcntl(STDIN_FILENO, F_SETFL, O_NONBLOCK);
    retro_set_environment(environment);
    retro_set_video_refresh(video);
    retro_set_audio_sample(sample);
    retro_set_audio_sample_batch(pcm);
    retro_set_input_poll(poll_keys);
    retro_set_input_state(input);
    retro_init();
    struct retro_game_info g = {.path = argv[1]};
    if (!retro_load_game(&g))
        return 1;
    retro_set_controller_port_device(0, RETRO_DEVICE_KEYBOARD);
    struct retro_system_av_info av;
    retro_get_system_av_info(&av);
    open_audio(av.timing.sample_rate > 0 ? (int)av.timing.sample_rate : 44100);
    int64_t tick = (int64_t)(1000000000.0 / (av.timing.fps > 0 ? av.timing.fps : 60)),
            deadline = nanoseconds();
    while (!stopped) {
        commands();
        if (stopped)
            break;
        if (paused) {
            usleep(5000);
            deadline = nanoseconds();
            continue;
        }
        retro_run();
        deadline += tick * 100 / speed;
        int64_t left = deadline - nanoseconds();
        if (left > 0)
            usleep(left / 1000);
        else if (left < -50000000)
            deadline = nanoseconds();
    }
#ifndef GEOS_HOST
    if (audio)
        AAudioStream_close(audio);
#endif
#ifdef GEOS_PORTABLE
    fflush(NULL);
#endif
    retro_unload_game();
    retro_deinit();
    return 0;
}
