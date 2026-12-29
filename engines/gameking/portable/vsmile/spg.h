// SPDX-License-Identifier: GPL-3.0-only
// SPG2xx and V.Smile hardware references are listed in NOTICE.txt.
#pragma once
#include "vsmile.h"

namespace pocket::spg {
constexpr unsigned clockHz = 27000000, lineCycles = 1716, lines = 262;
constexpr unsigned width = 320, height = 240;
constexpr unsigned addressMask = 0x3fffff;
constexpr unsigned sp = 0, bp = 5, sr = 6, pc = 7;
constexpr unsigned fifoSize = 16;

struct Image {
    const uint8_t *data;
    uint32_t bytes;

    uint16_t word(unsigned address) const {
        if (address >= bytes / 2) return 0xffff;
        return data[2 * address] | (data[2 * address + 1] << 8);
    }
};

struct Cpu {
    uint16_t r[8];
    uint16_t faultOp;
    uint8_t shift[3], enabled, active, fir, halted, reserved;
    uint32_t faultPC;

    uint32_t address() const { return ((r[sr] & 63u) << 16) | r[pc]; }
    void jump(uint32_t dest) {
        r[pc] = uint16_t(dest);
        r[sr] = (r[sr] & 0xffc0) | ((dest >> 16) & 63);
    }
};

struct Pad {
    uint32_t idle, delay, tx, rx;
    uint16_t held, sent;
    uint8_t fifo[fifoSize];
    uint8_t head, count, probe, sending, receiving, connected, reserved[2];
};

struct Voice {
    int16_t predictor;
    uint8_t index, shift;
};

// Only fixed-width integers are serialized. ROM views, callbacks, the
// current scanline and host output buffers stay outside the checkpoint.
struct State {
    uint16_t m[0x4000]; // 0x2800 words of RAM followed by peripheral registers
    Cpu cpu;
    Pad pad;
    Voice voice[16];
    uint32_t busy, timerPhase, soundTicks;
    uint16_t ticks, preload[2], adcDelay, beat, soundPhase;
};

struct Machine {
    Image firmware, cart;
    State s;
    unsigned line;
    bool copying;

    bool reset();
    uint16_t peek(unsigned addr) const;
    uint16_t read(unsigned addr);
    void write(unsigned addr, uint16_t value);
    void run(unsigned held, uint32_t *pixels, int16_t *stereo);
    unsigned step();
    unsigned interrupts() const;
    void controls();
    void tick(unsigned cycles);
    void draw(uint32_t *row) const;
    void mix();
    void enableVoices(uint16_t mask);
    void envelope();

private:
    uint16_t fetch();
    void push(unsigned stack, uint16_t word);
    void trap(unsigned vector);
    unsigned special(uint16_t op);
    unsigned fault(uint16_t op);
    void transfer(bool sprite, uint16_t size);
    void queue(uint8_t byte);
    void uartIRQ();
    unsigned serialCycles() const;
    void serial(unsigned cycles);
    void timer();
    void sample(unsigned channel);
};

bool valid(const State &state);
uint32_t checksum(const uint8_t *bytes, size_t length);
} // namespace pocket::spg
