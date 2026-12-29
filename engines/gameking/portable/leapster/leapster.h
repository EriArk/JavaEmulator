// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "../board.h"

namespace pocket {
enum class LeapsterModel : uint32_t { Original, Second, Cip3, Connected };
struct LeapsterMedia {
    uint32_t firmware, cartBytes, cartCRC;
    LeapsterModel model;
};

// One session on the emulation thread. The player supplies an installed raw
// system file and optionally game.bin. Use "" for a system-only launch.
// Passing Second selects CIP3 or Connected for the corresponding known image.
// Pass existing directories dedicated to portable saves, or nullptr for
// volatile storage. An empty Board means failure, including invalid saves.
Board leapster(const char *firmware, const char *cartridge, LeapsterModel model,
               const char *saves, const char *consoleSaves, LeapsterMedia &identity);
void leapster_pen(int cell); // (row << 8) | column, or -1 to release
bool leapster_flush();
void leapster_close(); // call flush first, check its result before discarding

enum class LeapsterFault : uint32_t { None, Instruction, Fetch, Transfer, Budget };
struct LeapsterStatus {
    uint64_t frames, instructions;
    uint32_t pc, opcode, interrupts;
    LeapsterFault fault;
    bool sleeping;
};
LeapsterStatus leapster_status();
} // namespace pocket
