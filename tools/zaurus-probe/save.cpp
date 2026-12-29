// SPDX-License-Identifier: GPL-3.0-only
#include "session-save.h"
#include <cassert>
#include <string>

int main() {
    for (char command : {'S', 'Q'}) for (bool exit : {false, true}) for (bool canWrite : {false, true}) {
        int writes = 0, replies = 0;
        const bool done = command == 'Q' || exit;
        auto save = [&] { ++writes; return canWrite; };
        auto send = [&](char type, const char* bytes, uint32_t size) {
            ++replies;
            assert(type == (canWrite && done ? 'X' : 's'));
            if (canWrite) assert(size == 0);
            else assert(std::string(bytes, size) == "Could not save the Zaurus checkpoint");
        };
        try {
            bool quit = zaurusSave(command, exit, save, send);
            assert(canWrite || command == 'S');
            assert(quit == (done && canWrite) && replies == 1);
        } catch (const std::runtime_error& e) {
            assert(command == 'Q' && !canWrite && !replies);
            assert(std::string(e.what()) == "Could not save the Zaurus checkpoint");
        }
        assert(writes == 1);
    }
}
