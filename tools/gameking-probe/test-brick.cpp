// SPDX-License-Identifier: GPL-3.0-only
// Standalone HT1190 diagnostics. Link only with portable/brick.cpp.
#include "board.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cstdio>
#include <initializer_list>
#include <vector>

namespace {
pocket::Board board;
std::array<uint8_t, 4096> rom;
std::array<uint8_t, 640> melody;
std::array<uint64_t, 8> pins;
std::array<uint32_t, 252 * 360> screen;
std::array<int16_t, 1600> pcm;
unsigned renders;

void code(unsigned at, std::initializer_list<uint8_t> bytes) {
    assert(at + bytes.size() <= rom.size());
    std::copy(bytes.begin(), bytes.end(), rom.begin() + at);
}

void reset() {
    board = pocket::brick(rom.data(), melody.data());
    assert(board.width == 252 && board.height == 360 && board.frame);
}

void start(std::initializer_list<uint8_t> bytes) {
    rom.fill(0x3e);
    melody.fill(0);
    code(0, bytes);
}

void frame(unsigned keys = 0) {
    pcm.fill(32767);
    screen.fill(0xffffffff);
    renders = 0;
    board.frame(keys, screen.data(), pcm.data());
    assert(renders == 1 && screen.back() == 0);
    for (unsigned i = 0; i < pcm.size(); i += 2)
        assert(pcm[i] == pcm[i + 1] && pcm[i] >= -6553 && pcm[i] <= 6553);
}

bool silent() {
    return std::all_of(pcm.begin(), pcm.end(), [](auto v) { return !v; });
}

std::vector<uint8_t> save() {
    std::vector<uint8_t> data(board.bytes);
    board.save(data.data());
    return data;
}

// Reconstruct a pair of data nibbles from the sampled COM lines.
unsigned column(unsigned seg = 39) {
    unsigned value = 0;
    for (unsigned i = 0; i < 8; ++i) value |= ((pins[i] >> seg) & 1) << i;
    return value;
}

void display() {
    // Write a different eight-bit pattern to each pin. The first scan may
    // have started before the last store, so check the second scan.
    start({});
    unsigned pc = 0;
    for (unsigned i = 0; i < 80; ++i) {
        unsigned value = (39 - i / 2) * 37 + 19;
        code(pc, {uint8_t(0x50 | (i & 15)), uint8_t(11 + i / 16),
                  uint8_t(0x70 | ((value >> (4 * (i & 1))) & 15)), 0x05});
        pc += 4;
    }
    code(pc, {0xe1, 0x40});
    reset();
    frame();
    frame();
    for (unsigned seg = 0; seg < 40; ++seg) assert(column(seg) == ((seg * 37 + 19) & 255));
    assert(silent());

    // INC at ticks 3,6,... Each COM samples the live LCD RAM at 512 Hz.
    start({0x50,0x0b, 0x0c, 0xe0,2});
    reset();
    for (unsigned n = 1; n <= 12; ++n) {
        frame();
        unsigned lines = n * 512 / 60;
        for (unsigned com = 0; com < 4; ++com) {
            unsigned line = lines - ((lines - 1 - com) % 8);
            unsigned tick = (line * 125000 + 511) / 512;
            assert(pins[com] == (uint64_t((tick / 3 >> com) & 1) << 39));
        }
    }
}

void instructions() {
    // Keep R3:R2 pointing at the LCD while exercising R1:R0 scratch RAM.
    start({0x60,0x0b, 0x5f,0x09, 0x73,0x05, 0x7c,0x2b,0x08, // C+3+1 = 10 hex
           0x36,0x07,0x14,             // DAA -> 6 with carry
           0x0a,0x07,0x14,             // SBC -> 3
           0x2a,0x0a,0x07,0x14,        // SBC with borrow -> F
           0x00,0x03,0x02,0x01,0x07,0x14,
           0x74,0x1f,0x72,0x1e,0x73,0x1d,0x04,0x07,0x14, // (3|4)^2 & 3
           0x0c,0x0c,0x0d,0x79,0x0b,0x07,0x14,           // 9-2
           0x42,3,0x43,7,0x44,9,0x41,1,0x40,2,0x07,0x14,
           0x5f,0x0a,0x05,0x04,0x07, 0xe0,0x80}); // unmapped hole
    code(0x80, {0xe0,0x80});
    reset();
    frame();
    assert(column() == 0x36 && column(38) == 0xff);
    assert(column(37) == 0x71 && column(36) == 0x0e);

    // Rotates through carry differ from circular rotates. Preserve each
    // intermediate result, including the wrap from R2=0 to R2=F.
    start({0x60,0x0b,0x79,0x00,0x07,0x14,0x01,0x07,0x14,
           0x2a,0x02,0x07,0x14,0x03,0x07,0x60,0x0b,0x15,
           0x25,0x07,0xe0,0x14});
    reset();
    frame();
    assert(column() == 0x9c && column(38) == 0x94 && column(32) == 0xf0);

    // Current-page and fixed-page table reads through RAM and R4.
    start({0xe9,0});
    code(0x900, {0x50,0x0b,0x61,0x0b,0x75,0x05,0x7a,0x4c,0x07, // A=6, R4=3
                 0x4f,0x07,0x10,0x10,0x14,0x14,              // B0=1, B1=2
                 0x46,0x0b,0x7c,0x4e,0x07,                  // B2=4, B3=5
                 0x4d,0x07,0x29,0x05,0xe9,0x40});
    code(0x940, {0xe9,0x40});
    code(0x9a5, {0x36});
    code(0xf63, {0x12});
    code(0x9cb, {0x45});
    code(0xf54, {0x87});
    reset();
    frame();
    assert(column() == 0x21 && column(38) == 0x78);

    // Jump across the 2 KiB boundary, call into the other bank, then
    // wrap a jump operand from FFF to 000. Failed branches halt.
    start({0xe7,0xfd});
    code(0x7fd, {0x78,0x98,0x10});
    code(0x810, {0xf1,0,0xc0,0x20,0x37,0x3e});
    code(0x100, {0x50,0x0b,0x46,2,0x2b,0x2e});
    code(0x820, {0x19,0xd8,0x20,0x29,0xb0,0x30,0x37,0x3e});
    code(0x830, {0xef,0xff});
    code(0xfff, {0xe0});
    code(0xe7, {0x79,0x05,0xe0,0xe9});
    reset();
    frame();
    assert(column() == 9);
}

void controls() {
    start({0x50,0x0b,0x61,0x0b,0x33,0x05,0x34,0x07,0xe0,4});
    reset();
    const unsigned rows[] = {0xfb,0xff,0xfd,0xfe,0xef,0xdf,0x7f,0xbf,0xef};
    for (unsigned i = 0; i < 9; ++i) {
        frame(1 << i);
        assert(column() == rows[i]);
    }
    for (unsigned mask : {0x110, 0x10, 0x110, 0x100}) {
        frame(mask);
        assert(column() == 0xef);
    }
    frame(0xffff);
    assert(column() == 8);
    frame();
    assert(column() == 255);

    // HALT blanks the glass and silences audio. Holding power across
    // HALT must not generate a second wake edge, even after a reload.
    start({0x50,0x0b,0x75,0x05,0x45,0,0x37,0x3e,0x0c,0xe0,9});
    melody.fill(7);
    reset();
    frame(1);
    auto asleep = save();
    frame(1);
    assert(!column() && silent());
    frame(0xfffe);
    assert(!column() && silent());
    frame(1);
    assert(column() == 6 && silent());
    assert(board.load(asleep.data()));
    frame(1);
    assert(!column());
    frame();
    frame(1);
    assert(column() == 6);
}

void timer() {
    start({0x50,0x0b,0x38, 0x3e,0x3e,0x3e,0x3e,0x3e,0x3e,0x3e,0x3e,
           0x39,0x3a,0x05,0x10,0x47,0xff,0x38,0xd0,0x16,0x37,0x3e,
           0x39,0xd0,0x14,0x7a,0x3d,0x3b,0x05,0xe0,0x1d});
    reset();
    frame();
    assert(column() == 0xa5); // five increments, overflow consumed only once

    // Interrupts use vectors 4 and 8. RETI restores carry after CLC.
    start({0xe0,0x10});
    code(4, {0x39,0x0c,0x2a,0x2f, 0x0c,0x0c,0x2a,0x2f});
    code(0x10, {0x50,0x0b,0x2b,0x2c,0x47,0xff,0x38,0x3e,0x3e,0xc8,0x30,
                0x37,0x3e,0xc8,0x30,0xe0,0x1f});
    code(0x30, {0x7f,0x05,0xe0,0x32});
    reset();
    frame();
    assert(!column());
    frame(1);
    assert(column() == 3);
}

void sound() {
    // Channel 0, divide by 64 (128 ticks per half-wave), one note
    // lasting 512 ticks, then a rest. Check every resampled pair.
    start({0x45,0,0xe0,2});
    melody[0] = 0xa4; // low seven bits select state 0x24
    reset();
    frame();
    unsigned tick = 0;
    for (unsigned i = 0; i < 800; ++i) {
        unsigned end = (i + 1) * 125000 / 48000;
        int total = 0, count = int(end - tick);
        while (tick < end) {
            ++tick;
            if (tick >= 2 && tick < 514) total += ((tick - 2) / 128 % 2) ? 6553 : -6553;
        }
        assert(pcm[i * 2] == total / count);
    }

    // Channel 10 runs for 8192 ticks. LOOP wraps and ONE stops.
    for (uint8_t mode : {0x48,0x49}) {
        start({mode,0x7a,0x4b,0xe0,3});
        std::fill_n(melody.begin() + 320, 32, 0x24);
        reset();
        for (int i = 0; i < 3; ++i) {
            frame();
            assert(!silent());
        }
        frame();
        assert((pcm.back() == 0) == (mode == 0x48));
        frame();
        assert(silent() == (mode == 0x48));
    }

    // Last note in the last 64-byte channel, then end of melody.
    start({0x45,15,0xe0,2});
    melody.back() = 0x24;
    reset();
    for (int i = 0; i < 294; ++i) {
        frame();
        assert(silent());
    }
    frame();
    assert(!silent());
    for (int i = 0; i < 5; ++i) frame();
    assert(silent());

    // The guest handles Start/Pause by muting with SOUND OFF.
    start({0x45,0,0x33,0x80,2,0x4a,0xe0,6});
    melody.fill(0x24);
    reset();
    frame();
    assert(!silent());
    frame(8);
    frame(8);
    assert(silent());
}

void replay() {
    // At tick 2083 the jump opcode has been fetched but not its operand.
    // Restore this mid-instruction state and noise into a fresh machine.
    start({0x49,0x45,3,0x50,11,0x3e,0x3e,0x3e,0x34,0x05,0xe0,8});
    std::fill_n(melody.begin() + 96, 32, 0x1f);
    reset();
    frame();
    assert(pcm[2] == 6553 && pcm[14] == -6553); // seed 1, then feedback 0
    auto before = save();
    frame(0x40);
    auto image = screen;
    auto audio = pcm;
    auto after = save();
    assert(column() == 7 && !silent() && before != after);
    reset();
    assert(board.load(before.data()));
    frame(0x40);
    assert(screen == image && pcm == audio && save() == after);

    // Try out-of-range fields without depending on private offsets.
    unsigned rejected = 0;
    for (size_t i = 0; i < before.size(); ++i) {
        auto damaged = before;
        damaged[i] = 255;
        if (board.load(damaged.data())) {
            assert(board.load(after.data()));
        } else {
            ++rejected;
            assert(save() == after);
        }
    }
    assert(rejected >= 256);
}
}

void pocket::brick_pixels(const uint64_t *segments, uint32_t *pixels) {
    ++renders;
    std::fill_n(pixels, 252 * 360, 0u);
    for (unsigned y = 0; y < 8; ++y) {
        pins[y] = segments[y];
        assert(!(pins[y] >> 40));
        for (unsigned x = 0; x < 40; ++x)
            if ((pins[y] >> x) & 1) pixels[y * 252 + x] = 0xffffff;
    }
}

int main() {
    static_assert(pocket::samples == 800);
    assert(!pocket::brick(nullptr, melody.data()).frame);
    assert(!pocket::brick(rom.data(), nullptr).frame);
    display();
    instructions();
    controls();
    timer();
    sound();
    replay();
    std::printf("HT1190 synthetic diagnostics passed (%zu state bytes)\n", board.bytes);
}
