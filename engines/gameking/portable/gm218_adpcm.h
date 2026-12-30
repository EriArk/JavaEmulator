// SPDX-License-Identifier: GPL-3.0-only
// GM-218 homebrew sound format. See docs/checks/2026-12-30-gameking-service.md.
#pragma once
#include <algorithm>
#include <stddef.h>
#include <stdint.h>

namespace pocket::gm218 {
// Command $44 selects one sample every 16, 14, ... 4 ticks of CPU/128.
// Zero rejects an unsupported index. Keep the period exact at 6 MHz.
constexpr unsigned sampleCycles(unsigned index) {
    return index < 7 ? 256 * (8 - index) : 0;
}

// The caller supplies magnitudes and changes in whole rows (-1 for a
// downward step). No system tables or replacement values are built in.
struct AdpcmTables {
    uint8_t magnitude[32][8];
    int8_t rowChange[16];
};

// Decode one sound into a separate output buffer. Pass the length from
// the sound table plus one for its zero pad. Only the low half of the pad plays.
// Return the number of signed samples, or zero without writing on error.
inline size_t decodePaddedSound(const AdpcmTables &tables, const uint8_t *data,
                                size_t bytes, int8_t *out, size_t capacity) {
    if (!data || !out || bytes < 2 || bytes > 65536 || data[bytes - 1] != 0) return 0;
    const size_t samples = 2 * bytes - 1;
    if (capacity < samples) return 0;

    int level = 0, row = 0;
    for (size_t i = 0; i < samples; ++i) {
        const unsigned code = (data[i / 2] >> (4 * (i & 1))) & 15;
        const int distance = tables.magnitude[row][code & 7];
        level = std::clamp(level + (code < 8 ? distance : -distance), -128, 127);
        row = std::clamp(row + tables.rowChange[code], 0, 31);
        out[i] = static_cast<int8_t>(level);
    }
    return samples;
}
} // namespace pocket::gm218
