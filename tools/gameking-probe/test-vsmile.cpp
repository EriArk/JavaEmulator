// SPDX-License-Identifier: GPL-3.0-only
// Exercise the exported machine API without direct access to the board.
#include "pocket.h"
#include "../vsmile-probe/program.h"
#include <algorithm>
#include <array>
#include <cstdio>
#include <cstring>
#include <string>
#include <sys/stat.h>

#ifdef NDEBUG
#error This probe requires assertions
#endif

namespace {
using probe::Bytes;
std::array<uint32_t, 320 * 240> pixels;
std::array<int16_t, 1600> stereo;
std::string root, command, bios, cart;

void writeFile(const std::string &path, const Bytes &data) {
    FILE *f = std::fopen(path.c_str(), "wb");
    assert(f && std::fwrite(data.data(), 1, data.size(), f) == data.size());
    assert(std::fclose(f) == 0);
}

Bytes readFile(const std::string &path, size_t length) {
    FILE *f = std::fopen(path.c_str(), "rb");
    Bytes data(length);
    assert(f && std::fread(data.data(), 1, length, f) == length);
    assert(std::fgetc(f) == EOF && !std::ferror(f) && std::fclose(f) == 0);
    return data;
}

void fields(const std::string &text) { writeFile(command, Bytes(text.begin(), text.end())); }

void start() {
    unsigned w = 0, h = 0;
    assert(pocket_open_with_saves(command.c_str(), root.c_str(), &w, &h));
    assert(w == 320 && h == 240 && !pocket_uses_pen() && !pocket_slot());
    assert(!pocket_open(command.c_str(), &w, &h) && !pocket_fault(nullptr, nullptr));
    assert(retro_serialize_size() == 32984);
}

Bytes save() {
    Bytes state(retro_serialize_size());
    assert(retro_serialize(state.data(), state.size()));
    return state;
}

void frame(unsigned buttons) {
    pocket_frame(buttons, pixels.data(), stereo.data());
    assert(!pocket_fault(nullptr, nullptr));
}

Bytes next() {
    frame(0x181); // Right, OK and Red
    assert(pixels[125 * 320 + 158] == 0xff0000 && pixels[125 * 320 + 157] == 0x0000ff);
    auto result = save();
    auto append = [&](const auto &buffer) {
        const auto *bytes = reinterpret_cast<const uint8_t *>(buffer.data());
        result.insert(result.end(), bytes, bytes + buffer.size() * sizeof(buffer[0]));
    };
    append(pixels);
    append(stereo);
    return result;
}

void create() {
    auto system = probe::systemProgram().bytes;
    auto game = probe::cartridgeProgram().bytes;
    writeFile(bios, system);
    writeFile(cart, game);
    const std::string systemOnly = "vsmile\n" + bios + "\n";
    const std::string both = systemOnly + cart + "\n";
    unsigned w = 0, h = 0;
    for (const auto &bad : {systemOnly, both + "\n", systemOnly + "relative.bin\n",
                            systemOnly + cart, std::string("vsmile\n\n\n")}) {
        fields(bad);
        assert(!pocket_open(command.c_str(), &w, &h) && !retro_serialize_size());
    }
    fields(systemOnly + "\n");
    assert(pocket_open(command.c_str(), &w, &h) && w == 320 && h == 240);
    frame(0);
    assert(pixels[0] == 0x00ff00 && pixels[1] == 0x0000ff && pixels[2] == 0xff0000);
    assert(std::all_of(stereo.begin(), stereo.end(), [](int value) { return value == 0; }));
    auto bootState = save();
    pocket_close();

    fields(both);
    start();
    assert(!retro_unserialize(bootState.data(), bootState.size()));
    frame(0);
    frame(0);
    assert(std::count(pixels.begin(), pixels.end(), 0xffffff) == 60);
    auto levels = std::minmax_element(stereo.begin(), stereo.end());
    assert(*levels.first == -1488 && *levels.second == 1488);
    frame(0x181);
    frame(0x181);
    auto good = save();
    const uint32_t header[] = {0x544b4350, 1, 12, 0x534ed14a, 0x20000, 0x386b5ae5};
    assert(!std::memcmp(good.data(), header, sizeof(header)));
    writeFile(root + "/slot.pocketstate", good);
    writeFile(root + "/next.bin", next());
    const auto before = save();
    assert(!retro_unserialize(good.data(), good.size() - 1));
    for (size_t offset : {size_t(8), size_t(24), good.size() - 1}) {
        auto bad = good;
        bad[offset] ^= 1;
        assert(!retro_unserialize(bad.data(), bad.size()) && save() == before);
    }
    assert(pocket_flush());
    pocket_close();
    for (auto *data : {&system, &game}) {
        const auto &path = data == &system ? bios : cart;
        data->front() ^= 1;
        writeFile(path, *data);
        start();
        assert(!retro_unserialize(good.data(), good.size()));
        pocket_close();
        data->front() ^= 1;
        writeFile(path, *data);
    }
    probe::Program bad;
    bad.emit(0x5040);
    writeFile(cart, bad.bytes);
    start();
    pocket_frame(0, pixels.data(), stereo.data());
    unsigned pc, op;
    assert(pocket_fault(&pc, &op) && pc == 0x4000 && op == 0x5040);
    assert(!retro_serialize(good.data(), good.size()));
    pocket_close();
    assert(!pocket_fault(nullptr, nullptr) && !retro_serialize_size());
    writeFile(cart, game);
    std::puts("PASS V.Smile machine commands, input, video, PCM, media identity and faults");
}
} // namespace

int main(int argc, char **argv) {
    assert(argc == 3 && argv[2][0] == '/');
    root = argv[2];
    command = root + "/vsmile.portable";
    bios = root + "/system.bin";
    cart = root + "/game.bin";
    if (std::strcmp(argv[1], "create") == 0) {
        assert(mkdir(root.c_str(), 0700) == 0);
        create();
    } else {
        assert(std::strcmp(argv[1], "restore") == 0);
        start();
        auto data = readFile(root + "/slot.pocketstate", retro_serialize_size());
        assert(retro_unserialize(data.data(), data.size()) && save() == data);
        auto actual = next();
        assert(actual == readFile(root + "/next.bin", actual.size()));
        pocket_close();
        std::puts("PASS V.Smile fresh process matched every pixel, sample and next checkpoint byte");
    }
}
