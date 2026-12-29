// SPDX-License-Identifier: GPL-3.0-only
// Synthetic 4-bit programs only. Observe the LCD bus without a renderer.
#undef NDEBUG
#include "board.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cstdio>
#include <initializer_list>
#include <vector>

using namespace pocket;
namespace {
uint64_t lines[4];
bool led;
struct Program {
    uint8_t rom[4096]{}, notes[256]{};
    unsigned pc = 0xdc0;

    void emit(std::initializer_list<uint8_t> bytes) {
        for (auto byte : bytes) {
            assert(pc < sizeof rom);
            rom[pc] = byte;
            auto pair = pc & 3;
            pc = (pc & 0xfc0) | ((pair == 0 || pair == 3) ? 32 : 0) | ((pc & 63) >> 1);
        }
    }
    void spin() { emit({uint8_t(0x80 | (pc & 63))}); }
    Board boot(Sharp type) { return sharp(type, rom, notes); }
};

void keypad() {
    Program p;
    // Enable all matrix columns, read K and show it on segment A0.
    p.emit({0x63,0x63,0x63,0x63,0x63,0x63,0x63,0x6d, 0x5f,0x60,0x50,0x10,0x80});
    auto b = p.boot(Sharp::Tiger);
    for (auto pair : {std::pair<unsigned,unsigned>{16,4}, {32,2}, {256,2}, {4,1}, {8,8},
                      {16|256|8,14}, {128,0}, {0,0}}) {
        for (int n = 0; n < 3; ++n) b.frame(pair.first, nullptr, nullptr);
        assert(lines[0] == pair.second);
    }
    // With no selected rows, only Start is visible. Off and Sound have separate pins.
    Program q;
    q.emit({0x5f,0x60,0x50,0x10,0x51,0x0c,0x5e,0x0d});
    q.spin();
    for (unsigned i = 0; i < 4; ++i) {
        q.boot(Sharp::Tiger).frame(16|256|8|(i & 1 ? 512 : 0)|(i & 2 ? 1 : 0), nullptr, nullptr);
        assert(lines[0] == (8 | i));
    }
}

void serial(Sharp type) {
    // Check all 14 serial positions, including the power, pause and sound keys.
    constexpr unsigned order[] = {12,4,7,6,5,8,0,9,1,10,2,13,11,3};
    bool melody = type == Sharp::Forever;
    Program p;
    p.emit({0x5f,0x60});
    if (melody) p.emit({0x63,0x62,0x62,0x63,0x6d}); // output 9, load and illuminate
    else p.emit({0x22,0x61,0x63}); // latch, enable LED
    for (int i = 0; i < 14; ++i) {
        if (i == 7) {
            p.emit({0x70,0x40}); // transfer to 400 before LFSR page wrap
            p.pc = 0x400;
        }
        if (melody) p.emit({0x50,0x14,0x62,0x63,0x6d,0x63,0x6d});
        else p.emit({0x6a,0x14,0x63,0x62});
    }
    if (!melody) p.emit({0x63});
    else p.emit({0x63,0x6d});
    p.spin();
    for (unsigned bit = 0; bit < 14; ++bit) {
        auto b = p.boot(type);
        b.frame(1u << order[bit], nullptr, nullptr);
        b.frame(0, nullptr, nullptr); // the last pins have a full LCD rise interval now
        assert(lines[0] == (uint64_t(1) << (4 * bit)) && led);
        b.frame(0, nullptr, nullptr);
        assert(lines[0] == (uint64_t(1) << (4 * bit))); // latched word
    }
}

void arithmetic() {
    Program p;
    p.emit({0x5f,0x60,0x2e,0x25,0x32,0x5f,0x21,0x0c,    // LAX chain, overflow skips pair
            0x64,0x2f,0x10,0x22,0x67,0x09,0x5f,0x51,0x10, // carry skips LBL
            0x5f,0x50,0x2f,0x10,0x5f,0x20,0x02,0x0f,      // C0, then SBM for A0
            0x23,0x59,0x24,0x5c,0x68,0x80});               // BS and TML to 800
    p.spin();
    p.pc = 0x800;
    p.emit({0x5f,0x7f,0x28,0x10,0x6e}); // B15 H4, return
    p.boot(Sharp::Forever).frame(0,nullptr,nullptr);
    assert(lines[0] == 0x29 && lines[1] == (uint64_t(1) << 63));
    assert(lines[2] == 0x43 && lines[3] == 15);
    p.boot(Sharp::Tiger).frame(0,nullptr,nullptr);
    assert(!lines[3]);
}

void wake() {
    Program p;
    p.emit({0x5d});
    p.pc = 0x400;
    p.emit({0x5f,0x60,0x0c,0x58,0x0d}); // distinguish second tick from key wake
    p.spin();
    auto b = p.boot(Sharp::Tiger);
    b.frame(0,nullptr,nullptr);
    assert(!lines[0]);
    b.frame(8,nullptr,nullptr);
    assert(lines[0] == 1);
    b = p.boot(Sharp::Tiger);
    for (unsigned i = 0; i < 60; ++i) b.frame(0,nullptr,nullptr);
    assert(!lines[0]);
    b.frame(0,nullptr,nullptr);
    assert(lines[0] == 3);
}

void sound() {
    Program p;
    p.notes[0] = 0x12;
    p.notes[1] = 1;
    p.emit({0x61,0,0x60,0x31,0x5f,0x60});
    p.emit({0x60,0x32,uint8_t(0x80 | (p.pc & 63)),0x0c});
    p.spin();
    auto b = p.boot(Sharp::Tiger);
    int16_t pcm[2*samples]{};
    b.frame(0,nullptr,pcm);
    int crossings = 0;
    for (unsigned i = 0; i < samples; ++i) {
        assert(pcm[2*i] == pcm[2*i+1]);
        crossings += i && pcm[2*i] > 0 && pcm[2*i-2] <= 0;
    }
    assert(crossings >= 34 && crossings <= 36);
    for (int i = 0; i < 9; ++i) b.frame(0,nullptr,pcm);
    assert(lines[0] == 1);
    assert(*std::max_element(pcm,pcm+2*samples) <= 1);
    assert(*std::min_element(pcm,pcm+2*samples) >= -1);
}
}

void pocket::sharp_pixels(const uint64_t *groups, bool light, uint32_t *) {
    std::copy_n(groups, 4, lines);
    led = light;
}

int main() {
    keypad();
    for (auto type : {Sharp::Toshinden, Sharp::Forever, Sharp::Indy}) serial(type);
    arithmetic();
    wake();
    sound();
    puts("Sharp CPU, keypad, serial controller, LCD banks, wake and melody passed");
}
