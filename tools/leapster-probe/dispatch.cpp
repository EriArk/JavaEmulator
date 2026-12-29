// SPDX-License-Identifier: GPL-3.0-only
// Generated inputs only. Exercise the same command and state format as PocketCore.
#include "pocket.h"
#include "program.h"
#include <cstdio>
#include <filesystem>
#include <zlib.h>

namespace {
namespace fs = std::filesystem;
using namespace diagnostic;
using Bytes = std::vector<Byte>;
using std::string;
Word pixels[panel * panel];
int16_t pcm[2 * pocket::samples];
unsigned width, height;

void write(const string &name, const void *data, size_t bytes) {
    FILE *file = std::fopen(name.c_str(), "wbx");
    assert(file && std::fwrite(data, 1, bytes, file) == bytes && !std::fclose(file));
}

Bytes read(const string &name, size_t bytes) {
    Bytes data(bytes);
    FILE *file = std::fopen(name.c_str(), "rb");
    assert(file && std::fread(data.data(), 1, bytes, file) == bytes &&
           std::fgetc(file) == EOF && !std::fclose(file));
    return data;
}

void command(const string &name, const string &lines) {
    write(name + ".portable", lines.data(), lines.size());
}

void generate(const string &base) {
    assert(fs::create_directory("shared"));
    Bytes bios(2 * MiB), cart(0x9000);
    boot(bios);
    write("first.bin", bios.data(), bios.size());
    bios.resize(8 * MiB);
    write("second.bin", bios.data(), bios.size());
    cartridge(cart, false);
    write("game.bin", cart.data(), cart.size());
    cart.back() = 1;
    write("other.bin", cart.data(), cart.size());
    cart.assign(cart.size(), 0);
    cartridge(cart, true);
    write("two.leapster", cart.data(), cart.size());
    Program{cart}.word(0x5abcdeff);
    write("bad.bin", cart.data(), cart.size());
    const string original = "leapster\n" + base + "first.bin\n";
    const string second = "leapster2\n" + base + "second.bin\n";
    const string console = "\n" + base + "shared\n";
    command("leapster", original + base + "game.bin" + console);
    command("leapster2", second + base + "two.leapster" + console);
    command("system", original + console);
    command("system2", second + console);
    command("other", original + base + "other.bin" + console);
    command("fault", original + base + "bad.bin" + console);

    unsigned index = 0;
    for (auto &lines : {original + "\n", original + console + "\n", original + "\n\n",
                        original + "\nshared\n", original + "\n" + base + "shared/../shared\n",
                        original + "game.bin" + console, "leapster\nfirst.bin\n" + console,
                        "leapster2\n" + base + "first.bin\n" + console,
                        original + "\n" + base + "absent\n", original + "\n" + base + "first.bin\n",
                        original + "\n" + base + "shared", original + string(1000, 'x') + console}) {
        string name = "invalid-" + std::to_string(++index);
        command(name, lines);
        assert(!pocket_open_with_saves((name + ".portable").c_str(), base.c_str(), &width, &height));
    }
    assert(!pocket_open_with_saves("leapster.portable", ".", &width, &height));
    assert(!pocket_is_leapster() && !pocket_uses_pen() && !retro_serialize_size());
}

void open(const string &file, const char *saves = nullptr) {
    auto path = file + ".portable";
    assert(saves ? pocket_open_with_saves(path.c_str(), saves, &width, &height)
                 : pocket_open(path.c_str(), &width, &height));
    assert(width == panel && height == panel && pocket_uses_pen() && pocket_is_leapster());
    assert(!pocket_open(path.c_str(), &width, &height) && !pocket_fault(nullptr, nullptr));
}

void frame(unsigned buttons, int pen) {
    pocket_pen(pen);
    pocket_frame(buttons, pixels, pcm);
    assert(!pocket_fault_detail(nullptr, nullptr));
}

Bytes snapshot() {
    Bytes bytes(retro_serialize_size());
    assert(retro_serialize(bytes.data(), bytes.size()));
    return bytes;
}

void systemAndFault() {
    for (const char *name : {"system", "system2"}) {
        open(name);
        frame(0, -1);
        assert(pixels[0] == 0xffffffff && pixels[1] == 0xff0000ff);
        for (auto s : pcm) assert(!s);
        pocket_close();
    }
    open("fault");
    pocket_frame(0, pixels, pcm);
    unsigned pc, opcode;
    assert(pocket_fault(&pc, &opcode) && pc == cartBase && opcode == 0x5abcdeff);
    assert(!std::strcmp(pocket_fault_detail(nullptr, nullptr), "unsupported opcode"));
    Bytes slot(retro_serialize_size());
    assert(!retro_serialize(slot.data(), slot.size()));
    pocket_close();
    assert(!pocket_fault(nullptr, nullptr) && !pocket_is_leapster());
}

void session(const string &base, bool second, bool create) {
    const string driver = second ? "leapster2" : "leapster";
    const string dir = base + driver;
    const string slot = dir + "/slot.pocketstate";
    const string expected = dir + "/next.bin";
    const string old = dir + "/slot.gamekingstate";
    if (create) {
        assert(fs::create_directory(dir));
        write(old, "kept", 4);
    }
    open(driver, dir.c_str());
    const auto size = retro_serialize_size();
    assert(size == (second ? 17004464u : 2324400u));
    frame(0x310, 0x509f);
    assert(pixels[16] == (create ? 0xff000000 : 0xff000055));
    if (!second) assert(pixels[17] == pixels[16]);
    assert(*std::max_element(std::begin(pcm), std::end(pcm)) == 2016);
    if (create) {
        frame(0x310, 0x509f);
        assert(pixels[75 * panel + 75] == 0xff0000ff && pixels[4] == 0xffffffaa);
        auto saved = snapshot();
        Word header[7];
        std::memcpy(header, saved.data(), sizeof(header));
        assert(header[0] == 0x544b4350 && header[1] == 1 && header[2] == 13);
        assert(header[3] == (second ? 0x4c76f9f8 : 0xb5bf6bdc) && header[4] == 0x9000);
        assert(header[5] == (second ? 0xfaacc824 : 0x970bd042));
        assert(header[6] == crc32(0, saved.data() + sizeof(header), size - sizeof(header)));
        write(slot, saved.data(), size);
        assert(!retro_unserialize(saved.data(), size - 1));
        for (size_t i : {size_t(8), size_t(12), size_t(20), size_t(24), size - 1}) {
            saved[i] ^= 1;
            assert(!retro_unserialize(saved.data(), size));
            saved[i] ^= 1;
        }
        assert(snapshot() == saved);
    } else {
        auto saved = read(slot, size);
        assert(retro_unserialize(saved.data(), size) && snapshot() == saved);
    }
    frame(0x3fff, 0x9f00);
    assert(pixels[4] == 0xff000000);
    const auto video = crc32(0, reinterpret_cast<const Byte *>(pixels), sizeof(pixels));
    const auto sound = crc32(0, reinterpret_cast<const Byte *>(pcm), sizeof(pcm));
    assert(video == (second ? 0x510272f2 : 0xc7609c49) && sound == 0xdd1d2cce);
    auto result = snapshot();
    for (auto *buffer : {static_cast<const void *>(pixels), static_cast<const void *>(pcm)}) {
        auto p = static_cast<const Byte *>(buffer);
        result.insert(result.end(), p, p + (buffer == pixels ? sizeof(pixels) : sizeof(pcm)));
    }
    if (create) write(expected, result.data(), result.size());
    else assert(read(expected, result.size()) == result);
    assert(pocket_flush());
    pocket_close();
    assert(!pocket_uses_pen() && !pocket_is_leapster() && !retro_serialize_size());
    assert(read(old, 4) == Bytes({'k', 'e', 'p', 't'}));
    if (!second) {
        open("other");
        auto saved = read(slot, size);
        assert(!retro_unserialize(saved.data(), size));
        frame(0, -1);
        assert(pixels[16] == 0xff000000 && pixels[17] == 0xff000000);
        assert(pocket_flush());
        pocket_close();
    }
    std::printf("PASS %s %s bytes=%zu video=%08lx audio=%08lx\n",
                driver.c_str(), create ? "create" : "restore", size, video, sound);
}
} // namespace

int main(int argc, char **argv) {
    assert(argc == 3);
    const bool create = !std::strcmp(argv[1], "create");
    assert(create || !std::strcmp(argv[1], "restore"));
    if (create) assert(fs::create_directory(argv[2]));
    fs::current_path(argv[2]);
    const string base = fs::current_path().string() + "/";
    if (create) generate(base);
    systemAndFault();
    for (bool second : {false, true}) session(base, second, create);
}
