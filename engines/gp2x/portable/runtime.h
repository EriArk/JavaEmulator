// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdbool.h>
#include <stdint.h>
#include <stddef.h>
#ifdef __cplusplus
extern "C" {
#endif

// There is one interpreter in the dedicated Android process. All calls are
// serialized by the frontend, including checkpoint and battery writes.
__attribute__((visibility("default"))) bool gph_open(const char *pack, const char *saves);
__attribute__((visibility("default"))) void gph_close(void);
__attribute__((visibility("default"))) bool gph_frame(uint32_t buttons, uint32_t *screen, int16_t *pcm);
__attribute__((visibility("default"))) void gph_touch(int x, int y);
__attribute__((visibility("default"))) void gph_axes(int x, int y);
__attribute__((visibility("default"))) const char *gph_error(void);
__attribute__((visibility("default"))) bool gph_done(void);
__attribute__((visibility("default"))) bool gph_flush(void);
__attribute__((visibility("default"))) unsigned gph_presented(void);
__attribute__((visibility("default"))) bool gph_checkpoint(bool save);
__attribute__((visibility("default"))) bool gph_screen(uint32_t *screen);
#ifdef __cplusplus
}
#endif
