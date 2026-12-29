// SPDX-License-Identifier: GPL-3.0-only
#include "spg.h"
#include <algorithm>
#include <array>
#include <cstdio>
#include <memory>
#include <new>
#include <sys/stat.h>

namespace pocket::spg {
// The same CRC-32 as the library's ZIP importer and the pocket header.
uint32_t checksum(const uint8_t *bytes, size_t length) {
    static constexpr auto table = [] {
        std::array<uint32_t, 256> values{};
        for (unsigned i = 0; i < values.size(); ++i) {
            uint32_t n = i;
            for (unsigned bit = 0; bit < 8; ++bit)
                n = (n >> 1) ^ (n & 1 ? 0xedb88320u : 0);
            values[i] = n;
        }
        return values;
    }();
    uint32_t crc = 0xffffffffu;
    for (size_t i = 0; i < length; ++i) crc = (crc >> 8) ^ table[(crc ^ bytes[i]) & 255];
    return ~crc;
}

bool Machine::reset() {
    std::memset(&s, 0, sizeof(s));
    line = 0;
    copying = false;
    s.cpu.fir = 1;
    auto &m = s.m;
    m[0x281c] = 32;
    m[0x2836] = m[0x2837] = 511;
    for (unsigned i = 0x3000; i < 0x3100; i += 16)
        m[i + 9] = m[i + 11] = 0x8000;
    std::fill_n(m + 0x3410, 4, uint16_t(0x8000));
    m[0x3d13] = 0x36;
    m[0x3d17] = 6;
    m[0x3d22] = 0x1200;
    m[0x3d23] = 0x28;
    m[0x3d2c] = 0x1418;
    m[0x3d2d] = 0x1658;
    m[0x3d2e] = 7;
    m[0x3d31] = 0x20;
    const unsigned start = peek(0xfff7);
    if (start < 0x4000 || start == 0xffff || (cart.bytes && start >= cart.bytes / 2)) return false;
    s.cpu.r[pc] = start;
    return true;
}

bool valid(const State &s) {
    const auto &cpu = s.cpu;
    if (cpu.enabled > 3 || cpu.active > 3 || cpu.fir > 1 || cpu.halted > 1 ||
        cpu.faultPC > addressMask || cpu.reserved) return false;
    for (auto bits : cpu.shift) if (bits > 15) return false;
    const auto &p = s.pad;
    if (p.head >= fifoSize || p.count > fifoSize || p.probe > 15 || p.connected > 1 ||
        p.held > 4095 || p.sent > 4095 || p.delay > 97200 || p.idle > clockHz ||
        p.rx > 65536 * 16 * 11 || p.tx > 65536 * 16 * 11 || p.reserved[0] || p.reserved[1])
        return false;
    for (auto &v : s.voice)
        if (v.index > 88 || v.shift > 12 || (v.shift & 3)) return false;
    return s.busy <= 2 * 65535 + 166 && s.timerPhase < clockHz && s.soundPhase < 96 &&
           s.adcDelay <= 128 && s.beat <= 4095;
}

void Machine::run(unsigned held, uint32_t *pixels, int16_t *stereo) {
    s.pad.held = held & 4095;
    controls();
    // One full NTSC raster per shared frame. Average the DAC ticks within
    // each of the 800 output intervals. Keep the DAC phase across frames.
    constexpr unsigned frameCycles = lines * lineCycles;
    unsigned now = 0, sampleIndex = 0, count = 0;
    int left = 0, right = 0;
    auto &m = s.m;
    for (line = 0; line < lines; ++line) {
        const unsigned end = (line + 1) * lineCycles;
        while (now < end) {
            if (!s.busy && !s.cpu.halted) {
                const unsigned instruction = step();
                s.busy += instruction;
            }
            if (s.cpu.halted) {
                std::fill_n(pixels, width * height, 0u);
                std::fill_n(stereo, 2 * samples, int16_t(0));
                line = 0;
                return;
            }
            const unsigned next = (sampleIndex + 1) * frameCycles / samples;
            const unsigned cycles = std::min({s.busy, end - now, next - now, 96u - s.soundPhase});
            tick(cycles);
            now += cycles;
            s.busy -= cycles;
            s.soundPhase += cycles;
            if (s.soundPhase == 96) {
                s.soundPhase = 0;
                mix();
                left += int(m[0x3412]) - 32768;
                right += int(m[0x3413]) - 32768;
                ++count;
                if (!(++s.soundTicks & 3)) envelope();
            }
            if (now == next) {
                stereo[2 * sampleIndex] = int16_t(left / int(count));
                stereo[2 * sampleIndex + 1] = int16_t(right / int(count));
                ++sampleIndex;
                left = right = 0;
                count = 0;
            }
        }
        if (line < height) draw(pixels + line * width);
        if (line == m[0x2836]) m[0x2863] |= m[0x2862] & 2;
        if (line == height - 1) m[0x2863] |= m[0x2862] & 1;
    }
    m[0x2863] &= ~1;
    line = 0;
}
} // namespace pocket::spg

namespace pocket {
namespace {
struct Session {
    spg::Machine machine;
    std::unique_ptr<uint8_t[]> bios, game;
    VSmileMedia id;
};
std::unique_ptr<Session> active;

bool image(const char *path, uint32_t min, uint32_t max, std::unique_ptr<uint8_t[]> &buffer,
           spg::Image &view, uint32_t &crc) {
    if (!path || path[0] != '/') return false;
    struct stat st{};
    if (stat(path, &st) || !S_ISREG(st.st_mode) || st.st_size < min ||
        st.st_size > max || (st.st_size & 1)) return false;
    const auto size = uint32_t(st.st_size);
    buffer.reset(new (std::nothrow) uint8_t[size]);
    if (!buffer) return false;
    FILE *fp = std::fopen(path, "rb");
    if (!fp) return false;
    const bool ok = std::fread(buffer.get(), 1, size, fp) == size &&
                    std::fgetc(fp) == EOF && !std::ferror(fp);
    std::fclose(fp);
    if (!ok) return false;
    view = {buffer.get(), size};
    crc = spg::checksum(buffer.get(), size);
    return true;
}

// Local checks also apply to users of Board outside the shared frontend.
// Version the layout independently of the outer pocket session header.
struct Header {
    uint32_t magic, version;
    VSmileMedia id;
    uint32_t crc;
};
static_assert(sizeof(Header) == 24 && std::is_trivially_copyable_v<spg::State>);
constexpr unsigned magic = 0x314d5356, version = 1;

void save(uint8_t *out) {
    if (!active || !out) return;
    auto *payload = out + sizeof(Header);
    std::memcpy(payload, &active->machine.s, sizeof(spg::State));
    Header header{magic, version, active->id, spg::checksum(payload, sizeof(spg::State))};
    std::memcpy(out, &header, sizeof(header));
}

bool load(const uint8_t *in) {
    if (!active || !in) return false;
    Header header;
    std::memcpy(&header, in, sizeof(header));
    const auto *payload = in + sizeof(header);
    if (header.magic != magic || header.version != version ||
        std::memcmp(&header.id, &active->id, sizeof(header.id)) ||
        header.crc != spg::checksum(payload, sizeof(spg::State))) return false;
    spg::State candidate;
    std::memcpy(&candidate, payload, sizeof(candidate));
    if (!spg::valid(candidate)) return false;
    std::memcpy(&active->machine.s, payload, sizeof(candidate));
    return true;
}

void frame(unsigned buttons, uint32_t *pixels, int16_t *stereo) {
    if (active && pixels && stereo) active->machine.run(buttons, pixels, stereo);
}
} // namespace

Board vsmile(const char *firmware, const char *cartridge, VSmileMedia &identity) {
    if (active || !cartridge) return {};
    std::unique_ptr<Session> session(new (std::nothrow) Session{});
    if (!session) return {};
    auto &machine = session->machine;
    if (!image(firmware, 2u << 20, 2u << 20, session->bios, machine.firmware, session->id.firmware))
        return {};
    if (*cartridge && !image(cartridge, 2 * 0xfff8, 16u << 20, session->game,
                             machine.cart, session->id.cartCRC)) return {};
    if (!machine.reset()) return {};
    session->id.cartBytes = machine.cart.bytes;
    identity = session->id;
    active = std::move(session);
    return {spg::width, spg::height, frame, sizeof(Header) + sizeof(spg::State), save, load};
}

void vsmile_close() { active.reset(); }

VSmileStatus vsmile_status() {
    if (!active) return {};
    const auto &cpu = active->machine.s.cpu;
    return {cpu.halted ? cpu.faultPC : cpu.address(), cpu.faultOp, cpu.halted != 0};
}
} // namespace pocket
