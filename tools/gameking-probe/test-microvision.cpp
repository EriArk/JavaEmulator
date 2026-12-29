// SPDX-License-Identifier: GPL-3.0-only
// Link with engines/gameking/portable/microvision.cpp using C++17.
// Synthetic instruction sequences only. No external cartridge or BIOS.
#include "../../engines/gameking/portable/board.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cstdio>
#include <vector>

namespace {
using Bytes = std::vector<uint8_t>;
using pocket::Board;
using pocket::microvision_paddle;

struct Output {
    std::array<uint32_t, 256> pixels;
    std::array<int16_t, 1600> audio;
};

Board open(const Bytes &rom, unsigned hz = 0, unsigned pla = 0, bool paddle = false,
           unsigned mask = 0) {
    Board b = pocket::microvision(rom.data(), rom.size(), hz, pla, paddle, mask);
    assert(b.width == 16 && b.height == 16 && b.frame && b.bytes);
    return b;
}

Output run(Board b, unsigned buttons = 0) {
    Output o;
    o.pixels.fill(0xdeadbeef);
    o.audio.fill(32767);
    b.frame(buttons, o.pixels.data(), o.audio.data());
    for (auto p : o.pixels) assert(p == (p & 255) * 0x010101);
    for (int j = 0; j < 1600; j += 2)
        assert(o.audio[j] == o.audio[j+1] && o.audio[j] >= -8192 && o.audio[j] <= 8192);
    return o;
}

Bytes save(Board b) {
    Bytes data(b.bytes);
    b.save(data.data());
    return data;
}

// Physical addresses in one TMS1100 page, starting at reset offset zero.
constexpr uint8_t order[] = {
     0,  1,  3,  7, 15, 31, 63, 62, 61, 59, 55, 47, 30, 60, 57, 51,
    39, 14, 29, 58, 53, 43, 22, 44, 24, 48, 33,  2,  5, 11, 23, 46,
    28, 56, 49, 35,  6, 13, 27, 54, 45, 26, 52, 41, 18, 36,  8, 17,
    34,  4,  9, 19, 38, 12, 25, 50, 37, 10, 21, 42, 20, 40, 16, 32
};

void page(Bytes &rom, unsigned number, const Bytes &code) {
    assert(code.size() <= 64);
    for (size_t j = 0; j < code.size(); ++j) rom[64 * number + order[j]] = code[j];
}

Bytes tmsPanel(unsigned column, bool latch = true) {
    // Select R8, R9 or R10 and shift K,0,0,0,8,0,0,0 into the LCD.
    const uint8_t select[] = {0x41, 0x49, 0x45};
    Bytes code = {select[column], 0x0d, 0x46, 0x0c, 0x4e, 0x0c, 0x08};
    for (int j = 0; j < 8; ++j) {
        if (j) code.insert(code.end(), {uint8_t(j == 4 ? 0x41 : 0x40), 0x23});
        code.insert(code.end(), {0x0a, 0x4e, 0x0d}); // TDO, TCY 7, SETR
        if (j < 7) code.push_back(0x0c);
    }
    if (latch) code.insert(code.end(), {0x46, 0x0d});
    code.push_back(0x80);
    Bytes rom(2048);
    page(rom, 15, code);
    return rom;
}

Bytes intelPanel(unsigned drive, bool reverse) {
    // Ground a column or a row, read the complementary half of P0.
    Bytes code = {0x23, uint8_t(255 ^ (1 << drive)), 0x90, 0x08, 0x37,
                  0x53, uint8_t(reverse ? 7 : 0xf0)};
    if (reverse) code.push_back(0x47);
    for (int j = 0; j < 8; ++j) {
        if (j) code.insert(code.end(), {0x23, uint8_t(j == 7 ? 0x10 : 0)});
        code.insert(code.end(), {0x39, 0x43, 2, 0x39}); // P1 low then high clock
    }
    code.insert(code.end(), {0x43, 1, 0x39, 0x04, 0}); // latch, JMP 0
    code.resize(1024);
    return code;
}

void pixel(const Output &o, int x = -1, int y = -1) {
    for (int j = 0; j < 256; ++j)
        assert(o.pixels[j] == (j == 16 * y + x ? 0u : 0xffffffu));
}

void panel() {
    // Top to bottom, left to right, in the existing frontend's button IDs.
    const unsigned buttons[] = {9,1,2, 0,3,8, 10,11,12, 13,14,15};
    for (unsigned n = 0; n < 12; ++n) {
        unsigned col = 2 - n % 3, row = 3 - n / 3;
        unsigned key = 1u << buttons[n], mask = 1u << (4 * col + row);
        Bytes t = tmsPanel(col), i = intelPanel(col, false), rev = intelPanel(4 + row, true);
        pixel(run(open(t), key), 3, row);
        pixel(run(open(t, 350000, 1), key), 0, 3 - row);
        pixel(run(open(i), key), 15, 3 - row);
        pixel(run(open(rev), key), 15, 3 - col);
        pixel(run(open(t, 0, 0, false, mask), key));
        pixel(run(open(i, 0, 0, false, mask), key));
    }
    Bytes t = tmsPanel(0, false);
    pixel(run(open(t), 0xffff)); // Clock pulses alone must never transfer.
    t = tmsPanel(0);
    Board b = open(t);
    pixel(run(b, 1 << 15), 3, 0);
    pixel(run(b), 3, 0); // LCD persistence on key release
    for (int j = 0; j < 36; ++j) run(b);
    pixel(run(b));
}

void processors() {
    Bytes t(2048);
    // TCMIY increments Y from 0 to 1 and leaves the branch enabled.
    page(t, 15, {0x68, 0x87, 0x83, 0x40, 0x0d, 0x9f});
    assert(run(open(t)).audio.back() == -8192);
    // Change chapter, call page 2. Write 9 at X=3,Y=15, wrap Y, read
    // back and add 7. Only a carry and Y=0 on return will drive R0.
    page(t, 15, {0x14, 0x0b, 0xc0, 0x0d, 0x8f});
    page(t, 18, {0x2e, 0x4f, 0x69, 0x04, 0x21, 0x76, 0xbd, 0x80, 0x20, 0x0f});
    assert(run(open(t)).audio.back() == -8192);

    // Indirect RAM, packed BCD 55+45, call page 1, wait for timer wrap
    // from FF, stop and return A=1. Failure loops silently at offset 17.
    Bytes i = {0xb8,0x7f, 0xb0,0x45, 0x23,0x55, 0x60,0x57, 0xe6,17, 0x96,17,
               0x34,0, 0x3a, 0x04,15, 0x04,17};
    i.resize(256);
    i.insert(i.end(), {0x23,255, 0x62,0x55, 0x16,8, 0x24,4, 0x65,0x42,0x17,0x83});
    i.resize(1024);
    auto o = run(open(i));
    assert(o.audio[32] == 0 && o.audio[64] == 8192 && o.audio.back() == 8192);

    // Count one falling edge on T1, then send the count to the speaker.
    i = {0x45, 0x27, 0x3a, 0x56,3, 0x65, 0x42, 0x3a, 0x04,8};
    i.resize(1024);
    assert(run(open(i, 0, 0, true)).audio.back() == 8192);
    assert(run(open(i)).audio.back() == 0);
}

void replay(const Bytes &rom, unsigned hz, bool paddle) {
    Board b = open(rom, hz, 0, paddle);
    run(b, 1 << 15);
    Bytes before = save(b);
    auto out = run(b, 1 << 7);
    Bytes after = save(b);
    assert(before != after);
    Bytes bad = before;
    std::fill_n(bad.begin() + 4, 4, 255); // impossible clock phase
    assert(!b.load(bad.data()) && save(b) == after);
    assert(b.load(before.data()));
    auto check = [&] {
        auto repeated = run(b, 1 << 7);
        assert(out.pixels == repeated.pixels && out.audio == repeated.audio && save(b) == after);
    };
    check();
    b = open(rom, hz, 0, paddle);
    assert(b.load(before.data()));
    check();
    b = open(rom, hz, 0, !paddle);
    assert(!b.load(before.data()));
    std::printf("%zu-byte CPU image, %zu-byte snapshot replay passed\n", rom.size(), before.size());
}

void paddleTest(const Bytes &rom) {
    bool intel = rom.size() == 1024;
    auto pulse = [&](unsigned position) {
        Board b = open(rom, 0, 0, true);
        microvision_paddle(position);
        auto a = run(b).audio;
        int j = 0;
        while (j < 800 && a[2*j] <= 0) ++j;
        int start = j;
        while (j < 800 && a[2*j] > 0) ++j;
        assert(start < 5 && j < 800);
        return j - start;
    };
    int left = pulse(0), middle = pulse(128), right = pulse(255);
    if (intel) assert(left >= 48 && left <= 51 && middle >= 24 && middle <= 28 && right <= 4);
    else assert(left >= 23 && left <= 28 && middle >= 59 && middle <= 64 && right >= 95 && right <= 100);
    assert(run(open(rom)).audio.back() == 8192); // Absent circuit never trips.
    auto position = [&](unsigned initial, unsigned held) {
        Board b = open(rom, 0, 0, true);
        microvision_paddle(initial);
        run(b, held);
        return save(b);
    };
    assert(position(128, 64) == position(124, 0));
    assert(position(128, 128) == position(132, 0));
    assert(position(128, 192) == position(128, 0));
    assert(position(2, 64) == position(0, 0));
    assert(position(254, 128) == position(255, 0));
    assert(position(256, 0) == position(255, 0));
    Board b = open(rom, 0, 0, true);
    run(b);
    Bytes raw = save(b);
    b = open(rom, intel ? 3000000 : 500000, 0, true);
    run(b);
    assert(raw == save(b));
    replay(rom, intel ? 3000000 : 550000, true);
}
}

int main() {
    Bytes t(2048);
    assert(!pocket::microvision(nullptr, 1024, 0, 0, false, 0).frame);
    assert(!pocket::microvision(t.data(), 1025, 0, 0, false, 0).frame);
    assert(!pocket::microvision(t.data(), 2048, ~0u, 0, false, 0).frame);
    assert(!pocket::microvision(t.data(), 2048, 0, 2, false, 0).frame);
    assert(!pocket::microvision(t.data(), 2048, 0, 0, false, 4096).frame);
    panel();
    processors();
    replay(tmsPanel(0), 350000, false);
    replay(intelPanel(0, false), 3000000, false);
    // Raise R2 and R1. Poll K, then clear both pins and repeat.
    page(t, 15, {0x44,0x0d, 0x48,0x0d, 0x0e,0xbe, 0x8f, 0x0c,0x44,0x0c,0x80});
    paddleTest(t);
    // Drive P22/P23 low and wait on T1 before reversing speaker polarity.
    Bytes i = {0x23,0xf1, 0x3a, 0x56,3, 0x23,0xfe, 0x3a, 0x04,0};
    i.resize(1024);
    paddleTest(i);
    std::puts("Microvision panel, latch, CPU, timing and paddle checks passed");
}
