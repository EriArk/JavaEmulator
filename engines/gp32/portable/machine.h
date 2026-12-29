/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "board.h"
#include <stddef.h>

bool gp_open(const char *path, const char *saves);
void gp_close(void);
size_t retro_serialize_size(void);
bool retro_serialize(void *out, size_t bytes);
bool retro_unserialize(const void *in, size_t bytes);
