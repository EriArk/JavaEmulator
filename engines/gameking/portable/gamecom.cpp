// SPDX-License-Identifier: GPL-3.0-only
#include "gamecom.h"
#include "sm8521.h"
#include "audio.h"
#include <algorithm>
#include <cerrno>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <memory>
#include <new>
#include <string>
#include <unistd.h>
#include <zlib.h>

namespace pocket {
namespace {
// The pinned SM8521 feeds the clip callback from a ROM bank. Keep its
// original source even if the guest subsequently switches cartridges.
struct Clip {
    uint16_t offset, blocks, position;
    uint8_t bank, slot;
};

struct Console {
    SM8521 cpu;
    GameComAudio audio;
    Clip clip{};
    bool saveAudio = true;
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

void startClip(void *userdata, const uint8_t *data, size_t length, uint8_t bank) {
    const auto &cpu = active->cpu;
    // The clip callback replaces the queue immediately. Mix the elapsed
    // part of this frame with the previous clip before switching sources.
    gamecom_audio_end_frame(userdata, cpu.cycles);
    const auto *args = cpu.m_register_ram + 0x38;
    const unsigned address = (args[2] << 8) | args[3];
    const unsigned select = cpu.m_p_ram[SM8521_P3] & 0xc0;
    const unsigned slot = select == 0x40 ? 1 : select == 0x80 ? 2 : cpu.latched_cart_slot;
    active->clip = {uint16_t(address - 0x6000), uint16_t(length / 32), 0, bank,
                    uint8_t(bank < 0x20 ? 0 : slot)};
    gamecom_audio_on_bios_clip(userdata, data, length, bank);
}

void resetAudio(Console &system) {
    auto &cpu = system.cpu;
    gamecom_audio_init(&system.audio);
    cpu.cb_userdata = &system.audio;
    cpu.on_dac_sample = gamecom_audio_on_dac_sample;
    cpu.on_sound_reg_write = gamecom_audio_on_reg_write;
    cpu.on_audio_frame_end = gamecom_audio_end_frame;
    cpu.on_bios_audio_clip = startClip;
    system.clip = {};
    // A restored machine may already have run for hours. Do not replay
    // those cycles into the newly initialized sound pipeline.
    system.audio.last_tone_cycle = cpu.cycles;
    gamecom_audio_on_reg_write(&system.audio, &cpu.m_sound, cpu.cycles);
}

// CSP2 leaves header bytes 105..127 zero and has a separate 8 KiB page
// for non-vsync LCD capture. This adapter always runs with vsync enabled.
// An old core ignores the inactive page and clears the tag on its next
// save, so stale audio cannot be mistaken for a newly recorded phase.
constexpr size_t tagOffset = 105;
// The core admits the saved-data prompt once per boot, but CSP2 omits
// that decision. Older saves have zero here, as on a fresh console.
constexpr size_t promptSeenOffset = tagOffset + 4;
constexpr size_t stateBytes = 66184;
constexpr size_t audioOffset = stateBytes - sizeof(SM8521::display_buffer)
                               - sizeof(SM8521::committed_vram_page);
constexpr char audioTag[] = "GCA1";
struct AudioState {
    double phase;
    float toneX, toneY, dacX, dacY;
    float delay[4][2];
    uint16_t div[3], lfsr;
    uint8_t index[2];
    int8_t sample[3];
    uint8_t flags;
    Clip clip;
    uint16_t reserved;
};
// Same little-endian hosts as the outer pocket header. No C bool, size_t,
// pointers, filter coefficients, output queue or clip samples on disk.
static_assert(std::numeric_limits<float>::is_iec559 && std::numeric_limits<double>::is_iec559);
static_assert(sizeof(AudioState) == 80 && offsetof(AudioState, clip) == 70);
static_assert(sizeof(AudioState) <= sizeof(SM8521::committed_vram_page));

AudioState capture(const Console &system) {
    const auto &a = system.audio;
    AudioState s{};
    s.phase = a.tone_cycle_accum;
    s.toneX = a.tone_dc_prev_x;
    s.toneY = a.tone_dc_prev_y;
    s.dacX = a.dac_dc_prev_x;
    s.dacY = a.dac_dc_prev_y;
    const BiquadFilter *filters[] = {&a.hpf_310, &a.bpf_1350, &a.peak_1220, &a.lpf_3450};
    for (unsigned i = 0; i < 4; ++i) {
        s.delay[i][0] = filters[i]->z1;
        s.delay[i][1] = filters[i]->z2;
    }
    s.div[0] = a.sg0_div;
    s.div[1] = a.sg1_div;
    s.div[2] = a.sg2_div;
    s.lfsr = a.sg2_lfsr;
    s.index[0] = a.sg0_index;
    s.index[1] = a.sg1_index;
    s.sample[0] = a.sg0_sample;
    s.sample[1] = a.sg1_sample;
    s.sample[2] = a.sg2_sample;
    s.flags = a.sg0_run | (a.sg1_run << 1) | (a.sg2_run << 2) | (a.dac_active << 3);
    if (a.clip_read_pos != a.clip_write_pos) {
        s.clip = system.clip;
        s.clip.position = a.clip_read_pos;
    }
    return s;
}

bool validAudio(const AudioState &s) {
    constexpr double period = double(SM8521_CPU_CLOCK_HZ) / GAMECOM_AUDIO_SAMPLE_RATE;
    if (!(s.phase >= 0 && s.phase < period) || s.flags > 15 || s.reserved ||
        !s.lfsr || s.lfsr > 0x7fff || s.index[0] >= 32 || s.index[1] >= 32) return false;
    for (auto div : s.div) if (div > 4095) return false;
    for (auto v : s.sample) if (v < -8 || v > 7) return false;
    if (!(std::abs(s.toneX) <= 1 && std::abs(s.toneY) <= 3 &&
          std::abs(s.dacX) <= 1 && std::abs(s.dacY) <= 3)) return false;
    for (const auto &filter : s.delay)
        for (float v : filter) if (!(std::abs(v) <= 128)) return false;
    const auto &c = s.clip;
    if (!c.blocks) return !c.bank && !c.slot && !c.offset && !c.position;
    if (c.blocks > 2048 || c.offset >= 8192 || c.position >= GAMECOM_CLIP_RING_SIZE) return false;
    if (c.bank < 0x20) return c.slot == 0;
    return (c.slot == 1 && active->cpu.has_cart1) || (c.slot == 2 && active->cpu.has_cart2);
}

// The pinned clip callback replaces the queue and always starts at zero.
// Rebuild it from the media already matched by the outer header. Validate
// the cursor on a temporary mixer before changing the running machine.
bool rebuildClip(const SM8521 &cpu, const Clip &c, GameComAudio &a) {
    const uint8_t *source = c.slot == 0 ? cpu.external_rom :
                            c.slot == 1 ? cpu.cart1_rom : cpu.cart2_rom;
    const size_t size = c.slot ? sizeof(cpu.cart1_rom) : sizeof(cpu.external_rom);
    const size_t start = (size_t(c.bank) << 13) + c.offset;
    const size_t length = size_t(c.blocks) * 32;
    std::unique_ptr<uint8_t[]> wrapped;
    if (start + length > size) {
        wrapped.reset(new (std::nothrow) uint8_t[length]);
        if (!wrapped) return false;
        std::memcpy(wrapped.get(), source + start, size - start);
        std::memcpy(wrapped.get() + (size - start), source, length - (size - start));
    }
    gamecom_audio_on_bios_clip(&a, wrapped ? wrapped.get() : source + start, length, c.bank);
    if (c.position >= a.clip_write_pos) return false;
    a.clip_read_pos = c.position;
    return true;
}

void resumeAudio(Console &system, const AudioState &s) {
    auto &a = system.audio;
    // The frame-end callback advances the mixer to exactly cpu.cycles.
    // resetAudio already restored the register snapshot and cycle anchor.
    a.tone_cycle_accum = s.phase;
    a.tone_dc_prev_x = s.toneX;
    a.tone_dc_prev_y = s.toneY;
    a.dac_dc_prev_x = s.dacX;
    a.dac_dc_prev_y = s.dacY;
    BiquadFilter *filters[] = {&a.hpf_310, &a.bpf_1350, &a.peak_1220, &a.lpf_3450};
    for (unsigned i = 0; i < 4; ++i) {
        filters[i]->z1 = s.delay[i][0];
        filters[i]->z2 = s.delay[i][1];
    }
    a.sg0_div = s.div[0];
    a.sg1_div = s.div[1];
    a.sg2_div = s.div[2];
    a.sg2_lfsr = s.lfsr;
    a.sg0_index = s.index[0];
    a.sg1_index = s.index[1];
    a.sg0_sample = s.sample[0];
    a.sg1_sample = s.sample[1];
    a.sg2_sample = s.sample[2];
    a.sg0_run = s.flags & 1;
    a.sg1_run = s.flags & 2;
    a.sg2_run = s.flags & 4;
    if (s.flags & 8)
        gamecom_audio_on_dac_sample(&a, system.cpu.m_sound.sgda, system.cpu.cycles);
    system.clip = s.clip;
}

void save(uint8_t *out) {
    sm8521_serialize(&active->cpu, out, stateBytes);
    out[promptSeenOffset] = !active->cpu.allow_data_found_prompt;
    if (active->saveAudio && active->cpu.vsync_enabled && !active->cpu.committed_vram_valid) {
        const auto sound = capture(*active);
        std::memcpy(out + tagOffset, audioTag, 4);
        std::memcpy(out + audioOffset, &sound, sizeof(sound));
    }
}
uint32_t le32(const uint8_t *p) {
    return p[0] | (p[1] << 8) | (p[2] << 16) | (uint32_t(p[3]) << 24);
}
bool restore(const uint8_t *in) {
    // Pinned CSP2 layout. Bound counters before handing them to clock
    // loops. No host pointers, audio queue or ROMs are part of this state.
    if (le32(in) != 0x43535032 || (in[25] != 1 && in[25] != 2) || in[promptSeenOffset] > 1 ||
        (in[12] | (in[13] << 8)) >= SM8521_SCREEN_WIDTH + 16 ||
        le32(in+56) >= SM8521_CPU_CLOCK_HZ || le32(in+68) >= 1600 ||
        le32(in+40) >= 0x7fffffff) return false;
    for (unsigned offset : {72u, 83u}) {
        auto divisor = le32(in+offset+3);
        if (!divisor || divisor > 65536 || le32(in+offset+7) >= divisor) return false;
    }
    const bool hasAudio = le32(in + tagOffset) != 0;
    AudioState sound{};
    std::unique_ptr<GameComAudio> pending;
    if (hasAudio) {
        if (!active->cpu.vsync_enabled || in[27] || std::memcmp(in + tagOffset, audioTag, 4))
            return false;
        std::memcpy(&sound, in + audioOffset, sizeof(sound));
        if (!validAudio(sound)) return false;
        if (sound.clip.blocks) {
            pending.reset(new (std::nothrow) GameComAudio{});
            if (!pending || !rebuildClip(active->cpu, sound.clip, *pending)) return false;
        }
    }
    if (!sm8521_unserialize(&active->cpu, in, stateBytes)) return false;
    active->cpu.allow_data_found_prompt = !in[promptSeenOffset];
    resetAudio(*active);
    // Keep a legacy snapshot byte-identical until the guest runs again.
    active->saveAudio = hasAudio;
    if (hasAudio) {
        std::memset(active->cpu.committed_vram_page, 0, sizeof(sound));
        resumeAudio(*active, sound);
        if (pending) {
            auto &a = active->audio;
            std::copy_n(pending->clip_ring, pending->clip_write_pos, a.clip_ring);
            a.clip_read_pos = pending->clip_read_pos;
            a.clip_write_pos = pending->clip_write_pos;
        }
    }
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
    machine.saveAudio = true;
    constexpr uint32_t palette[] = {0xdfff8f, 0x8fcf8f, 0x6f8f4f, 0x0f4f2f};
    for (unsigned i = 0; i < sizeof(cpu.display_buffer); ++i)
        pixels[i] = palette[cpu.display_buffer[i] & 3];
    audioFrame(machine.audio, stereo);
}
} // namespace

Board gamecom(const char *biosDir, const char *first, const char *second,
              const char *saves, GameComMedia &id) {
    if (active || *biosDir != '/' || sm8521_serialize_size() != stateBytes) return {};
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
        return {SM8521_SCREEN_WIDTH, SM8521_SCREEN_HEIGHT, frame, stateBytes, save, restore};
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
