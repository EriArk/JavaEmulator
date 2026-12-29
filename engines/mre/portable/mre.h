/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

enum { MRE_WIDTH = 240, MRE_HEIGHT = 320, MRE_SAMPLES = 1470 };
bool mre_open(const char *file, const char *saves);
void mre_close(void);
void mre_key(unsigned event, int code);
void mre_pen(unsigned event, int x, int y);
bool mre_frame(uint16_t *pixels, int16_t *stereo);
const char *mre_error(void);
size_t retro_serialize_size(void);
bool retro_serialize(void *out, size_t bytes);
bool retro_unserialize(const void *in, size_t bytes);
