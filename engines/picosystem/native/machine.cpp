// SPDX-License-Identifier: GPL-3.0-only
#include "uf2.h"
#include <SDL.h>
#include <algorithm>
#include <cstdio>
#include <map>
#include <memory>
#include "ARMv6MCore.h"
#include "Logging.h"
#include "board/PicoSystem.h"

namespace {
constexpr size_t flashSize = 16u << 20;
using Page = std::array<uint8_t, 4096>;
using Changes = std::map<uint32_t, Page>;
struct Session {
    MemoryBus memory;
    ARMv6MCore cpu[2]{memory, memory};
    std::array<uint8_t, 16384> boot;
    std::unique_ptr<PicoSystemBoard> board;
    uint32_t pixels[240*240];
    uint8_t *flash = memory.mapAddress(0x10000000);
    std::vector<uint8_t> original;
    Changes saved;
    std::string saveFile;
    unsigned held = 0;
    bool presented = false;
    bool audioStarted = false;
    int32_t dcLevel = 0;
};
std::unique_ptr<Session> session;

bool restore(Session &s) {
    std::ifstream in(s.saveFile, std::ios::binary);
    if (!in) return errno == ENOENT;
    while (in.peek() != EOF) {
        uint32_t index;
        if (!in.read(reinterpret_cast<char *>(&index), sizeof(index)) ||
            index >= flashSize / sizeof(Page) || s.saved.count(index)) return false;
        auto &page = s.saved[index];
        if (!in.read(reinterpret_cast<char *>(page.data()), page.size())) return false;
        memcpy(s.flash + index * page.size(), page.data(), page.size());
    }
    return !in.bad();
}
uint32_t rgb(uint16_t v, int format) {
    if (format == SDL_PIXELFORMAT_ARGB4444 || format == SDL_PIXELFORMAT_BGRA4444) {
        unsigned r = format == SDL_PIXELFORMAT_ARGB4444 ? v >> 8 : v >> 4;
        unsigned g = format == SDL_PIXELFORMAT_ARGB4444 ? v >> 4 : v >> 8;
        unsigned b = format == SDL_PIXELFORMAT_ARGB4444 ? v : v >> 12;
        return ((r & 15) * 17 << 16) | ((g & 15) * 17 << 8) | ((b & 15) * 17);
    }
    unsigned r = v >> 11, g = v >> 5 & 63, b = v & 31;
    if (format == SDL_PIXELFORMAT_BGR565) std::swap(r, b);
    return ((r * 255 / 31) << 16) | ((g * 255 / 63) << 8) | (b * 255 / 31);
}
}

extern "C" void pico_pcm(const int16_t *, size_t);
void queueAudio(const int16_t *mono, unsigned n) {
    std::array<int16_t, 2048> stereo;
    while (n) {
        unsigned count = std::min(n, 1024u);
        for (unsigned i = 0; i < count; ++i) {
            // The board represents an idle piezo as constant negative PWM, which is silent on hardware.
            auto &s = *session;
            const int32_t level = static_cast<int32_t>(mono[i]) * 65536;
            if (!s.audioStarted) { s.dcLevel = level; s.audioStarted = true; }
            s.dcLevel += (level - s.dcLevel) / 256;
            stereo[2*i] = stereo[2*i+1] = static_cast<int16_t>((level - s.dcLevel) / 65536);
        }
        pico_pcm(stereo.data(), count);
        mono += count;
        n -= count;
    }
}
void updateScreenSettings() {}
void picoWindowCompleted() { if (session) session->presented = true; }

extern "C" bool pico_open(const char *game, const char *dir) {
    auto s = std::make_unique<Session>();
    std::ifstream boot(std::string(dir) + "/../../system/bootrom.bin", std::ios::binary);
    if (!boot.read(reinterpret_cast<char *>(s->boot.data()), s->boot.size()) || boot.peek()!=EOF) return false;
    memset(s->flash, 0xff, flashSize);
    if (!picosystem::loadFirmware(game, s->flash)) return false;
    s->original.assign(s->flash, s->flash + flashSize);
    s->saveFile = std::string(dir) + "/flash.pages";
    if (!restore(*s)) return false;
    s->memory.setCPUs(s->cpu);
    s->memory.setBootROM(s->boot.data());
    for (auto &c : s->cpu) s->memory.getClocks().addClockTarget(5,c.getClock());
    s->memory.reset();
    Logging::setEnabled(Logging::Level::Debug, false);
    Logging::setEnabled(Logging::Level::NotImplemented, false);
    s->board = std::make_unique<PicoSystemBoard>(s->memory, Options{});
    session = std::move(s);
    return true;
}
extern "C" bool pico_flush() {
    if (!session) return true;
    auto &s = *session;
    Changes changes;
    for (size_t pos = 0; pos < flashSize; pos += sizeof(Page)) {
        if (memcmp(s.flash + pos, s.original.data() + pos, sizeof(Page)))
            memcpy(changes[pos / sizeof(Page)].data(), s.flash + pos, sizeof(Page));
    }
    if (changes == s.saved) return true;
    auto tmp = s.saveFile + ".tmp";
    std::ofstream out(tmp, std::ios::binary | std::ios::trunc);
    for (auto &entry : changes) {
        out.write(reinterpret_cast<const char *>(&entry.first), sizeof(entry.first));
        out.write(reinterpret_cast<const char *>(entry.second.data()), entry.second.size());
    }
    out.close();
    if (!out || std::rename(tmp.c_str(), s.saveFile.c_str()) != 0) return false;
    s.saved.swap(changes);
    return true;
}
extern "C" void pico_close() { session.reset(); }
extern "C" const uint32_t *pico_step(int mask) {
    auto &s = *session;
    const SDL_Keycode keys[] = {SDLK_x, SDLK_v, 0, 0, SDLK_UP, SDLK_DOWN, SDLK_LEFT, SDLK_RIGHT, SDLK_z, SDLK_c};
    for (unsigned i=0; i<sizeof(keys)/sizeof(*keys); ++i) {
        if (!keys[i] || !((mask ^ s.held) & (1u << i))) continue;
        SDL_Event event{};
        event.type = mask & (1u << i) ? SDL_KEYDOWN : SDL_KEYUP;
        event.key.keysym.sym = keys[i];
        s.board->handleEvent(event);
    }
    s.held = mask;
    s.presented = false;
    for (int slice=0; slice<4; ++slice) {
        s.cpu[0].run(4);
        auto time = s.cpu[0].getClock().getTime();
        s.cpu[1].update(time);
        s.memory.peripheralUpdate(time);
        s.board->update(time);
        s.memory.getClocks().adjustClocks();
    }
    if (!s.presented) return nullptr;
    const auto *src = reinterpret_cast<const uint16_t *>(s.board->getScreenData());
    const int format = s.board->getScreenFormat();
    for (size_t i=0;i<240*240;++i) s.pixels[i] = rgb(src[i], format);
    return s.pixels;
}
