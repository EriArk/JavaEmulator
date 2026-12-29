// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "../board.h"

namespace pocket {
struct VSmileMedia {
    uint32_t firmware, cartBytes, cartCRC;
};

// One session at a time. Use the installed (already normalized) firmware
// file and game.bin, or "" for the system card. An empty Board means failure.
Board vsmile(const char *firmware, const char *cartridge, VSmileMedia &identity);
void vsmile_close();

// The first unsupported opcode stops execution. Addresses are in words.
struct VSmileStatus {
    uint32_t pc;
    uint16_t opcode;
    bool halted;
};
VSmileStatus vsmile_status();
} // namespace pocket
