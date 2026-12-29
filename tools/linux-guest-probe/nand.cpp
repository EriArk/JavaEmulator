// SPDX-License-Identifier: GPL-3.0-only
// Generated service backup with two noncontiguous blocks of inert marker bytes.
#include "spitz_nand.h"
#include <bit>
#include <cassert>
#include <cstdio>
#include <cstring>

namespace {
constexpr size_t block = 32 * 512, rawBlock = 32 * 528, record = 16 + rawBlock;
void put(uint8_t *p, uint32_t word) {
    for (unsigned i = 0; i < 4; ++i) p[i] = word >> (8 * i);
}
void tag(uint8_t *spare, unsigned logical) {
    const unsigned value = (logical << 1) | (std::popcount(logical) & 1);
    for (int i : {8, 10, 12}) {
        spare[i] = value;
        spare[i + 1] = value >> 8;
    }
}
}

int main() {
    std::vector<uint8_t> backup(16 + 1024 * record, 0xff), raw, payload;
    std::memcpy(backup.data(), "[I]JFFS2TOP:", 12);
    put(backup.data() + 12, 0x6a0000);
    for (unsigned i = 0; i < 1024; i++) {
        auto *entry = backup.data() + 16 + i * record;
        put(entry, i * block);
        std::memcpy(entry + 4, "[GL]", 4);
    }
    auto *first = backup.data() + 32 + 4 * record;
    auto *second = backup.data() + 32 + 2 * record;
    tag(first + block, 56);
    tag(second + block, 57);
    put(first + 0x24, 0x016f2818);
    put(first + 0x28, 0);
    put(first + 0x2c, block + 4);
    std::memcpy(first + block - 4, "ABCD", 4);
    std::memcpy(second, "EFGH", 4);
    assert(!spitzImportDbk(backup.data(), backup.size() - 1, raw));
    backup[20] = '?';
    assert(!spitzImportDbk(backup.data(), backup.size(), raw));
    backup[20] = '[';
    assert(spitzImportDbk(backup.data(), backup.size(), raw));
    assert(raw.size() == spitzNandRawSize);
    assert(spitzExtractKernel(raw.data(), raw.size(), payload));
    assert(payload.size() == block + 4);
    assert(std::memcmp(payload.data() + block - 4, "ABCDEFGH", 8) == 0);
    raw[2 * rawBlock + 512 + 4] = 0;
    assert(!spitzExtractKernel(raw.data(), raw.size(), payload));
    raw[2 * rawBlock + 512 + 4] = 0xff;
    tag(raw.data() + 6 * rawBlock + 512, 56);
    assert(!spitzExtractKernel(raw.data(), raw.size(), payload));
    puts("Zaurus generated backup and logical block checks passed");
}
