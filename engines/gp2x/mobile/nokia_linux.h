/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif

/* One guest per library. Serialize all calls on the host.
 * Pass the installed card.pkg and LinuxPhoneDeb.arguments() with newline
 * separators. The caller supplies an existing, private per-card directory
 * dedicated to this core. Never point it at the original virtual disk.
 */
enum { NOKIA_N900 = 63, NOKIA_N9 = 64, NOKIA_HEIGHT = 480,
       NOKIA_RATE = 48000, NOKIA_STEREO_SAMPLES = 1600 };
#define NOKIA_API __attribute__((visibility("default")))
NOKIA_API bool nokia_open(unsigned shelf, const char *deb, const char *args, const char *directory);
NOKIA_API bool nokia_close(void);
NOKIA_API const char *nokia_error(void);
NOKIA_API bool nokia_done(void);
NOKIA_API unsigned nokia_width(void); /* 800 or 854 */

/* One 60 Hz time slice, with 800 interleaved stereo frames even when
 * nothing was drawn. True means a new SDL presentation. Screen pixels
 * are opaque ARGB8888. Counts are in elements, not bytes. */
NOKIA_API bool nokia_step(uint32_t *screen, size_t pixels, int16_t *pcm, size_t samples);
NOKIA_API bool nokia_screen(uint32_t *screen, size_t pixels);
NOKIA_API uint64_t nokia_presented(void); /* Monotonic since open, excludes redraws. */
NOKIA_API void nokia_key(unsigned sdl_key, bool down);
NOKIA_API void nokia_touch(int panel_x, int panel_y, bool down);
NOKIA_API bool nokia_pause(bool paused);
NOKIA_API bool nokia_flush(void);
NOKIA_API bool nokia_checkpoint(bool save); /* Read restored pixels with nokia_screen. */
#undef NOKIA_API
#ifdef __cplusplus
}
#endif
