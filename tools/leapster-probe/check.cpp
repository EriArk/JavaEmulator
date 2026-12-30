// SPDX-License-Identifier: GPL-3.0-only
#include "program.h"
#include <cstdio>
#include <cstring>
#include <limits>
#include <unistd.h>
#include <zlib.h>

using namespace diagnostic;
using namespace pocket;
using Model = LeapsterModel;
using Bytes = std::vector<Byte>;
using std::string;

void componentTests();

namespace {
Word digest(const void *data, size_t length) {
    return Word(crc32(0, static_cast<const Byte *>(data), length));
}
Word digest(const Bytes &b) { return digest(b.data(), b.size()); }

void create(const string &path, const Bytes &bytes) {
    FILE *f = std::fopen(path.c_str(), "wbx");
    assert(f && std::fwrite(bytes.data(), 1, bytes.size(), f) == bytes.size() && !std::fclose(f));
}
Bytes readFile(const string &path, size_t bytes) {
    FILE *f = std::fopen(path.c_str(), "rb");
    Bytes out(bytes);
    assert(f && std::fread(out.data(), 1, bytes, f) == bytes && std::fgetc(f) == EOF && !std::fclose(f));
    return out;
}
Word color(unsigned b) {
    return 0xff000000u | (((b >> 5) * 255 + 3) / 7 << 16) |
           ((((b >> 2) & 7) * 255 + 3) / 7 << 8) | ((b & 3) * 85);
}

struct Output {
    Word pixels[panel * panel];
    int16_t sound[2 * samples];
    void play(const Board &b, unsigned buttons, int touch) {
        leapster_pen(touch);
        b.frame(buttons, pixels, sound);
        auto status = leapster_status();
        if (status.fault != LeapsterFault::None)
            std::fprintf(stderr, "Fault %u PC=%08x op=%08x\n", Word(status.fault), status.pc, status.opcode);
        assert(status.fault == LeapsterFault::None);
        for (unsigned i = 0; i < 2 * samples; i += 2) assert(sound[i] == sound[i + 1]);
    }
    void checkButtons(unsigned held, bool second) const {
        Word raw = 0xffffffff;
        constexpr unsigned map[]{13, 15, 29, 26, 31, 8, 9, 7, 14, 28, 16, 17, 24, 25};
        for (unsigned i = 0; i < 14; ++i) if (held & (1u << i)) raw &= ~(1u << map[i]);
        if (second) assert(raw & (1u << 18));
        for (unsigned i = 0; i < 4; ++i) assert(pixels[i] == color(Byte(raw >> (i * 8))));
    }
    Word video() const { return digest(pixels, sizeof(pixels)); }
    Word audio() const { return digest(sound, sizeof(sound)); }
};

Bytes capture(const Board &b) {
    Bytes data(b.bytes);
    b.save(data.data());
    return data;
}

void makeFiles() {
    Bytes code(2 * MiB), cart(0x9000);
    boot(code);
    create("first.bin", code);
    code.resize(8 * MiB);
    create("second.bin", code);
    cartridge(cart, false);
    create("game.bin", cart);
    cart.back() = 1;
    create("other.bin", cart);
    cart.assign(cart.size(), 0);
    cartridge(cart, true);
    create("two.leapster", cart);
    create("odd.bin", {5, 6, 7});
}

void testSystem() {
    LeapsterMedia id{};
    for (const char *bootFile : {"odd.bin", "absent.bin", ".", ""})
        assert(!leapster(bootFile, "", Model::Original, nullptr, nullptr, id).frame);
    for (const char *game : {"odd.bin", "absent.bin", "."})
        assert(!leapster("first.bin", game, Model::Original, nullptr, nullptr, id).frame);
    assert(!leapster("first.bin", "", Model::Second, nullptr, nullptr, id).frame);
    assert(!leapster("first.bin", "", Model::Original, "first.bin", nullptr, id).frame);
    for (Model model : {Model::Original, Model::Second, Model::Connected}) {
        Board b = leapster("second.bin", "", model, nullptr, nullptr, id);
        assert(b.frame && id.model == model && !id.cartBytes);
        Output out;
        out.play(b, 0, -1);
        assert(out.pixels[0] == 0xffffffff && out.pixels[1] == 0xff0000ff);
        assert(out.pixels[2] == 0xffff0000 && out.pixels[3] == 0xff00ff00);
        assert(leapster_status().sleeping);
        for (int v : out.sound) assert(!v);
        leapster_close();
    }
}

void inputs(const Board &b, bool second) {
    Output out;
    constexpr unsigned held = 0x310; // Up, A and Hint
    out.play(b, held, 0x509f);
    assert(out.pixels[16] == color(0) && (second || out.pixels[17] == color(0)));
    assert(out.pixels[159 * 160 + 159] == color(252));
    assert(out.pixels[8] == color(2));
    assert(out.pixels[78 * panel + 75] == color(3));
    out.checkButtons(held, second);
    auto top = *std::max_element(std::begin(out.sound), std::end(out.sound));
    assert(top == 2016 && *std::min_element(std::begin(out.sound), std::end(out.sound)) == -2016);
    out.play(b, held, 0x509f);
    assert(out.pixels[75 * panel + 75] == color(3));
    assert(out.pixels[78 * panel + 75] == color(0));
    assert(out.pixels[4] == color(254));
    if (!second) assert(out.pixels[5] == color((80 * 2032 / 159) >> 3));
    assert(leapster_status().interrupts >= 8 && leapster_status().sleeping);
    assert(leapster_flush());
}

Word continuation(const Board &b, bool second, const char *name) {
    Output out;
    out.play(b, 0x3fff, 0x9f00);
    out.checkButtons(0x3fff, second);
    assert(out.pixels[4] == color(0));
    if (!second) assert(out.pixels[5] == color(254));
    Word a = out.video(), audio = out.audio();
    out.play(b, 0, 0x9fa0); // out-of-range coordinates release the pen
    out.checkButtons(0, second);
    assert(out.pixels[75 * panel + 75] == color(255));
    assert(out.pixels[4] == color(second ? 255 : (991 >> 3)));
    auto status = leapster_status();
    assert(status.frames == 4 && status.sleeping);
    Word end = digest(capture(b));
    Word result[]{a, audio, out.video(), out.audio(), end};
    std::printf("%s  frames=%llu instructions=%llu IRQ=%u video=%08x/%08x audio=%08x/%08x state=%08x bytes=%zu\n",
                name, (unsigned long long)status.frames, (unsigned long long)status.instructions,
                status.interrupts, a, out.video(), audio, out.audio(), end, b.bytes);
    return digest(result, sizeof(result));
}

void session(bool second, bool cold) {
    Model model = second ? Model::Cip3 : Model::Original;
    const char *firmware = second ? "second.bin" : "first.bin";
    const char *game = second ? "two.leapster" : "game.bin";
    string name = second ? "CIP3" : "Original";
    LeapsterMedia id{};
    Board b = leapster(firmware, game, model, ".", ".", id);
    assert(b.frame && b.width == 160 && b.height == 160 && id.cartBytes == 0x9000);
    assert(!leapster(firmware, game, model, ".", ".", id).frame);
    if (!cold) {
        inputs(b, second);
        auto state = capture(b);
        create(name + ".state", state);
        state.back() ^= 1;
        assert(!b.load(state.data()));
        state.back() ^= 1;
        assert(capture(b) == state);
        Word result = continuation(b, second, name.c_str());
        Bytes expected(sizeof(result));
        std::memcpy(expected.data(), &result, sizeof(result));
        create(name + ".expected", expected);
        leapster_close();
        if (!second) {
            b = leapster(firmware, "other.bin", model, ".", ".", id);
            assert(b.frame && b.bytes == state.size() && !b.load(state.data()));
            Output out;
            out.play(b, 0, -1);
            assert(out.pixels[16] == color(0) && out.pixels[17] == color(1));
            leapster_close();
        }
    } else {
        Output out;
        out.play(b, 0, -1);
        assert(out.pixels[16] == color(1) && (second || out.pixels[17] == color(1)));
        auto state = readFile(name + ".state", b.bytes);
        assert(b.load(state.data()));
        Word expected;
        auto bytes = readFile(name + ".expected", sizeof(expected));
        std::memcpy(&expected, bytes.data(), sizeof(expected));
        assert(continuation(b, second, name.c_str()) == expected);
        assert(leapster_flush());
        leapster_close();
    }
    assert(leapster_flush());
}

void dma(bool second, bool cold) {
    const string name = second ? "dma-second" : "dma-original";
    const string system = name + ".bin", game = name + ".leapster";
    constexpr unsigned stripe = 32 * panel + 36;
    if (!cold) {
        Bytes code((second ? 8 : 2) * MiB), cart(0x9000);
        boot(code);
        cartridge(cart, second);
        // Extend the cursor timer handler. A slides an eight-pixel strip
        // over a RAM mirror boundary. B selects the end of the RAM window.
        const Word mirror = ramBase + (second ? 16 : 2) * MiB;
        Program p{code, 26 * 8};
        p.jump(resetVector + 0x300);
        p.pos = 0x300;
        p.mov(1, 0xe0e0e0e0);
        p.store(1, mirror - 8);
        p.mov(1, 0x1c1c1c1c);
        p.store(1, mirror - 4);
        p.read(2, ioBase + 0x4c);
        p.store(2, ramBase);
        p.read(1, mirror);
        p.store(1, videoBase + stripe + 8); // CPU reference just after the strip
        p.mov(0, mirror - 8);
        p.word(0x22518380); // BTST r2,14 (A)
        p.word(0x20ca0f81); p.word(mirror - 4); // MOV.EQ r0,limm
        p.word(0x22518340); // BTST r2,13 (B)
        p.word(0x20ca0f81); p.word(0x3ffffffc);
        p.store(0, ioBase + 0x8804);
        p.io(0x8808, 2);
        p.io(0x880c, 1);
        p.io(0x8810, stripe);
        p.io(0x8800, 0x1b);
        p.jump(cartBase + 0x400);
        create(system, code);
        create(game, cart);
    }
    LeapsterMedia id{};
    Model model = second ? Model::Second : Model::Original;
    Board b = leapster(system.c_str(), game.c_str(), model, nullptr, nullptr, id);
    assert(b.frame && id.model == model);
    Output out;
    auto check = [&](unsigned held) {
        out.play(b, held, -1);
        out.checkButtons(held, second);
        for (unsigned i = 0; i < 4; ++i) {
            assert(out.pixels[stripe + i] == color(held ? 0x1c : 0xe0));
            assert(out.pixels[stripe + 4 + i] == (held ? out.pixels[i] : color(0x1c)));
            assert(out.pixels[stripe + 8 + i] == out.pixels[i]);
        }
        assert(*std::max_element(std::begin(out.sound), std::end(out.sound)) == 2016);
    };
    if (cold) {
        auto state = readFile(name + ".state", b.bytes);
        assert(b.load(state.data()) && capture(b) == state);
    } else {
        check(0);
        create(name + ".state", capture(b));
    }
    check(0x110); // Up + A
    assert(out.pixels[77 * panel + 75] == color(3) && out.pixels[80 * panel + 75] == color(0));
    Word pressed = out.video(), audio = out.audio();
    check(0);
    assert(out.pixels[77 * panel + 75] == color(255) && leapster_status().frames == 3);
    Word released = out.video(), releasedAudio = out.audio();
    b.frame(1, out.pixels, out.sound);
    assert(leapster_status().fault == LeapsterFault::Transfer && leapster_status().frames == 3);
    for (unsigned i = 0; i < 8; ++i)
        assert(out.pixels[stripe + i] == color(i < 4 ? 0xe0 : 0x1c));
    std::printf("%s bytes=%zu pressed=%08x/%08x released=%08x/%08x\n",
                name.c_str(), b.bytes, pressed, audio, released, releasedAudio);
    leapster_close();
}
} // namespace

int main(int argc, char **argv) {
    assert(argc == 2 || argc == 3);
    bool cold = !std::strcmp(argv[1], "replay");
    assert(cold || !std::strcmp(argv[1], "create"));
    if (argc == 3) {
        bool second = !std::strcmp(argv[2], "dma-second");
        assert(second || !std::strcmp(argv[2], "dma-original"));
        dma(second, cold);
        return 0;
    }
    if (!cold) {
        componentTests();
        makeFiles();
        testSystem();
    }
    session(false, cold);
    session(true, cold);
    dma(false, cold);
    dma(true, cold);
    std::puts(cold ? "Cold replay and persistent storage passed" : "Board checks passed");
}
