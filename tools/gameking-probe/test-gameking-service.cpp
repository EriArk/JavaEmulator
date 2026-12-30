// SPDX-License-Identifier: GPL-3.0-only
// Generated GM-218 sounds and DAC interrupts. Requires a fresh scratch directory.
#include "gm218_adpcm.h"
#include "pocket.h"
#include <array>
#include <cassert>
#include <cstdio>
#include <cstring>
#include <string>

#ifdef NDEBUG
#error This probe requires assertions
#endif

namespace {
using namespace pocket::gm218;

// Deliberately artificial. A step up changes the next distance by four.
AdpcmTables generatedTables() {
    AdpcmTables tables{};
    for (int row = 0; row < 32; ++row)
        for (int column = 0; column < 8; ++column)
            tables.magnitude[row][column] = 4 * row + column + 1;
    for (int code = 0; code < 16; ++code)
        tables.rowChange[code] = (code & 4) ? 1 : -1;
    return tables;
}

void checkDecoder() {
    auto tables = generatedTables();
    int8_t out[4] = {42, 42, 42, 42};
    uint8_t input[] = {0, 1};
    assert(!decodePaddedSound(tables, input, 2, out, 3)); // missing zero pad
    input[1] = 0;
    assert(!decodePaddedSound(tables, input, 1, out, 3));
    assert(!decodePaddedSound(tables, input, 2, out, 2));
    assert(!decodePaddedSound(tables, nullptr, 2, out, 3));
    assert(!decodePaddedSound(tables, input, 2, nullptr, 3));
    for (auto value : out) assert(value == 42);

    for (unsigned byte = 0; byte < 256; ++byte) {
        input[0] = byte;
        assert(decodePaddedSound(tables, input, 2, out, 3) == 3);
        const int first = (byte & 8 ? -1 : 1) * (1 + int(byte % 8));
        const int rise = byte & 4 ? 4 : 0;
        const int second = first + (byte & 128 ? -1 : 1) * (1 + int(byte / 16 % 8) + rise);
        assert(out[0] == first && out[1] == second);
        assert(out[2] == second + 1 + (byte & 64 ? 4 + rise : 0));
        assert(out[3] == 42);
    }

    // The full code selects the row change, including the sign bit.
    tables.rowChange[8] = 3;
    input[0] = 8;
    assert(decodePaddedSound(tables, input, 2, out, 3) == 3);
    assert(out[0] == -1 && out[1] == 12 && out[2] == 21);
    tables = generatedTables();

    // Drive both predictor limits and the last row. The final three
    // distances are 125, 121 and 117 as the row falls from 31 to 29.
    uint8_t data[65537];
    int8_t pcm[131073]; // enough space even for the overlong input
    std::memset(data, 0x77, sizeof(data));
    data[65532] = data[65533] = 0xff;
    data[65534] = 0x80;
    data[65535] = data[65536] = 0;
    assert(!decodePaddedSound(tables, data, 65537, pcm, sizeof(pcm)));
    assert(decodePaddedSound(tables, data, 65536, pcm, 131071) == 131071);
    assert(pcm[131063] == 127 && pcm[131064] == -5 && pcm[131065] == -128);
    assert(pcm[131068] == -3 && pcm[131069] == -124 && pcm[131070] == -7);
    assert(sampleCycles(7) == 0 && sampleCycles(255) == 0);
    std::puts("256 one-byte sounds, signed row changes, saturation, length and rate bounds passed");
}

void writeFile(const std::string &path, const void *data, size_t size) {
    FILE *file = std::fopen(path.c_str(), "wbx");
    assert(file && std::fwrite(data, 1, size, file) == size);
    assert(std::fclose(file) == 0);
}

std::string diagnostic(const std::string &root, unsigned index) {
    // Each pair of bytes decodes to 6, 1, -5, 0. Finish early in frame
    // two, then hold the last sample (1 from the low half of the pad).
    const unsigned cycles = sampleCycles(index);
    const unsigned bytes = 2 * (30000 / cycles);
    uint8_t data[128]{};
    assert(bytes + 1 <= sizeof(data));
    for (unsigned i = 0; i < bytes; ++i) data[i] = i & 1 ? 0x0d : 0x85;
    int8_t pcm[256];
    const size_t count = decodePaddedSound(generatedTables(), data, bytes + 1, pcm, sizeof(pcm));
    assert(count == 2 * bytes + 1 && count < 256);

    // Generate a PWM timer at CPU/2. Its second divider is one.
    const unsigned pitch = ((64 - cycles / 128) << 6) | 63;
    const uint8_t start[] = {
        0xa2, 0,                         // LDX #0
        0xa9, 2, 0x85, 0x3e,             // enable DAC interrupt
        0xa9, uint8_t(pitch), 0x85, 0x12,
        0xa9, uint8_t(pitch >> 8), 0x85, 0x13,
        0xa9, 1, 0x85, 0x16,             // start timer
        0x58, 0xcb, 0x80, 0xfd           // CLI, WAI, BRA back to WAI
    };
    const uint8_t irq[] = {
        0xbd, 0, 0x42, 0x85, 0x14,       // LDA $4200,X then STA DAC
        0xe8, 0xe0, uint8_t(count),      // INX, CPX #count
        0xd0, 2, 0x64, 0x3e, 0x40        // disable IRQ after last write, RTI
    };
    uint8_t program[524288]{};
    std::memcpy(program + 0x4000, start, sizeof(start));
    std::memcpy(program + 0x4100, irq, sizeof(irq));
    std::memcpy(program + 0x4200, pcm, count);
    program[0x7ffd] = 0x40;
    program[0x7ff7] = 0x41;
    const auto path = root + "/rate-" + std::to_string(index);
    const auto command = "gameking\n" + path + ".bin\n\n";
    writeFile(path + ".bin", program, sizeof(program));
    writeFile(path + ".portable", command.data(), command.size());
    return path + ".portable";
}

using Slot = std::array<uint8_t, 43232>;
using Frame = std::array<int16_t, 1600>;

Slot save() {
    Slot slot;
    assert(retro_serialize_size() == slot.size() && retro_serialize(slot.data(), slot.size()));
    assert(slot[4] == 1 && !slot[5] && !slot[6] && !slot[7]);
    return slot;
}

void checkRate(const std::string &root, unsigned index, unsigned period) {
    assert(sampleCycles(index) == period);
    const auto path = diagnostic(root, index);
    unsigned width, height;
    auto open = [&] {
        assert(pocket_open(path.c_str(), &width, &height) && width == 48 && height == 32);
    };
    uint32_t pixels[48 * 32];
    Frame first, second, replay;
    open();
    pocket_frame(0, pixels, first.data());
    const Slot midway = save();
    pocket_frame(0, pixels, second.data());
    const Slot final = save();
    pocket_close();
    open();
    assert(retro_unserialize(midway.data(), midway.size()) && save() == midway);
    pocket_frame(0, pixels, replay.data());
    assert(replay == second && save() == final);
    pocket_close();

    // Absolute deadlines in the existing CPU adapter. The timer starts
    // on cycle 20. IRQ entry takes seven cycles and the indexed load four.
    constexpr int wave[] = {6, 1, -5, 0};
    const unsigned last = 4 * (30000 / period) + 1;
    for (unsigned i = 0; i < 1600; ++i) {
        const unsigned n = ((i + 1) * 125 - 31) / period;
        const int expected = 128 * (!n ? 0 : n >= last ? 1 : wave[(n - 1) % 4]);
        const Frame &frame = i < 800 ? first : second;
        const unsigned p = 2 * (i % 800);
        assert(frame[p] == expected && frame[p + 1] == expected);
    }
    std::printf("GM-218 index %u, %u cycles, %u samples, 1600 pairs and v1 replay passed\n",
                index, period, last);
}
} // namespace

int main(int argc, char **argv) {
    assert(argc == 2 && argv[1][0] == '/');
    checkDecoder();
    constexpr unsigned periods[] = {2048, 1792, 1536, 1280, 1024, 768, 512};
    for (unsigned i = 0; i < 7; ++i) checkRate(argv[1], i, periods[i]);
}
