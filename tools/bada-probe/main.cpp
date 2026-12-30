// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"
#include <algorithm>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <zlib.h>

using namespace wave;
namespace fs = std::filesystem;

int main(int argc, char** argv) {
    if (argc == 3 && std::string_view(argv[1]) == "inspect") {
        try {
            Program p(argv[2]);
            std::cout << (p.hard_float ? "hard" : "soft") << " imports " << p.imports.size()
                      << " relocations " << p.relocs.size() << "\n";
        } catch (const std::exception& e) { std::cerr << e.what() << "\n"; return 1; }
        return 0;
    }
    if (argc < 5 || argc > 6) {
        std::cerr << "Usage: probe EXE RES HOME FRAMES [CAPTURE_DIR] < input.seq\n";
        return 2;
    }
    try {
        struct Event { int frame, kind, x, y; };
        std::vector<Event> events;
        Event input;
        while (std::cin >> input.frame >> input.kind >> input.x >> input.y) events.push_back(input);
        require(std::cin.eof(), "Invalid input sequence");
        int count = std::stoi(argv[4]);
        require(count > 0 && count <= 60000, "Invalid frame count");
        Phone p(argv[1], argv[2], argv[3]);
        std::vector<u32> pixels(width * height);
        std::cout << "abi " << (p.hard_float() ? "hard" : "soft") << " keyboard " << p.has_keyboard() << "\n";
        for (int i = 0; i < count; ++i) {
            for (const auto& e : events) if (i == e.frame) {
                if (e.kind < 3) p.touch(e.kind, e.x, e.y);
                else if (e.kind == 3 || e.kind == 4) p.key(e.x, e.kind == 3);
                // Kind 5 captures a frame. Kinds 6–8 mirror 0–2 for a second contact.
                else if (e.kind >= 6 && e.kind <= 8) p.touch(e.kind - 6, e.x, e.y, 1);
            }
            if (!p.frame(pixels.data())) { std::cout << "exit " << i << "\n"; break; }
            u32 crc = crc32(0, reinterpret_cast<const Bytef*>(pixels.data()), pixels.size() * 4);
            std::cout << "frame " << i << " " << std::hex << pixels.front() << " " << crc << std::dec << "\n";
            if (argc == 6 && std::any_of(events.begin(), events.end(), [i](const Event& e) {
                    return e.frame == i && e.kind == 5;
                })) {
                std::ofstream file(fs::path(argv[5]) / (std::to_string(i) + ".xrgb"), std::ios::binary);
                file.write(reinterpret_cast<const char*>(pixels.data()), pixels.size() * 4);
                require(bool(file), "Could not save guest frame");
            }
        }
        p.stop();
    } catch (const std::exception& e) { std::cerr << e.what() << "\n"; return 1; }
}
