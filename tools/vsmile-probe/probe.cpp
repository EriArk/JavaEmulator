// SPDX-License-Identifier: GPL-3.0-only
#include "program.h"
#include "spg.h"
#include <algorithm>
#include <array>
#include <cstdio>
#include <cstring>
#include <string>
#include <unistd.h>

using namespace pocket;
using namespace probe;

namespace {
constexpr auto pixelCount = spg::width * spg::height;
std::array<uint32_t, pixelCount + 2> screen;
std::array<int16_t, 2 * samples + 2> sound;
Board board;
VSmileMedia id;
std::string systemFile, cartFile;

void writeFile(const std::string &path, const Bytes &bytes) {
    FILE *file = std::fopen(path.c_str(), "wb");
    assert(file && std::fwrite(bytes.data(), 1, bytes.size(), file) == bytes.size());
    assert(!std::fclose(file));
}

Bytes readFile(const std::string &path, size_t size) {
    FILE *file = std::fopen(path.c_str(), "rb");
    Bytes data(size);
    assert(file && std::fread(data.data(), 1, size, file) == size);
    assert(std::fgetc(file) == EOF && !std::ferror(file));
    assert(!std::fclose(file));
    return data;
}

void open(bool system = false) {
    board = vsmile(systemFile.c_str(), system ? "" : cartFile.c_str(), id);
    assert(board.width == 320 && board.height == 240 && board.frame && board.save && board.load);
    assert(board.bytes == 24 + sizeof(spg::State));
    assert(!vsmile(systemFile.c_str(), "", id).frame);
}

Bytes save() {
    Bytes data(board.bytes);
    board.save(data.data());
    return data;
}

spg::State state() {
    spg::State result;
    auto data = save();
    std::memcpy(&result, data.data() + 24, sizeof(result));
    assert(spg::valid(result));
    return result;
}

unsigned pixel(unsigned x, unsigned y) { return screen[1 + 320 * y + x]; }

void frame(unsigned input) {
    screen.fill(0xdeadbeef);
    sound.fill(0x1234);
    board.frame(input, screen.data() + 1, sound.data() + 1);
    const auto status = vsmile_status();
    if (status.halted) std::fprintf(stderr, "Unsupported %04x at %06x\n", status.opcode, status.pc);
    assert(!status.halted && screen.front() == 0xdeadbeef && screen.back() == 0xdeadbeef);
    assert(sound.front() == 0x1234 && sound.back() == 0x1234);
    assert(std::find(screen.begin() + 1, screen.end() - 1, 0xdeadbeef) == screen.end() - 1);
}

Bytes continuation() {
    frame(0x181); // held Right + OK + Red
    assert(pixel(158, 125) == 0xff0000 && pixel(157, 125) == 0x0000ff);
    auto data = save();
    auto append = [&](const auto &buf) {
        auto bytes = reinterpret_cast<const uint8_t *>(buf.data());
        data.insert(data.end(), bytes, bytes + buf.size() * sizeof(buf[0]));
    };
    append(screen);
    append(sound);
    return data;
}

void corrupt(const Bytes &good) {
    auto bad = good;
    bad[0] ^= 1;
    assert(!board.load(bad.data()));
    bad = good;
    bad.back() ^= 1;
    assert(!board.load(bad.data()));
    for (const size_t field : {
        offsetof(spg::State, pad) + offsetof(spg::Pad, count),
        offsetof(spg::State, cpu) + offsetof(spg::Cpu, shift),
        offsetof(spg::State, voice) + offsetof(spg::Voice, index),
        offsetof(spg::State, soundPhase), offsetof(spg::State, timerPhase) + 3
    }) {
        bad = good;
        bad[24 + field] = 255;
        uint32_t crc = spg::checksum(bad.data() + 24, bad.size() - 24);
        std::memcpy(bad.data() + 20, &crc, 4);
        assert(!board.load(bad.data()));
    }
    assert(save() == good);
}

void wrappedPalette() {
    auto game = cartridgeProgram();
    game.bytes.resize(0x20002);
    game.put(0x10000, 0x03e0); // Green in the next segment, distinct from the requested red.

    // Prefix the cartridge's vertical interrupt with a palette round trip
    // through RAM word zero. Only the DS form should cross into the cartridge.
    constexpr unsigned vector = 0xfff8;
    const unsigned handler = game.bytes[2 * vector] | (game.bytes[2 * vector + 1] << 8);
    game.put(vector, game.here);
    game.emit(0xd490); // push r1..r2
    game.literal(2, 0xffff);
    game.emit(0x92fa); // r1 = ds:[++r2]
    game.save(1, 0x31);
    game.load(1, 0x2b01);
    game.literal(2, 0xffff);
    game.emit(0xd2da); // [++r2] = r1
    game.save(2, 0x32);
    game.literal(2, 0xffff);
    game.emit(0x92da); // r1 = [++r2]
    game.save(1, 0x2b01);
    game.save(2, 0x33);
    game.load(1, 0x3d2f);
    game.save(1, 0x34); // DS must still be 1.
    game.emit(0x9090); // pop r1..r2
    game.jump(handler);

    writeFile(systemFile, systemProgram().bytes);
    writeFile(cartFile, game.bytes);
    open();
    frame(0);
    frame(0x181); // Right + OK + Red
    frame(0x181);
    const auto s = state();
    std::printf("Color report %02x, RAM[0] %04x, DS read %04x, sprite %06x\n",
                s.m[0x29], s.m[0], s.m[0x31], pixel(157, 125));
    std::fflush(stdout);
    assert(s.m[0x29] == 0x98 && s.m[0x2a] == 0xa1 && s.m[0x2c01] == 2);
    assert(s.m[0x31] == 0x03e0 && !s.m[0x32] && !s.m[0x33] && s.m[0x34] == 1);
    assert(s.m[0] == 0x7c00 && s.m[0x2b01] == 0x7c00);
    assert(pixel(157, 125) == 0xff0000 && pixel(156, 125) == 0x0000ff);
    assert(std::count(screen.begin(), screen.end(), 0xff0000) == 60);
    const auto checkpoint = save();
    const auto expected = continuation();
    assert(board.load(checkpoint.data()) && continuation() == expected);
    frame(0);
    frame(0);
    assert(state().m[0] == 0x7fff && pixel(159, 125) == 0xffffff);
    vsmile_close();
}

void exercise() {
    assert(spg::checksum(reinterpret_cast<const uint8_t *>("123456789"), 9) == 0xcbf43926);
    auto bios = systemProgram(), game = cartridgeProgram();
    writeFile(systemFile, bios.bytes);
    writeFile(cartFile, game.bytes);
    open(true);
    assert(id.cartBytes == 0 && id.cartCRC == 0);
    frame(0);
    assert(pixel(0, 0) == 0x00ff00 && pixel(1, 0) == 0x0000ff && pixel(2, 0) == 0xff0000);
    assert(std::all_of(sound.begin() + 1, sound.end() - 1, [](int x) { return x == 0; }));
    auto systemState = save();
    vsmile_close();
    open();
    assert(id.cartBytes == game.bytes.size() && id.cartCRC == spg::checksum(game.bytes.data(), game.bytes.size()));
    assert(!board.load(systemState.data()));
    frame(0);
    assert(state().m[0x2b] == 0xb1); // serial probe acknowledged by controller
    frame(0);
    auto s = state();
    assert(s.m[0x30] == 2 && s.cpu.r[0] == 0x27f0 && !s.cpu.active);
    assert(pixel(156, 124) == 0x0000ff && pixel(160, 124) == 0xffffff);
    assert(std::count(screen.begin(), screen.end(), 0xffffff) == 60);
    assert(std::count(screen.begin(), screen.end(), 0x0000ff) == pixelCount - 60);
    const auto range = std::minmax_element(sound.begin() + 1, sound.end() - 1);
    assert(*range.first < -1000 && *range.second > 1000);
    for (unsigned i = 1; i < 2 * samples; i += 2) assert(sound[i] == sound[i + 1]);
    std::printf("System + cartridge, %ux%u, 60 sprite pixels, PCM %d..%d, checkpoint %zu bytes\n",
                board.width, board.height, *range.first, *range.second, board.bytes);

    frame(0x181);
    s = state();
    assert(s.m[0x2c] == 0xc7 && s.m[0x2a] == 0xa1 && s.m[0x29] == 0x98);
    assert(s.m[0x2c01] == 1 && s.m[0x30] == 3);
    frame(0x181);
    assert(pixel(157, 125) == 0xff0000 && pixel(156, 125) == 0x0000ff);
    const auto checkpoint = save();
    writeFile("saved.state", checkpoint);
    const auto expected = continuation();
    writeFile("expected.bin", expected);
    assert(board.load(checkpoint.data()) && continuation() == expected);
    corrupt(save());

    frame(0);
    s = state();
    assert(s.m[0x2c] == 0xc0 && s.m[0x28] == 0x80 && s.m[0x29] == 0x90 && s.m[0x2a] == 0xa0);
    assert(s.m[0x2c01] == 3);
    constexpr unsigned packets[] = {0x98,0x94,0xa2,0xa4,0x87,0x8f,0xcf,0xc7,0xa1,0x92,0x91,0xa3};
    for (unsigned i = 0; i < 12; ++i) {
        frame(1u << i);
        const unsigned index = 0x20 + (packets[i] >> 4);
        assert(state().m[index] == packets[i]);
        frame(0);
        assert(state().m[index] == (packets[i] & 0xf0));
    }
    frame(0x653); // all colors and up-left
    s = state();
    assert(s.m[0x29] == 0x9f && s.m[0x28] == 0x87 && s.m[0x2c] == 0xcf);
    assert(s.m[0x2c01] == 2 && s.m[0x2c02] == 1);
    frame(0xff0);
    assert(state().m[0x28] == 0x80 && state().m[0x2c] == 0xc0);
    vsmile_close();
    std::puts("12 controls, combinations, release, deterministic replay and invalid state checks passed");

    game.put(0x6010, 0);
    writeFile(cartFile, game.bytes);
    open();
    assert(!board.load(checkpoint.data()));
    vsmile_close();
    game.put(0x6010, 0xaaaa);
    writeFile(cartFile, game.bytes);
    bios.put(0x5000, 0);
    writeFile(systemFile, bios.bytes);
    open();
    assert(!board.load(checkpoint.data()));
    vsmile_close();
    writeFile(systemFile, systemProgram().bytes);
    std::puts("Changed firmware and same-length changed cartridge rejected");
}

void failures() {
    const char *bios = systemFile.c_str(), *cart = cartFile.c_str();
    assert(!vsmile(nullptr, cart, id).frame && !vsmile(bios, nullptr, id).frame);
    assert(!vsmile("", cart, id).frame && !vsmile("system.bin", cart, id).frame);
    assert(!vsmile(bios, "game.bin", id).frame && !vsmile(cart, "", id).frame);
    const auto other = cartFile + ".invalid";
    const char *path = other.c_str();
    assert(!vsmile(bios, path, id).frame);
    writeFile(path, Bytes(2));
    for (off_t size : {0, 1, 2, 0x1ffee, 0x20001, (16 << 20) + 2}) {
        assert(!truncate(path, size));
        assert(!vsmile(bios, path, id).frame);
    }
    Program bad;
    for (unsigned invalid : {0, 0x3fff, 0xffff}) {
        bad.put(0xfff7, invalid);
        writeFile(path, bad.bytes);
        assert(!vsmile(bios, path, id).frame);
    }
    bad.put(0xfff7, 0x4000);
    bad.emit(0x5040);
    writeFile(path, bad.bytes);
    board = vsmile(bios, path, id);
    assert(board.frame);
    board.frame(0, screen.data(), sound.data());
    auto fault = vsmile_status();
    assert(fault.halted && fault.pc == 0x4000 && fault.opcode == 0x5040);
    assert(!screen[0] && !sound[0]);
    vsmile_close();
    vsmile_close();
    std::puts("Bad media and unsupported opcode checks passed");
}
} // namespace

void units();
int main(int argc, char **argv) {
    assert(argc == 3 && argv[1][0] == '/');
    const std::string dir = argv[1], mode = argv[2];
    if (mode == "wrap" || mode == "create") {
        systemFile = dir + "/wrap-system.bin";
        cartFile = dir + "/wrap-game.bin";
        wrappedPalette();
        if (mode == "wrap") return 0;
    }
    systemFile = dir + "/system.bin";
    cartFile = dir + "/game.bin";
    if (mode == "create") {
        units();
        exercise();
        failures();
    } else {
        assert(mode == "restore");
        open();
        auto data = readFile("saved.state", board.bytes);
        assert(board.load(data.data()));
        auto actual = continuation();
        assert(readFile("expected.bin", actual.size()) == actual);
        vsmile_close();
        std::puts("Fresh process matched the full next frame, stereo block and state");
    }
}
