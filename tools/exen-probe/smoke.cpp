// SPDX-License-Identifier: GPL-3.0-only
// Host only. Argument is the external simulator directory containing flash/.
#include "vm.h"

#include <algorithm>
#include <fstream>
#include <iostream>
#include <iterator>

using namespace exn;

static Buffer readFile(const std::string &path, size_t limit) {
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    require(input && input.tellg() > 0 && size_t(input.tellg()) <= limit, "Invalid input file");
    input.seekg(0);
    return Buffer(std::istreambuf_iterator<char>(input), {});
}

int main(int argc, char **argv) {
    try {
        require(argc == 2, "Usage: smoke <external simulator directory>");
        const std::string base = std::string(argv[1]) + "/";
        VM vm;
        vm.program.load(readFile(base + "flash/download1.exn", 16u << 20),
                        readFile(base + "gensimu.exe", 405504));
        require(vm.program.title == "CrazyCobra.GameTopLevel", "Unexpected test game");
        const auto ee = readFile(base + "flash/eeprom.dat", 2048);
        require(ee.size() == vm.state.eeprom.size(), "Wrong EEPROM size");
        std::copy(ee.begin(), ee.end(), vm.state.eeprom.begin());
        vm.start();
        const auto initial = vm.state.lcd;
        require(vm.presented && !vm.state.music.data.empty(), "Missing initial screen or melody");
        for (int step = 0; step < 20; ++step) {
            if (step == 10) vm.key('5', true);
            if (step == 13) vm.key('5', false);
            vm.tick(vm.state.period);
        }
        require(!vm.state.done && initial != vm.state.lcd, "Expected a screen transition");
        auto checkpoint = vm.save();
        vm.tick(vm.state.period);
        const auto expected = vm.save();
        vm.restore(checkpoint);
        require(vm.save() == checkpoint, "Checkpoint changed during restore");
        vm.tick(vm.state.period);
        require(vm.save() == expected, "Checkpoint replay diverged");
        checkpoint.back() ^= 1;
        bool rejected = false;
        try { vm.restore(checkpoint); } catch (const Error &) { rejected = true; }
        require(rejected && vm.save() == expected, "Corrupt checkpoint affected live state");
        std::cout << vm.program.title << " " << vm.program.classes.size() << " classes, "
                  << checkpoint.size() << " checkpoint bytes. Startup, key, replay and rejection passed.\n";
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    } catch (const Thrown &e) {
        std::cerr << "Unhandled guest exception " << e.object << '\n';
        return 1;
    }
}
