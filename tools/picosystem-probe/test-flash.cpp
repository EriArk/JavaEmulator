// SPDX-License-Identifier: GPL-3.0-only
// Use a fresh scratch directory. No BIOS, SDK, firmware or emulator is needed.
#include "../../engines/picosystem/native/flash.h"
#include <cassert>
#include <filesystem>

namespace fs = std::filesystem;
using namespace picosystem;

static void write(const fs::path &path, const std::string &bytes) {
    std::ofstream out(path, std::ios::binary);
    out.write(bytes.data(), bytes.size());
    assert(out.good());
}

static std::string read(const fs::path &path) {
    std::ifstream in(path, std::ios::binary);
    return {std::istreambuf_iterator<char>(in), {}};
}

int main(int argc, char **argv) {
    if (argc != 2 || !fs::create_directory(argv[1])) return 2;
    const fs::path dir = argv[1], game = dir / "fixture.uf2", save = dir / "flash.pages";
    std::vector<uint8_t> bytes(16u << 20);
    // Minimal valid UF2 with one flash block. The parser needs no CPU code.
    std::string block(512, '\0');
    auto put = [&](unsigned pos, uint32_t n) {
        for (unsigned i = 0; i < 4; ++i) block[pos + i] = static_cast<char>(n >> (8 * i));
    };
    put(0, 0x0a324655); put(4, 0x9e5d5157); put(8, 0x2000);
    put(12, 0x10000000); put(16, 256); put(24, 1); put(28, 0xe48bff56);
    put(508, 0x0ab16f30);
    write(game, block);
    auto open = [&](FlashPages &pages) { return pages.open(game.c_str(), argv[1], bytes.data()); };
    {
        FlashPages pages;
        assert(open(pages) && pages.flush() && !fs::exists(save));
        assert(bytes.front() == 0 && bytes.back() == 255);
        bytes.back() = 42;
        assert(pages.flush());
    }
    std::string legacy("\xff\x0f\0\0", 4);
    legacy += std::string(4095, '\xff') + '*';
    assert(read(save) == legacy);
    {
        FlashPages pages;
        assert(open(pages) && bytes.back() == 42);
        assert(pages.flush() && read(save) == legacy);
        bytes[0] = 1;
        fs::create_directory(dir / "flash.pages.tmp");
        assert(!pages.flush() && read(save) == legacy);
        fs::remove(dir / "flash.pages.tmp");
        assert(pages.flush() && read(save).size() == 8200);
        bytes.front() = 0;
        bytes.back() = 255;
        assert(pages.flush() && read(save).empty());
    }
    auto outOfRange = legacy;
    outOfRange[1] = 0x10;
    for (const auto &bad : {legacy.substr(0, 3), legacy.substr(0, 4099), legacy + legacy, outOfRange}) {
        write(save, bad);
        FlashPages pages;
        assert(!open(pages) && read(save) == bad);
    }
    write(save, legacy);
    put(28, 0xe48bff59); // Wrong chip family
    write(game, block);
    FlashPages pages;
    assert(!open(pages) && read(save) == legacy);
}
