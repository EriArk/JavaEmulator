// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "board.h"

namespace pocket {
struct GameComMedia {
    uint32_t firmware, firstSize, carts;
};
Board gamecom(const char *biosDir, const char *first, const char *second,
              const char *saves, GameComMedia &identity);
bool gamecom_flush();
void gamecom_close();
void gamecom_pen(int cell);
unsigned gamecom_slot();
} // namespace pocket
