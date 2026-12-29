// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "leapster.h"
#include <algorithm>
#include <memory>
#include <string>
#include <vector>

namespace pocket::leap {
using Word = uint32_t;
using Byte = uint8_t;
constexpr Word resetVector = 0x40000000;
constexpr Word ioBase = 0x01800000;
constexpr Word videoBase = 0x03000000;
constexpr Word ramBase = 0x3c000000;
constexpr Word cartBase = 0x80000000;
constexpr Word MiB = 1u << 20;
constexpr unsigned panel = 160;
constexpr unsigned frameCycles = 48000000 / 60;
constexpr unsigned pageSize = 2112;
constexpr unsigned pageLimit = 512;
constexpr unsigned fifoSize = 64;

struct Cpu {
    Word reg[64], pc, status, saved[2], active, levels, pending, vector;
    Word start, end, target, delay, asleep, opcode, interrupts;
    Word xy[32], bank[2][2][1024], macMode;
    uint64_t accumulator[2];
    Word auxTimer[2][3];
    uint64_t instructions;
};

struct Timer {
    uint64_t since;
    Word value, limit, control;
};

struct Adc {
    Word config, channel[4], slot, head, count, started, fifo[fifoSize];
    uint64_t next;
};

struct Spi {
    Word count, addr;
    Byte command, rx, tx, bits, enabled;
};

struct Nand {
    Word column, row, addressBytes, length;
    Byte command, failed, buffer[pageSize];
};
struct Page {
    Word number;
    Byte data[pageSize];
};
struct NandStore {
    Word count;
    Page pages[pageLimit];
};

struct Voice {
    Word start, end, playing;
    uint16_t volume, pitch;
    uint64_t phase;
};
struct Pcm {
    Word control, base, offset;
};
struct Speech {
    Word pointer, mode, mask, phase, skip, tail;
    double coefficients[10], history[10];
    int16_t samples[192];
};
struct Audio {
    Pcm pcm[2];
    Voice voice[8];
    Speech speech;
    Word table, phase;
    int16_t previous, current, output;
    uint64_t next;
};

// Only fixed-width scalars and arrays belong in the checkpoint. RAM and
// sparse flash follow this block. Host paths and immutable images stay out.
struct State {
    Cpu cpu;
    Audio audio;
    Adc adc;
    Spi spi;
    Nand nand;
    Timer timer[3];
    Word gpio[9], boot, buttons, clock, flags, enable, eeprom, reset;
    Word base, stride, format, dma[4];
    int32_t pen;
    LeapsterFault fault;
    uint64_t frames, cycles;
    Byte vram[65536], sram[8192], system[131072], cartSave[2048];
};
static_assert(std::is_trivially_copyable_v<State>);

struct Machine {
    LeapsterMedia id{};
    std::vector<Byte> bios, cart, ram;
    std::unique_ptr<NandStore> flash;
    std::string consolePath, cartPath, nandPath;
    bool systemDirty = false, cartDirty = false, nandDirty = false;
    uint64_t diskVersion[3]{};
    State s{};
    Word transfers = 0;
    bool reschedule = false;
    bool second() const { return id.model != LeapsterModel::Original; }

    void reset();
    void run(uint64_t until);
    void step();
    void interrupt();
    void draw(Word *pixels) const;
    void irq(unsigned vector) { s.cpu.pending |= 1u << vector; }
    void pcmInterrupt();
    void convert();
    void sample();
    int legacy();
    void soundWrite(Word reg, Word value, Word mask);
    Word soundRead(Word reg) const;
    void spiWrite(Word old, Word pins);
    void nandWrite(Word value);
    Word nandRead();
    Word ioRead(Word offset);
    void ioWrite(Word offset, Word value, Word mask);

    // DMA and audio can only touch memory. Never re-enter MMIO from a
    // guest-supplied address, even for malformed or wrapping transfers.
    Byte *writable(Word addr);
    const Byte *memory(Word addr, unsigned bytes) const;
    Word peek(Word addr, unsigned bytes) const;
    Word read(Word addr, unsigned bytes = 4);
    void write(Word addr, Word data, unsigned bytes = 4);
    bool transfer(Word bytes);
    void burst(Word command);

    bool openStorage(const char *saves, const char *consoleSaves);
    bool flush();
    size_t stateSize() const;
    void save(Byte *out) const;
    bool load(const Byte *in);
};

inline Word combine(Word old, Word data, Word mask) {
    return (old & ~mask) | (data & mask);
}
inline Word extend(Word data, unsigned bits) {
    Word sign = 1u << (bits - 1);
    return ((data & (sign * 2 - 1)) ^ sign) - sign;
}
inline int16_t clip(int64_t value) {
    return int16_t(std::clamp<int64_t>(value, -32768, 32767));
}
} // namespace pocket::leap
