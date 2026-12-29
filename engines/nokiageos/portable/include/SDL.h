// SPDX-License-Identifier: GPL-3.0-only
// Small source-level substitutes for the names used by the selected DOSBox units.
#pragma once
#include <stdint.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

using Uint8 = uint8_t;
using Uint16 = uint16_t;
using Uint32 = uint32_t;
#define SDL_VERSION_ATLEAST(major, minor, patch) 0

inline uint32_t SDL_GetTicks() {
    timespec now{};
    clock_gettime(CLOCK_MONOTONIC, &now);
    return uint32_t(uint64_t(now.tv_sec) * 1000 + now.tv_nsec / 1000000);
}

inline void SDL_Delay(unsigned ms) {
    const timespec delay{time_t(ms / 1000), long(ms % 1000) * 1000000};
    nanosleep(&delay, nullptr);
}

inline int SDL_CDNumDrives() { return 0; }
inline const char *SDL_CDName(int) { return ""; }
inline unsigned MSF_TO_FRAMES(unsigned minutes, unsigned seconds, unsigned frames) {
    return (minutes * 60 + seconds) * 75 + frames;
}
