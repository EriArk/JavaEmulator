// SPDX-License-Identifier: GPL-3.0-only
// Epoch Game Pocket Computer. Based on the BSD-3-Clause MAME board and
// HD44102 documentation in gamepock.cpp and hd44102.cpp. See NOTICE.txt.
#include "early_state.h"
#include "epoch/upd7810.h"

namespace {
struct Screen {
    uint8_t ram[4][50], page, column, down, on;
    void write(bool data, uint8_t value) {
        if (data) {
            ram[page][column] = value;
            column = (column + (down ? 49 : 1)) % 50;
        } else if ((value & 0xfe) == 0x38) {
            on = value & 1;
        } else if ((value & 0xfe) == 0x3a) {
            down = !(value & 1);
        } else if ((value & 63) < 50) {
            page = value >> 6;
            column = value & 63;
        }
    }
    uint32_t pixel(unsigned x, unsigned y) const {
        return on && (ram[y / 8][x] & (1u << (y % 8))) ? 0x1b2022 : 0x85968e;
    }
};

struct Console {
    EpochCpu cpu;
    Screen lcd[3];
    uint8_t internal[128], ram[2048], rows[2], control;
    // Two bits per controller in the zeroed byte before phase in v1 saves.
    uint8_t startPages;
    unsigned phase;

    void write(unsigned chip, bool data, uint8_t value) {
        if (!data && (value & 63) == 0x3e) {
            // The display start page is independent of the RAM write cursor.
            unsigned shift = chip * 2;
            startPages = (startPages & ~(3u << shift)) | ((value >> 6) << shift);
        } else {
            lcd[chip].write(data, value);
        }
    }
    uint32_t pixel(unsigned chip, unsigned x, unsigned y) const {
        unsigned start = (startPages >> (chip * 2)) & 3;
        return lcd[chip].pixel(x, (y + start * 8) % 32);
    }
} console;
static_assert(offsetof(Console, startPages) == 2991 && offsetof(Console, phase) == 2992);
const uint8_t *rom, *cartridge;

bool valid(const Console &s) {
    for (const auto &lcd : s.lcd)
        if (lcd.page > 3 || lcd.column >= 50 || lcd.down > 1 || lcd.on > 1) return false;
    // The timer toggles only bit 0. Any higher bit would keep the speaker high.
    if (s.cpu.m_to > 1) return false;
    return s.startPages < 64 && s.phase < 48000 && s.cpu.m_icount <= 0 && s.cpu.m_icount >= -256 &&
           s.cpu.m_ovc0 >= 0 && s.cpu.m_ovc0 <= 128 * 255;
}

void run(unsigned buttons, uint32_t *pixels, int16_t *audio) {
    // Input IDs are those sent by EpochGameActivity after mapping buttons 1–4.
    static const uint8_t rows[][5] = {{4, 6, 2, 0, 1}, {5, 7, 3, 8, 9}};
    for (unsigned i = 0; i < 2; ++i) console.rows[i] = pocket::activeLow(buttons, rows[i], 5);
    EpochCpu &cpu = console.cpu;
    for (unsigned i = 0; i < pocket::samples; ++i) {
        console.phase += 6000000 / 4;
        cpu.m_icount += console.phase / 48000;
        console.phase %= 48000;
        if (cpu.m_icount > 0) cpu.execute_run();
        audio[2*i] = audio[2*i + 1] = cpu.m_to ? 16384 : 0;
    }
    for (unsigned y = 0; y < 64; ++y) {
        for (unsigned x = 0; x < 50; ++x)
            *pixels++ = y < 32 ? console.pixel(0, 49 - x, y) : console.pixel(1, x, y - 32);
        for (unsigned x = 0; x < 25; ++x)
            *pixels++ = console.pixel(2, x + (y >= 32 ? 25 : 0), y % 32);
    }
}
}

uint8_t EpochCpu::read_byte(uint16_t address) {
    if (address < 0x1000) return rom[address];
    if (address >= 0x4000 && address < 0xc000) return cartridge[address - 0x4000];
    if (address >= 0xc000 && address < 0xd000) return console.ram[address & 2047];
    if (address >= 0xff80) return console.internal[address & 127];
    return 0xff;
}

void EpochCpu::write_byte(uint16_t address, uint8_t value) {
    if (address >= 0xc000 && address < 0xd000) console.ram[address & 2047] = value;
    if (address >= 0xff80) console.internal[address & 127] = value;
}

void EpochCpu::control(uint8_t value) {
    // All three controllers latch the 8-bit port B data on M's falling edge.
    if ((console.control & 2) && !(value & 2)) {
        // Input pins expose their pull-ups, even when the output latch is low.
        uint8_t pins = (m_pb_out & ~m_mb) | (m_pb_pullups & m_mb);
        for (unsigned i = 0; i < 3; ++i)
            if (value & (8u << i)) console.write(i, value & 4, pins);
    }
    console.control = value;
}

uint8_t EpochCpu::input() {
    uint8_t port = 0xff;
    if (console.control & 128) port &= console.rows[0];
    if (console.control & 64) port &= console.rows[1];
    return port;
}

void EpochCpu::port_c_write(uint8_t) {}

bool pocket::validEpochState(const uint8_t *data) {
    return validCopy(data, valid);
}

pocket::Board pocket::epoch(const uint8_t *boot, const uint8_t *cart) {
    rom = boot;
    cartridge = cart;
    std::memset(&console, 0, sizeof(console));
    auto &cpu = console.cpu;
    cpu.device_reset();
    cpu.m_ma = 0;
    cpu.m_mc = 255;
    cpu.m_va.b.h = 255;
    cpu.m_tm.b.l = 255;
    cpu.m_ovc0 = (cpu.m_tmm & 4 ? 128 : 8) * 255;
    cpu.m_pa_pullups = cpu.m_pb_pullups = cpu.m_pc_pullups = 255;
    return snapshot<console, valid>(75, 64, run);
}
