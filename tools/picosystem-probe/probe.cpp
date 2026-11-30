// Standalone PicoSystem compatibility probe. The engine and its board are supplied at build time.
#include <SDL.h>
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <iostream>
#include <map>
#include <string>
#include <vector>

#include "ARMv6MCore.h"
#include "board/PicoSystem.h"

namespace {
MemoryBus memory;
std::ofstream audio;

uint32_t read32(const uint8_t *p) {
    return uint32_t(p[0]) | uint32_t(p[1]) << 8 | uint32_t(p[2]) << 16 | uint32_t(p[3]) << 24;
}

bool loadFirmware(const char *path) {
    constexpr uint32_t flashBase = 0x10000000;
    constexpr uint32_t flashSize = 16 * 1024 * 1024;
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    const std::streamoff length = input.tellg();
    if (length <= 0 || length % 512 || length / 512 > flashSize) return false;
    const auto blockCount = static_cast<uint32_t>(length / 512);
    std::vector<bool> seen(blockCount);
    input.seekg(0);
    std::array<uint8_t, 512> block{};
    bool bootBlock = false;
    for (uint32_t i = 0; i < blockCount; ++i) {
        if (!input.read(reinterpret_cast<char *>(block.data()), block.size())) return false;
        const auto word = [&](size_t offset) { return read32(block.data() + offset); };
        const auto flags = word(8), address = word(12), size = word(16), number = word(20);
        if (word(0) != 0x0a324655 || word(4) != 0x9e5d5157 || word(508) != 0x0ab16f30 ||
            word(24) != blockCount || number >= blockCount || seen[number]) return false;
        seen[number] = true;
        if (flags & 1) continue; // UF2 metadata marked "not main flash"
        if ((flags & 0x1000) || ((flags & 0x2000) && word(28) != 0xe48bff56) ||
            size == 0 || size > 476 || address < flashBase || address - flashBase > flashSize - size)
            return false;
        auto *dest = memory.mapAddress(address);
        if (!dest) return false;
        std::memcpy(dest, block.data() + 32, size);
        if (address == flashBase) bootBlock = true;
    }
    return bootBlock;
}

bool capture(PicoSystemBoard &board, int time) {
    int width, height;
    board.getScreenSize(width, height);
    const auto name = "frame-" + std::to_string(time);
    std::ofstream frame(name + ".raw", std::ios::binary);
    frame.write(reinterpret_cast<const char *>(board.getScreenData()), width * height * 2);
    std::cout << name << " " << width << " " << height << " " << std::hex
              << board.getScreenFormat() << std::dec << '\n';
    return bool(frame);
}

// The board receives the same SDL keys as DERP's interactive desktop frontend.
const std::map<std::string, SDL_Keycode> keys{
    {"left", SDLK_LEFT}, {"right", SDLK_RIGHT}, {"up", SDLK_UP}, {"down", SDLK_DOWN},
    {"A", SDLK_z}, {"B", SDLK_x}, {"X", SDLK_c}, {"Y", SDLK_v}
};
} // namespace

void updateScreenSettings() {} // capture() queries the active format on every frame

void queueAudio(const int16_t *samples, unsigned count) {
    audio.write(reinterpret_cast<const char *>(samples), count * sizeof(*samples));
}

int main(int argc, char **argv) {
    if (argc != 4) {
        std::cerr << "Usage: picosystem-probe bootrom.bin game.uf2 input.seq\n";
        return 1;
    }
    std::array<uint8_t, 16384> boot{};
    std::ifstream rom(argv[1], std::ios::binary);
    if (!rom.read(reinterpret_cast<char *>(boot.data()), boot.size()) ||
        rom.peek() != std::char_traits<char>::eof() || !loadFirmware(argv[2])) {
        std::cerr << "Invalid boot ROM or RP2040 flash UF2\n";
        return 1;
    }
    std::ifstream script(argv[3]);
    audio.open("audio.s16", std::ios::binary);
    if (!script || !audio) return 1;

    ARMv6MCore cpus[]{memory, memory};
    memory.setCPUs(cpus);
    memory.setBootROM(boot.data());
    auto &clocks = memory.getClocks();
    for (auto &cpu : cpus) clocks.addClockTarget(5, cpu.getClock());
    memory.reset();
    Options options;
    PicoSystemBoard board(memory, options);

    int elapsed = 0;
    int target;
    std::string action;
    while (script >> std::ws && script.peek() != std::char_traits<char>::eof()) {
        if (!(script >> target >> action) || target < elapsed) return 1;
        while (elapsed < target) {
            const int step = std::min(5, target - elapsed);
            cpus[0].run(step);
            const auto time = cpus[0].getClock().getTime();
            cpus[1].update(time);
            memory.peripheralUpdate(time);
            board.update(time);
            clocks.adjustClocks();
            elapsed += step;
        }
        if (action == "frame") {
            if (!capture(board, elapsed)) return 1;
        } else {
            std::string key;
            if ((action != "down" && action != "up") || !(script >> key)) return 1;
            const auto it = keys.find(key);
            if (it == keys.end()) return 1;
            SDL_Event event{};
            event.type = action == "down" ? SDL_KEYDOWN : SDL_KEYUP;
            event.key.keysym.sym = it->second;
            board.handleEvent(event);
        }
    }
    audio.flush();
    return script.eof() && audio ? 0 : 1;
}
