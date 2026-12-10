// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif
void panel_origin(unsigned left, unsigned top);
void panel_byte(int data, uint8_t value);
uint32_t *board_pixels(void);
unsigned board_generation(void);
#ifdef __cplusplus
}
#endif
