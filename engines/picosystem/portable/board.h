// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdint.h>
#include <stdbool.h>
#ifdef __cplusplus
extern "C" {
#endif
uint8_t *pico_reset(const uint8_t *boot);
bool pico_boot(void);
const uint32_t *pico_step(int mask);
#ifdef __cplusplus
}
#endif
