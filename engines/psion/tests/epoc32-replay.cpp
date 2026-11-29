// SPDX-License-Identifier: GPL-3.0-only
// Private native compatibility check using Psion Web Emulator by Joe Haines.
// https://joehaines.com/psion
#include "series7.h"
#include "windermere.h"
#include "../native/epoc/gray16.h"

#include <cstdint>
#include <fstream>
#include <iostream>
#include <iterator>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

static std::vector<uint8_t> readImage(const char *path) {
    std::ifstream input(path, std::ios::binary);
    if (!input) throw std::runtime_error(std::string("Cannot open ") + path);
    std::vector<uint8_t> image{std::istreambuf_iterator<char>(input), {}};
    if (image.empty() || input.bad()) throw std::runtime_error(std::string("Cannot read ") + path);
    return image;
}

static void writeFrame(EmuBase &machine, const std::string &path) {
    const int width = machine.getLCDWidth(), height = machine.getLCDHeight();
    std::vector<uint32_t> pixels(width * height);
    std::vector<uint8_t *> rows(height);
    for (int y = 0; y < height; ++y)
        rows[y] = reinterpret_cast<uint8_t *>(pixels.data() + y * width);
    machine.readLCDIntoBuffer(rows.data(), true);
    std::ofstream file(path, std::ios::binary);
    file.exceptions(std::ios::badbit | std::ios::failbit);
    file << "P6\n" << width << " " << height << "\n255\n";
    for (const uint32_t pixel : pixels) {
        file.put(static_cast<char>(pixel));
        file.put(static_cast<char>(pixel >> 8));
        file.put(static_cast<char>(pixel >> 16));
    }
    file.close();
}

template<typename T> static T argument() {
    T value;
    if (!(std::cin >> value)) throw std::runtime_error("Missing replay argument");
    return value;
}

int main(int argc, char **argv) try {
    if (argc != 4) throw std::runtime_error("Usage: epoc32-replay 5mx|5mx-16|7 firmware.bin card.img");
    std::unique_ptr<EmuBase> machine;
    const std::string model = argv[1];
    if (model == "5mx" || model == "5mx-16") {
        auto mx = std::make_unique<Windermere::Emulator>();
        mx->setVariant(Windermere::Variant::Mx5);
        mx->setPromDeviceName("SERIES5 MX");
        machine = std::move(mx);
    } else if (model == "7") {
        machine = std::make_unique<Series7::Emulator>();
    } else {
        throw std::runtime_error("Unknown machine: " + model);
    }

    auto rom = readImage(argv[2]);
    if (model == "5mx-16") psion::configureGray16(rom);
    const auto card = readImage(argv[3]);
    machine->setLoggingEnabled(false);
    machine->loadROM(rom.data(), rom.size());
    machine->setHostAudioEnabled(true, false);

    std::ofstream audio;
    auto step = [&](int frames) {
        if (frames < 0) throw std::runtime_error("Negative frame count");
        while (frames-- > 0) {
            machine->executeUntil(machine->currentCycles() + machine->getClockSpeed() / 64);
            int16_t samples[1024];
            auto count = machine->readAudioOutput(samples, 1024);
            if (audio.is_open()) audio.write(reinterpret_cast<const char *>(samples), count * sizeof(int16_t));
        }
        if (audio.is_open()) audio.flush();
    };
    auto key = [&](int code, bool down) { machine->setKeyboardKey(static_cast<EpocKey>(code), down); };
    std::string command;
    while (std::cin >> command) {
        if (command == "step") {
            step(argument<int>());
        } else if (command == "card") {
            if (!machine->attachCard(card.data(), card.size())) throw std::runtime_error("Card attach failed");
        } else if (command == "tap") {
            const int x = argument<int>(), y = argument<int>();
            machine->updateTouchInput(x, y, true);
            step(12);
            machine->updateTouchInput(x, y, false);
            step(16);
        } else if (command == "key") {
            const int code = argument<int>();
            key(code, true); step(8); key(code, false); step(16);
        } else if (command == "chord") {
            const int modifier = argument<int>(), code = argument<int>();
            key(modifier, true); step(2); key(code, true); step(7);
            key(code, false); key(modifier, false); step(16);
        } else if (command == "rgb") {
            writeFrame(*machine, argument<std::string>());
        } else if (command == "pcm") {
            if (audio.is_open()) audio.close();
            audio.exceptions(std::ios::badbit | std::ios::failbit);
            audio.open(argument<std::string>(), std::ios::binary);
        } else if (command == "quit") {
            break;
        } else {
            throw std::runtime_error("Unknown replay command: " + command);
        }
    }
    if (audio.is_open()) audio.close();
    return 0;
} catch (const std::exception &e) {
    std::cerr << e.what() << '\n';
    return 1;
}
