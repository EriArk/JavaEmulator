// SPDX-License-Identifier: GPL-3.0-only
// Replay the same guest input sequences on the portable Android core.
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <map>
#include <string>

extern "C" bool pico_open(const char *, const char *, const uint8_t *);
extern "C" bool pico_flush();
extern "C" void pico_close();
extern "C" const uint32_t *pico_step(int);

static unsigned changes, samples;
static int last;
extern "C" void pico_pcm(const int16_t *data, size_t count) {
    for (size_t i = 0; i < count; ++i) {
        const int level = data[2*i];
        if (level != last) ++changes;
        last = level;
        ++samples;
    }
}

int main(int argc, char **argv) {
    if (argc != 5) {
        std::fprintf(stderr, "Usage: probe boot.rom game.uf2 input.seq scratch-directory\n");
        return 2;
    }
    std::array<uint8_t, 16384> boot;
    std::ifstream rom(argv[1], std::ios::binary);
    std::ifstream sequence(argv[3]);
    if (!rom.read(reinterpret_cast<char *>(boot.data()), boot.size()) || rom.peek() != EOF ||
        !sequence || !pico_open(argv[2], argv[4], boot.data())) return 3;
    std::array<uint32_t, 240*240> pixels{};
    const std::map<std::string, int> buttons{{"B", 0}, {"Y", 1}, {"up", 4}, {"down", 5},
        {"left", 6}, {"right", 7}, {"A", 8}, {"X", 9}};
    unsigned ms = 0, at, frames = 0;
    int held = 0;
    std::string action, button;
    while (sequence >> at >> action) {
        while (ms < at) {
            if (const uint32_t *frame = pico_step(held)) {
                std::copy_n(frame, pixels.size(), pixels.begin());
                ++frames;
            }
            ms += 16;
        }
        if (action == "frame") {
            std::string name = std::string(argv[4]) + "/" + std::to_string(at) + ".xrgb";
            std::ofstream out(name, std::ios::binary);
            out.write(reinterpret_cast<const char *>(pixels.data()), sizeof(pixels));
            out.close();
            if (!out) return 4;
            std::printf("%u ms, %u frames, %u PCM changes\n", at, frames, changes);
            std::fflush(stdout);
        } else {
            if (!(sequence >> button) || !buttons.count(button)) return 5;
            int bit = 1 << buttons.at(button);
            if (action == "down") held |= bit;
            else if (action == "up") held &= ~bit;
            else return 5;
        }
    }
    if (!sequence.eof() || !frames || samples != ms * 48 || !pico_flush()) return 6;
    pico_close();
    // Reopen in the same process. A failed start must not replace the save.
    if (!pico_open(argv[2], argv[4], boot.data()) || !pico_flush()) return 7;
    pico_close();
}
