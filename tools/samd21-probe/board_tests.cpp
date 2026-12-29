// SPDX-License-Identifier: GPL-3.0-only
// Host-only white-box checks. Do not link into the Android library.
#ifdef NDEBUG
#error Enable assertions for board checks
#endif
#include <cassert>
#include <fstream>
#include <filesystem>
#include "../../engines/samd21/machine.cpp"

using namespace samd;
namespace fs = std::filesystem;

static void cpu(Machine &m) {
    assert(m.add(0x7fffffff, 1) == 0x80000000 && m.n && m.v && !m.c);
    assert(m.add(0xffffffff, 0, true) == 0 && m.z && !m.v && m.c);
    assert(m.sub(0, 1) == 0xffffffff && !m.c);
    assert(m.shift(1, 0, 32) == 0 && m.c);
    assert(m.shift(0x80000001, 1, 32) == 0 && m.c);
    assert(m.shift(0x80000001, 2, 255) == 0xffffffff && m.c);
    assert(m.shift(0x80000001, 3, 32) == 0x80000001 && m.c);
    // Exception entry with a 4-byte-aligned PSP, then a nested interrupt on MSP.
    m.control = 2;
    m.psp = sram + 0x8000;
    m.r[13] = sram + 0x7004;
    m.r[15] = origin + 0x100;
    m.r[0] = 17;
    auto psr = m.psr();
    m.enter(15, origin + 0x301);
    assert(m.r[13] == sram + 0x8000 && m.r[14] == 0xfffffffd);
    m.r[0] = 19;
    m.enter(36, origin + 0x401);
    assert(m.r[14] == 0xfffffff1 && m.r[13] == sram + 0x7fe0);
    m.r[0] = 31;
    m.branch(m.r[14]);
    assert(m.exception == 15 && m.r[0] == 19 && m.r[15] == origin + 0x300);
    m.branch(m.r[14]);
    assert(m.r[0] == 17 && m.r[13] == sram + 0x7004 && m.r[15] == origin + 0x100);
    assert(m.psr() == psr);
    auto before = m.load(sram + sizeof(m.ram) - 1, 1);
    m.store(sram + sizeof(m.ram) - 1, 0xfeed, 2);
    assert(m.load(sram + sizeof(m.ram) - 1, 1) == before);
    m.store(scs + 0x41f, 0xff, 4);
    assert(!m.load(scs + 0x41f, 1));
    m.store(0x4100483f, 255, 1);
    assert(m.selected < 12);
    m.fetch(0x12345678);
    assert(m.stopped);
}

static u8 command(Card &card, u8 cmd, u32 arg) {
    card.transfer(0x40 | cmd);
    for (int n = 24; n >= 0; n -= 8) card.transfer(arg >> n);
    card.transfer(0x95);
    return card.transfer(255);
}

static void existingCard(fs::path path) {
    auto backing = path / "sd.img";
    // A non-default size with no source directory. Never reformat or resize.
    std::ofstream(backing, std::ios::binary).put('X');
    fs::resize_file(backing, 8*1024*1024);
    Card card;
    assert(card.open((path / "absent").string(), backing.string()));
    assert(command(card, 0, 0) == 1);
    assert(command(card, 55, 0) == 1 && command(card, 41, 0x40000000) == 0);
    assert(command(card, 24, 16384) == 32);
    assert(command(card, 25, 16382) == 0);
    for (int n = 0; n < 2; ++n) {
        card.transfer(0xfc);
        for (int i = 0; i < 514; ++i) card.transfer(i + n);
        assert(card.transfer(255) == 5);
    }
    card.transfer(0xfd);
    assert(command(card, 24, 0) == 0);
    card.transfer(0xfe);
    card.transfer(99);
    card.deselect(); // A partial write cannot touch sector zero.
    assert(card.flush());
    card.close();
    assert(fs::file_size(backing) == 8*1024*1024);
    assert(std::ifstream(backing, std::ios::binary).get() == 'X');
    assert(card.open("", backing.string()));
    assert(command(card, 18, 16382) == 0);
    for (int n = 0; n < 2; ++n) {
        if (n) assert(card.transfer(255) == 255);
        assert(card.transfer(255) == 0xfe);
        for (int i = 0; i < 512; ++i) assert(card.transfer(255) == u8(i+n));
        card.transfer(255); card.transfer(255);
    }
    assert(command(card, 12, 0) == 255 && card.transfer(255) == 0);
    card.close();
    fs::remove(backing);
}

int main(int argc, char **argv) {
    assert(argc == 2 && fs::create_directory(argv[1]));
    auto m = std::make_unique<Machine>();
    cpu(*m);
    existingCard(argv[1]);
    assert(fs::remove(argv[1]));
    puts("PASS flags, shifts, nested exceptions, boundaries, existing SD, partial and multi-block writes");
}
