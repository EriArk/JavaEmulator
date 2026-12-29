// SPDX-License-Identifier: GPL-3.0-only
// Link with program.cpp. Usage: test-program [gensimu.exe [download1.exn]]
#include "vm.h"

#include <algorithm>
#include <fstream>
#include <iostream>
#include <utility>

namespace {
using namespace exn;

void rejects(auto action, const char *description) {
    try {
        action();
    } catch (const Error &) {
        return;
    }
    throw Error(std::string("Accepted invalid ") + description);
}

void put16(Buffer &b, size_t offset, Word value) {
    b.at(offset) = Byte(value);
    b.at(offset + 1) = Byte(value >> 8);
}

void put32(Buffer &b, size_t offset, Word value) {
    put16(b, offset, value);
    put16(b, offset + 2, value >> 16);
}

constexpr Word code = 0x50;
constexpr std::string_view title = "sample.Probe";

Buffer synthetic() {
    Buffer game(code);
    put32(game, 0, 0x4558454e);
    put32(game, 4, 0x80);
    std::copy(title.begin(), title.end(), game.begin() + 0x14);
    put32(game, 0x34, 3);
    put32(game, 0x38, 0x4c);
    put32(game, 0x3c, 0x4e);
    put32(game, 0x40, 0x4e);
    put32(game, 0x44, code);
    game[0x48] = 6;
    game[0x49] = 0xff;
    game[0x4a] = 3;
    game[0x4e] = 42;

    // Class 54 extends Gamelet and implements CommandListener. Member tables
    // start immediately after the last ten-byte record of the previous one.
    Buffer b(0x98);
    put32(b, 0, 0x50564334);
    put16(b, 4, b.size());
    put16(b, 6, 0x100);
    put32(b, 8, 0x27dd);
    put32(b, 0x0c, classHash(title));
    put16(b, 0x14, 0xa1);
    put16(b, 0x18, 1);
    put16(b, 0x1c, 0x2e);
    put16(b, 0x1e, 0x32);
    put16(b, 0x20, 0x4a);
    put16(b, 0x22, 0x62);
    put16(b, 0x24, 0x70);
    put16(b, 0x26, 0x7c);
    put16(b, 0x28, 0x64);
    put16(b, 0x2a, 2);
    put16(b, 0x2c, 0x4c);
    put16(b, 0x2e, 1);
    put16(b, 0x30, 0x68);

    put16(b, 0x32, 2);
    put32(b, 0x34, memberHash("time", "J"));
    put16(b, 0x3a, 0x6e);
    put32(b, 0x40, memberHash("table", "[J"));
    put16(b, 0x44, 8);
    put16(b, 0x46, 0x16e);

    put16(b, 0x4a, 2);
    put32(b, 0x4c, memberHash("<init>", "()V"));
    put16(b, 0x50, 1);
    put16(b, 0x54, 0x88);
    put32(b, 0x58, memberHash("onInit", "()V"));
    put16(b, 0x5c, 1);
    put16(b, 0x60, 0x90);

    put16(b, 0x62, 3);
    put32(b, 0x64, 14);
    put32(b, 0x68, 12);
    put32(b, 0x6c, 54);
    put16(b, 0x70, 1);
    put32(b, 0x74, memberHash("time", "J"));
    put16(b, 0x78, 0x6e);
    put16(b, 0x7a, 0x6c);
    put16(b, 0x7c, 1);
    put32(b, 0x80, memberHash("<init>", "()V"));
    put16(b, 0x86, 0x64);
    for (Word p : {0x88, 0x90}) {
        put16(b, p + 2, 1);
        b[p + 6] = 0xb1;
    }
    game.insert(game.end(), b.begin(), b.end());
    return game;
}

void standalone() {
    require(classHash("exen.Graphics") == 0xc6ed8e2a &&
            classHash("123456789") == 0xcbf43926 &&
            memberHash("drawLine", "(IIII)V") == 0xcf20ea2f &&
            memberHash("<init>", "(Lexen/Image;)V") == 0xd5e1ef2f &&
            memberHash("PM_COPY", "S") == 0x6f994aa8, "ExEn hash mismatch");
    Buffer game = synthetic();
    for (size_t n = 0; n < 0x4b; ++n)
        rejects([&] { directory(Bytes(game).first(n)); }, "truncated directory");
    auto prefix = directory(Bytes(game).first(0x4e));
    require(prefix.size() == 2 && prefix[0].start == 0x4c && prefix[0].end == 0x4e &&
            prefix[1].tag == 0xff && prefix[1].start == prefix[1].end,
            "Wrong partial resource directory");
    require(directory(Bytes(game).first(code)).size() == 3, "Directory needs game code");
    for (Word offset : {0, 0x34, 0x38, 0x3c, 0x40, 0x44}) {
        auto bad = game;
        put32(bad, offset, none);
        rejects([&] { directory(bad); }, "directory word");
    }
    put32(game, 0x40, 0x4d);
    rejects([&] { directory(game); }, "descending resource offsets");
    put32(game, 0x38, 0x4a);
    put32(game, 0x40, 0x4e);
    rejects([&] { directory(game); }, "resource inside tags");

    Program p;
    p.classes.resize(55);
    auto &c = p.classes[54];
    game = synthetic();
    c.block.assign(game.begin() + code, game.end());
    c.parent = 14;
    c.interfaces = {12};
    p.classes[12].interfaces = {7};
    p.classes[14].fields.push_back({14, 0x34, 1});
    p.classes[14].methods.push_back({14, 0x64, 2});
    c.methods.push_back({54, 0x4c, 2});
    require(p.resolve(54, 0x64) == 14 && p.instance(54, 7) && !p.instance(14, 7) &&
            p.method(54, 2).owner == 54 && p.field(54, 1).owner == 14 &&
            p.localField(14, 0x34).hash == 1, "Class resolution failed");
    rejects([&] { p.resolve(54, 0x62); }, "class table count as reference");
    rejects([&] { p.resolve(54, 0x65); }, "unaligned class reference");
    rejects([&] { p.resolve(54, 0x70); }, "class reference beyond table");
    rejects([&] { p.localMethod(54, 0x64); }, "inherited local method");
    rejects([&] { p.localField(14, 0x36); }, "interior field offset");
    rejects([&] { p.instance(none, 14); }, "class index");
    rejects([&] { p.field(54, 3); }, "unknown field");
    rejects([&] { p.method(54, 3); }, "unknown method");
    rejects([&] { p.load(game, {}); }, "missing simulator");
    rejects([&] { p.load(game, Buffer(405504)); }, "simulator checksum");
}

void withFramework(const Buffer &system) {
    Program p;
    Buffer game = synthetic();
    auto changed = system;
    require(!changed.empty(), "Empty simulator");
    changed.back() ^= 1;
    rejects([&] { p.load(game, changed); }, "simulator change outside the framework");
    p.load(game, system);
    const auto &c = p.classes.at(54);
    require(p.title == title && p.entry == 54 && c.name == title && c.parent == 14 &&
            c.slots == 2 && c.statics == 1 && c.init == 0x4c &&
            p.resource(1).empty() && p.resource(2).size() == 2 && p.resource(2).front() == 42, "Synthetic load failed");
    require(p.localMethod(54, c.init).code == 0x88 &&
            p.method(54, memberHash("onInit", "()V")).offset == 0x58 &&
            p.method(54, memberHash("onExit", "()V")).owner == 14 &&
            p.field(54, memberHash("time", "J")).slot == 0 &&
            p.localField(54, 0x40).type == 0x16e, "Synthetic member resolution failed");
    rejects([&] { p.resource(3); }, "resource index");

    auto corrupt = [&](Word offset, Word value, const char *what) {
        auto bad = game;
        put16(bad, code + offset, value);
        rejects([&] { p.load(bad, system); }, what);
    };
    corrupt(0, 0, "class magic");
    corrupt(4, 0, "zero-length class");
    corrupt(6, 0, "class version");
    corrupt(0x0c, 0, "main class hash");
    corrupt(0x14, 0x4a1, "abstract entry");
    corrupt(0x1a, 0x4c, "class initializer");
    corrupt(0x1e, 0x4a, "overlapping tables");
    corrupt(0x20, 0xfffe, "method table offset");
    corrupt(0x28, 0x6c, "superclass cycle");
    corrupt(0x28, 0x68, "interface as superclass");
    corrupt(0x2c, 0x58, "constructor");
    corrupt(0x30, 0x64, "class as interface");
    corrupt(0x32, 0xffff, "field count");
    corrupt(0x3a, 0, "void field");
    corrupt(0x3c, 1, "long slot overrun");
    corrupt(0x48, 1, "static slot overrun");
    corrupt(0x50, 0x101, "game native method");
    corrupt(0x54, 0x94, "truncated method header");
    corrupt(0x60, 0x88, "overlapping method code");
    corrupt(0x66, 1, "unlinked class reference");
    corrupt(0x6c, 55, "missing class");
    corrupt(0x78, 0x59, "field type mismatch");
    corrupt(0x80, 0, "method reference hash");
    corrupt(0x84, 1, "method argument mismatch");
    corrupt(0x86, 0x74, "class reference outside table");
    corrupt(0x8a, 0, "missing receiver local");
    corrupt(0x94, 0x96, "truncated handler table");
    // Class 55 is a short-header interface. Check forward linkage first,
    // then change its sole base from CommandListener to itself.
    auto extended = game;
    put32(extended, code + 0x68, 55);
    Buffer iface(0x34);
    std::copy_n(game.begin() + code, 12, iface.begin());
    put16(iface, 4, iface.size());
    put32(iface, 0x0c, classHash("sample.Listener"));
    put16(iface, 0x14, 0x601);
    put16(iface, 0x1c, 0x28);
    put16(iface, 0x22, 0x2c);
    put16(iface, 0x28, 1);
    put16(iface, 0x2a, 0x30);
    put16(iface, 0x2c, 1);
    put32(iface, 0x30, 12);
    extended.insert(extended.end(), iface.begin(), iface.end());
    Program linked;
    linked.load(extended, system);
    require(linked.instance(54, 55) && linked.instance(54, 12), "Missing inherited interface");
    put32(extended, game.size() + 0x30, 55);
    rejects([&] { p.load(extended, system); }, "interface cycle");
    put32(extended, game.size() + 0x30, 12);
    put32(extended, game.size() + 0x0c, classHash(title));
    rejects([&] { p.load(extended, system); }, "duplicate class");

    game.pop_back();
    rejects([&] { p.load(game, system); }, "truncated code");
    require(p.entry == 54 && p.game.size() == code + 0x98 && p.resource(2).front() == 42,
            "Rejected load replaced previous program");
}

void cobra(const Buffer &system, Buffer game) {
    Program p;
    p.load(std::move(game), system);
    require(p.title == "CrazyCobra.GameTopLevel" && p.entry == 62 && p.classes.size() == 63 &&
            p.resources.size() == 150 && p.lookup(0x76b8bd9b) == 62 && p.lookup(0) == none &&
            p.classes[62].name == p.title, "Unexpected Crazy Cobra image");
    require(p.classes[14].name == "exen.Gamelet" && p.classes[29].name == "java.lang.Object" &&
            p.classes[14].methods.size() == 39 && p.classes[62].slots == 4 &&
            p.classes[19].slots == 1 && p.classes[14].slots == 2 &&
            p.instance(62, 12) && p.instance(62, 14) && p.instance(62, 29) &&
            !p.instance(62, 13), "Wrong framework hierarchy");
    require(p.localMethod(14, p.classes[14].clinit).hash == memberHash("<clinit>", "()V") &&
            p.method(62, memberHash("onInit", "()V")).offset == 0x784 &&
            p.method(62, memberHash("onKeyPress", "(I)V")).owner == 19 &&
            p.method(62, memberHash("onTimerTick", "()V")).owner == 19 &&
            p.method(62, memberHash("startTimer", "(I)V")).owner == 14,
            "Wrong Gamelet callbacks");
}

Buffer readFile(const char *path) {
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    auto size = input.tellg();
    require(size > 0 && size <= 16 * 1024 * 1024, "Invalid test input");
    Buffer bytes(static_cast<size_t>(size));
    input.seekg(0);
    require(bool(input.read(reinterpret_cast<char *>(bytes.data()), size)), "Test read failed");
    return bytes;
}
} // namespace

int main(int argc, char **argv) {
    try {
        require(argc <= 3, "Usage: test-program [gensimu.exe [download1.exn]]");
        standalone();
        std::cout << "Standalone ExEn tests passed\n";
        if (argc >= 2) {
            auto system = readFile(argv[1]);
            withFramework(system);
            std::cout << "Synthetic class loading and rejection tests passed\n";
            if (argc == 3) {
                cobra(system, readFile(argv[2]));
                std::cout << "Crazy Cobra class resolution passed\n";
            }
        }
        return 0;
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    }
}
