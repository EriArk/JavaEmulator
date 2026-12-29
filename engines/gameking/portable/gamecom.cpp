// SPDX-License-Identifier: GPL-3.0-only
#include "gamecom.h"
#include "sm8521.h"
#include "audio.h"
#include <algorithm>
#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <string>
#include <unistd.h>
#include <zlib.h>

namespace pocket {
namespace {
struct Console {
    SM8521 cpu;
    GameComAudio audio;
    int pen = -1;
    std::string battery;
    uint8_t persisted[sizeof(cpu.nvram)];
};
std::unique_ptr<Console> active;

bool readFile(const std::string &path, uint8_t *out, size_t length, bool optional = false) {
    FILE *fp = std::fopen(path.c_str(), "rb");
    if (!fp) return optional && errno == ENOENT;
    const bool ok = std::fread(out, 1, length, fp) == length &&
                    std::fgetc(fp) == EOF && !std::ferror(fp);
    std::fclose(fp);
    return ok;
}

// Match GameComMedia. A 1792 KiB dump omits the first 32 banks.
// Keep the raw cartridge bytes and the identity of each slot separate.
bool cartridge(SM8521 &cpu, int slot, const char *path, GameComMedia &id) {
    const uint8_t marker = slot;
    id.carts = crc32(id.carts, &marker, 1);
    if (!*path) return true;
    if (*path != '/') return false;
    FILE *fp = std::fopen(path, "rb");
    if (!fp) return false;
    auto *rom = slot == 1 ? cpu.cart1_rom : cpu.cart2_rom;
    constexpr size_t capacity = sizeof(cpu.cart1_rom);
    size_t n = std::fread(rom, 1, capacity, fp);
    bool ok = std::fgetc(fp) == EOF && !std::ferror(fp);
    std::fclose(fp);
    if (!ok || !(n == 32768 || n == 262144 || n == 524288 ||
                 n == 1048576 || n == 1835008 || n == capacity)) return false;
    if (slot == 1) id.firstSize = n;
    id.carts = crc32(id.carts, rom, n);
    if (n == 1835008) {
        std::memmove(rom + 0x40000, rom, n);
        std::memset(rom, 0, 0x40000);
    } else {
        for (size_t offset = n; offset < capacity; offset += n)
            std::memcpy(rom + offset, rom, n);
    }
    (slot == 1 ? cpu.has_cart1 : cpu.has_cart2) = true;
    return true;
}

void resetAudio(Console &system) {
    auto &cpu = system.cpu;
    gamecom_audio_init(&system.audio);
    cpu.cb_userdata = &system.audio;
    cpu.on_dac_sample = gamecom_audio_on_dac_sample;
    cpu.on_sound_reg_write = gamecom_audio_on_reg_write;
    cpu.on_audio_frame_end = gamecom_audio_end_frame;
    cpu.on_bios_audio_clip = gamecom_audio_on_bios_clip;
    // A restored machine may already have run for hours. Do not replay
    // those cycles into the newly initialized sound pipeline.
    system.audio.last_tone_cycle = cpu.cycles;
    gamecom_audio_on_reg_write(&system.audio, &cpu.m_sound, cpu.cycles);
}

void save(uint8_t *out) {
    sm8521_serialize(&active->cpu, out, sm8521_serialize_size());
}
uint32_t le32(const uint8_t *p) {
    return p[0] | (p[1] << 8) | (p[2] << 16) | (uint32_t(p[3]) << 24);
}
bool restore(const uint8_t *in) {
    // Pinned CSP2 layout. Bound counters before handing them to clock
    // loops. No host pointers, audio queue or ROMs are part of this state.
    if (le32(in) != 0x43535032 || (in[25] != 1 && in[25] != 2) ||
        (in[12] | (in[13] << 8)) >= SM8521_SCREEN_WIDTH + 16 ||
        le32(in+56) >= SM8521_CPU_CLOCK_HZ || le32(in+68) >= 1600 ||
        le32(in+40) >= 0x7fffffff) return false;
    for (unsigned offset : {72u, 83u}) {
        auto divisor = le32(in+offset+3);
        if (!divisor || divisor > 65536 || le32(in+offset+7) >= divisor) return false;
    }
    if (!sm8521_unserialize(&active->cpu, in, sm8521_serialize_size())) return false;
    resetAudio(*active);
    return true;
}

// The upstream audio clock is 44.1 kHz. Match the shared frontend's
// fixed 800-frame stereo buffer without changing the guest timer rate.
void audioFrame(GameComAudio &audio, int16_t *out) {
    const unsigned count = audio.out_frames;
    if (!count) { std::fill_n(out, samples*2, 0); return; }
    for (unsigned i = 0; i < samples; ++i) {
        unsigned t = i * count, a = t / samples, b = std::min(a + 1, count - 1);
        int f = t % samples;
        for (unsigned ch = 0; ch < 2; ++ch) {
            int first = audio.out_stereo[2*a+ch], second = audio.out_stereo[2*b+ch];
            out[2*i+ch] = first + (second - first) * f / int(samples);
        }
    }
}

void frame(unsigned held, uint32_t *pixels, int16_t *stereo) {
    auto &machine = *active;
    auto &cpu = machine.cpu;
    // Up, down, left, right, A, B, C, D, Menu, Pause, Sound, Power, Reset.
    // The original controller profile has no Power binding.
    constexpr int buttons[] = {4,5,6,7,8,0,9,1,2,3,10,-1,12};
    unsigned keys = 0;
    for (unsigned i = 0; i < 13; ++i)
        if (buttons[i] >= 0 && (held & (1u << buttons[i]))) keys |= 1u << i;
    int cell = machine.pen;
    sm8521_set_input(&cpu, keys, cell >= 0, cell < 0 ? 0 : (cell & 15) * 16,
                      cell < 0 ? 0 : (cell >> 4) * 16);
    machine.audio.out_frames = 0;
    sm8521_run_cycles(&cpu, SM8521_CPU_CLOCK_HZ / 60);
    constexpr uint32_t palette[] = {0xdfff8f, 0x8fcf8f, 0x6f8f4f, 0x0f4f2f};
    for (unsigned i = 0; i < sizeof(cpu.display_buffer); ++i)
        pixels[i] = palette[cpu.display_buffer[i] & 3];
    audioFrame(machine.audio, stereo);
}
} // namespace

Board gamecom(const char *biosDir, const char *first, const char *second,
              const char *saves, GameComMedia &id) {
    if (active || *biosDir != '/') return {};
    try {
        auto machine = std::make_unique<Console>();
        auto &cpu = machine->cpu;
        sm8521_init(&cpu);
        cpu.vsync_enabled = true;
        cpu.allow_data_found_prompt = true;
        resetAudio(*machine);
        const std::string dir(biosDir);
        if (!readFile(dir + "/internal.bin", cpu.internal_rom, sizeof(cpu.internal_rom)) ||
            !readFile(dir + "/external.bin", cpu.external_rom, sizeof(cpu.external_rom))) return {};
        id = {};
        id.firmware = crc32(0, cpu.internal_rom, sizeof(cpu.internal_rom));
        id.firmware = crc32(id.firmware, cpu.external_rom, sizeof(cpu.external_rom));
        if (!cartridge(cpu, 1, first, id) || !cartridge(cpu, 2, second, id)) return {};
        if (saves) {
            if (*saves != '/') return {};
            machine->battery = std::string(saves) + "/gamecom.sram";
            if (!readFile(machine->battery, cpu.nvram, sizeof(cpu.nvram), true)) return {};
            std::memcpy(machine->persisted, cpu.nvram, sizeof(cpu.nvram));
        }
        active = std::move(machine);
        return {SM8521_SCREEN_WIDTH, SM8521_SCREEN_HEIGHT, frame, sm8521_serialize_size(), save, restore};
    } catch (...) { return {}; }
}

bool gamecom_flush() {
    if (!active || active->battery.empty()) return true;
    auto &s = *active;
    auto &ram = s.cpu.nvram;
    if (!std::memcmp(s.persisted, ram, sizeof(ram))) return true;
    try {
        std::string tmp = s.battery + ".XXXXXX";
        int fd = mkstemp(tmp.data());
        if (fd == -1) return false;
        bool ok = write(fd, ram, sizeof(ram)) == ssize_t(sizeof(ram)) && !fsync(fd);
        if (close(fd) || !ok || std::rename(tmp.c_str(), s.battery.c_str())) {
            unlink(tmp.c_str());
            return false;
        }
        std::memcpy(s.persisted, ram, sizeof(ram));
        return true;
    } catch (...) { return false; }
}
void gamecom_close() { active.reset(); }
void gamecom_pen(int cell) {
    if (active) active->pen = cell >= 0 && cell <= 0x9c && (cell & 15) <= 12 ? cell : -1;
}
unsigned gamecom_slot() {
    if (!active || !active->cpu.cartridge_executed_this_frame) return 0;
    const auto &cpu = active->cpu;
    if (cpu.latched_cart_slot == 1 && cpu.has_cart1) return 1;
    if (cpu.latched_cart_slot == 2 && cpu.has_cart2) return 2;
    return 0;
}
} // namespace pocket
