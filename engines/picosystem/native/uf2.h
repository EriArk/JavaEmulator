// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <array>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <vector>
namespace picosystem {
static inline uint32_t read32(const uint8_t *p) {
    return uint32_t(p[0]) | uint32_t(p[1]) << 8 | uint32_t(p[2]) << 16 | uint32_t(p[3]) << 24;
}

static inline bool loadFirmware(const char *path, uint8_t *flash) {
    constexpr uint32_t flashBase = 0x10000000;
    constexpr uint32_t flashSize = 16 * 1024 * 1024;
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    const std::streamoff length = input.tellg();
    if (length <= 0 || length % 512 || length / 512 > flashSize) return false;
    const auto blockCount = static_cast<uint32_t>(length / 512);
    std::vector<bool> seen(blockCount);
    input.seekg(0);
    std::array<uint8_t, 512> block{};
    bool bootBlock = false;
    for (uint32_t i = 0; i < blockCount; ++i) {
        if (!input.read(reinterpret_cast<char *>(block.data()), block.size())) return false;
        const auto word = [&](size_t offset) { return read32(block.data() + offset); };
        const auto flags = word(8), address = word(12), size = word(16), number = word(20);
        if (word(0) != 0x0a324655 || word(4) != 0x9e5d5157 || word(508) != 0x0ab16f30 ||
            word(24) != blockCount || number >= blockCount || seen[number]) return false;
        seen[number] = true;
        if (flags & 1) continue; // UF2 metadata marked "not main flash"
        if ((flags & 0x1000) || ((flags & 0x2000) && word(28) != 0xe48bff56) ||
            size == 0 || size > 476 || address < flashBase || address - flashBase > flashSize - size)
            return false;
        auto *dest = flash + (address - flashBase);
        std::memcpy(dest, block.data() + 32, size);
        if (address == flashBase) bootBlock = true;
    }
    return bootBlock;
}

}
