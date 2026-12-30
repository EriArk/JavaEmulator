// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "elf_loader.h"
#include <stdexcept>

namespace wave {
using u8 = uint8_t;
using u16 = uint16_t;
using u32 = uint32_t;
using u64 = uint64_t;

// The service loop checks every guest call. Keep literal diagnostics allocation-free on success.
inline void require(bool ok, const char* message) {
    if (!ok) throw std::runtime_error(message);
}

struct Program : ElfImage {
    static constexpr u32 base = 0x100000, limit = 0x2100000;
    bool hard_float = false;
    u32 init = 0;
    explicit Program(const std::string& path);
    bool executable(u32 addr) const;
    bool mapped(u32 addr, u32 size) const;
};
} // namespace wave
