// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include "vm.h"
#include <algorithm>

namespace exn::fixture {
inline void put16(Buffer &b, size_t offset, Word value) {
    b.at(offset) = Byte(value);
    b.at(offset + 1) = Byte(value >> 8);
}

inline void put32(Buffer &b, size_t offset, Word value) {
    put16(b, offset, value);
    put16(b, offset + 2, value >> 16);
}

constexpr Word code = 0x50;
constexpr std::string_view title = "sample.Probe";

inline Buffer synthetic() {
    Buffer game(code);
    put32(game, 0, 0x4558454e);
    put32(game, 4, 0x80);
    std::copy(title.begin(), title.end(), game.begin() + 0x14);
    put32(game, 0x34, 3);
    put32(game, 0x38, 0x4c);
    put32(game, 0x3c, 0x4e);
    put32(game, 0x40, 0x4e);
    put32(game, 0x44, code);
    game[0x48] = 6;
    game[0x49] = 0xff;
    game[0x4a] = 3;
    game[0x4e] = 42;

    // Class 54 extends Gamelet and implements CommandListener. Member tables
    // start immediately after the last ten-byte record of the previous one.
    Buffer b(0x98);
    put32(b, 0, 0x50564334);
    put16(b, 4, b.size());
    put16(b, 6, 0x100);
    put32(b, 8, 0x27dd);
    put32(b, 0x0c, classHash(title));
    put16(b, 0x14, 0xa1);
    put16(b, 0x18, 1);
    put16(b, 0x1c, 0x2e);
    put16(b, 0x1e, 0x32);
    put16(b, 0x20, 0x4a);
    put16(b, 0x22, 0x62);
    put16(b, 0x24, 0x70);
    put16(b, 0x26, 0x7c);
    put16(b, 0x28, 0x64);
    put16(b, 0x2a, 2);
    put16(b, 0x2c, 0x4c);
    put16(b, 0x2e, 1);
    put16(b, 0x30, 0x68);

    put16(b, 0x32, 2);
    put32(b, 0x34, memberHash("time", "J"));
    put16(b, 0x3a, 0x6e);
    put32(b, 0x40, memberHash("table", "[J"));
    put16(b, 0x44, 8);
    put16(b, 0x46, 0x16e);

    put16(b, 0x4a, 2);
    put32(b, 0x4c, memberHash("<init>", "()V"));
    put16(b, 0x50, 1);
    put16(b, 0x54, 0x88);
    put32(b, 0x58, memberHash("onInit", "()V"));
    put16(b, 0x5c, 1);
    put16(b, 0x60, 0x90);

    put16(b, 0x62, 3);
    put32(b, 0x64, 14);
    put32(b, 0x68, 12);
    put32(b, 0x6c, 54);
    put16(b, 0x70, 1);
    put32(b, 0x74, memberHash("time", "J"));
    put16(b, 0x78, 0x6e);
    put16(b, 0x7a, 0x6c);
    put16(b, 0x7c, 1);
    put32(b, 0x80, memberHash("<init>", "()V"));
    put16(b, 0x86, 0x64);
    for (Word p : {0x88, 0x90}) {
        put16(b, p + 2, 1);
        b[p + 6] = 0xb1;
    }
    game.insert(game.end(), b.begin(), b.end());
    return game;
}

} // namespace exn::fixture
