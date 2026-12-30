// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "board.h"

namespace pocket {
// Run the same board checks as snapshot(). Loading the old slot here would
// rewind the current game just before saving it.
template<class T> bool validCopy(const uint8_t *data, bool (*valid)(const T &)) {
    static_assert(std::is_trivially_copyable_v<T>);
    T candidate;
    std::memcpy(&candidate, data, sizeof(candidate));
    return valid(candidate);
}

bool validGameKingState(const uint8_t *data);
bool validHartungState(const uint8_t *data);
bool validEpochState(const uint8_t *data);
}
