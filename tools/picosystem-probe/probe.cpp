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

#include "../../engines/picosystem/native/uf2.h"
#include "ARMv6MCore.h"
#include "board/PicoSystem.h"

namespace {
MemoryBus memory;
std::ofstream audio;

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
        rom.peek() != std::char_traits<char>::eof() || !picosystem::loadFirmware(argv[2], memory.mapAddress(0x10000000))) {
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
