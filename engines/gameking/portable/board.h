// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <type_traits>

namespace pocket {
constexpr unsigned samples = 800;  // stereo, 48 kHz at 60 Hz
using Frame = void (*)(unsigned buttons, uint32_t *pixels, int16_t *stereo);
struct Board {
    unsigned width, height;
    Frame frame;
    size_t bytes;
    void (*save)(uint8_t *);
    bool (*load)(const uint8_t *);
};

// State is board-local, without BIOS, cartridge, callbacks or native pointers.
// Check bounds on a temporary copy before replacing a running machine.
template<auto &state, auto valid> Board snapshot(unsigned width, unsigned height, Frame frame) {
    using T = std::remove_reference_t<decltype(state)>;
    static_assert(std::is_trivially_copyable_v<T>);
    return {width, height, frame, sizeof(T),
        [](uint8_t *out) { std::memcpy(out, &state, sizeof(T)); },
        [](const uint8_t *in) {
            T candidate;
            std::memcpy(&candidate, in, sizeof(T));
            if (!valid(candidate)) return false;
            std::memcpy(&state, in, sizeof(T));
            return true;
        }};
}

inline uint8_t activeLow(unsigned held, const uint8_t *map, unsigned count) {
    uint8_t result = 0xff;
    for (unsigned i = 0; i < count; ++i) if (held & (1u << map[i])) result &= ~(1u << i);
    return result;
}

// Callers provide padded, read-only game and system images for the session.
Board epoch(const uint8_t *boot, const uint8_t *cart);
Board hartung(const uint8_t *boot, const uint8_t *cart);
Board gameking(const uint8_t *boot, const uint8_t *cart, bool color);

// The Microvision CPU and wiring depend on the cartridge. The supplied
// button mask follows the active-low convention of the software list.
Board microvision(const uint8_t *rom, unsigned bytes, unsigned clock,
                  unsigned pla, bool paddle, unsigned mask);
void microvision_paddle(unsigned position);

// The E-23 program and melody are separate regions of the same package.
// The display reads eight common lines, with forty segment pins per line.
Board brick(const uint8_t *rom, const uint8_t *melody);
bool brick_screen(const uint8_t *svg, size_t bytes);
void brick_pixels(const uint64_t *segments, uint32_t *pixels);
void lcd_screen_close();

// The cabinet and each R-Zone cartridge have their own CPU and glass.
enum class Sharp { Tiger, Toshinden, Forever, Indy };
constexpr unsigned sharp_width(Sharp type) {
    return type == Sharp::Tiger ? 493 : type == Sharp::Toshinden ? 464 :
           type == Sharp::Forever ? 456 : 475;
}
Board sharp(Sharp type, const uint8_t *program, const uint8_t *melody);
bool sharp_screen(Sharp type, const uint8_t *svg, size_t bytes);
void sharp_pixels(const uint64_t *groups, bool light, uint32_t *pixels);
}
