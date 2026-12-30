// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stddef.h>
#include <stdint.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif
bool pocket_open(const char *command, unsigned *width, unsigned *height);
bool pocket_open_with_saves(const char *command, const char *saves, unsigned *width, unsigned *height);
bool pocket_flush(void);
bool pocket_is_early_handheld(void);
bool pocket_can_replace_state(const void *in, size_t bytes);
bool pocket_is_leapster(void);
bool pocket_uses_pen(void);
void pocket_pen(int cell);
unsigned pocket_slot(void);
void pocket_close(void);
void pocket_paddle(unsigned position);
void pocket_frame(unsigned buttons, uint32_t *pixels, int16_t *stereo);
// Query on the emulation thread after a frame. Both outputs are optional.
// V.Smile addresses are words. Leapster addresses and opcodes are full 32-bit
// values with byte addressing. The diagnostic string is static or null.
bool pocket_fault(unsigned *address, unsigned *opcode);
const char *pocket_fault_detail(unsigned *address, unsigned *opcode);
size_t retro_serialize_size(void);
bool retro_serialize(void *out, size_t bytes);
bool retro_unserialize(const void *in, size_t bytes);
#ifdef __cplusplus
}
#endif
