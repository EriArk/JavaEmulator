// SPDX-License-Identifier: GPL-3.0-only
// Two generated games share an EXN id and one external, read-only V2 framework.
#include "session.h"
#include "synthetic.h"

#include <csignal>
#include <fstream>
#include <iostream>
#include <sys/resource.h>

namespace {
using namespace exn;
namespace fs = std::filesystem;

void rejects(auto test) {
    try { test(); } catch (const Error &) { return; }
    throw Error("Invalid ExEn storage operation succeeded");
}

void write(const Path &file, Bytes bytes) {
    std::ofstream out(file, std::ios::binary);
    out.write(reinterpret_cast<const char *>(bytes.data()), bytes.size());
    out.close();
    require(bool(out), "Could not write test input");
}

void set(Session &s, Word value) {
    auto ref = s.vm.array(0x90, 1);
    s.vm.arrayObject(ref).slots[0] = value;
    s.vm.native(79, std::array{s.vm.state.gamelet, ref});
    s.flush();
}

Word read(Session &s) {
    const Word ref = s.vm.array(0x90, 1);
    s.vm.native(80, std::array{s.vm.state.gamelet, ref});
    return s.vm.arrayObject(ref).slots[0];
}

void limitWrites(auto test) {
    // The soft limit affects this test process only. Force a short first
    // write followed by EFBIG while the previous slot still exists.
    rlimit prior{};
    require(!getrlimit(RLIMIT_FSIZE, &prior), "Cannot inspect file size limit");
    auto limited = prior;
    limited.rlim_cur = 127;
    const auto old = std::signal(SIGXFSZ, SIG_IGN);
    require(old != SIG_ERR && !setrlimit(RLIMIT_FSIZE, &limited), "Cannot limit test writes");
    test();
    require(!setrlimit(RLIMIT_FSIZE, &prior), "Cannot restore test write limit");
    std::signal(SIGXFSZ, old);
}

void test(const Path &root, const Path &simulator) {
    const auto system = root / "system", a = root / "card-a", b = root / "card-b";
    require(fs::create_directory(root), "Use a new scratch directory");
    fs::create_directory(system);
    fs::create_directory(a);
    fs::create_directory(b);
    fs::create_symlink(fs::absolute(simulator), system / "gensimu.exe");
    const auto gameA = a / "game.exn", gameB = b / "game.exn";
    auto generated = fixture::synthetic();
    write(gameA, generated);
    generated[0x4e] ^= 1; // a different edition with the same title and ID
    write(gameB, generated);
    const Buffer original{9, 8, 7};
    write(a / "slot.exnstate", original);
    write(a / "eeprom.dat", original);
    const auto slot = a / "portable/slot.exnstate", eeprom = a / "portable/eeprom.bin";
    Session first(gameA, a, system);
    using Progress = Session::PriorProgress;
    require(first.priorProgress == Progress::Separate && read(first) == 0,
            "Truncated earlier file was treated as a valid seed");
    set(first, 42);
    first.speed(75);
    std::array<std::int16_t, Melody::samplesPerMs> one{};
    first.advance(1, one);
    first.checkpoint(true);
    const auto saved = readGame(slot), prior = readGame(eeprom);
    require(prior.size() == 2064, "EEPROM size");

    // A pre-existing card has only a plain per-game image and the old VM's slot.
    const auto old = root / "earlier";
    fs::create_directory(old);
    write(old / "slot.exnstate", original);
    Buffer plain(prior.begin() + 12, prior.end() - 4);
    write(old / "eeprom.dat", plain);
    limitWrites([&] { rejects([&] { Session interrupted(gameA, old, system); }); });
    require(!fs::exists(old / "portable/eeprom.bin") && readGame(old / "eeprom.dat") == plain,
            "Failed first import replaced earlier progress");
    {
        Session copied(gameA, old, system);
        require(copied.priorProgress == Progress::Copied && read(copied) == 42,
                "Skipped the matching per-card image");
        require(readGame(old / "portable/eeprom.bin") == prior, "Copied wrong record");
        rejects([&] { copied.checkpoint(false); });
        set(copied, 53);
        copied.stop();
    }
    {
        Session next(gameA, old, system);
        require(next.priorProgress == Progress::None && read(next) == 53,
                "A subsequent launch imported the same image again");
        next.stop();
    }
    require(readGame(old / "eeprom.dat") == plain && readGame(old / "slot.exnstate") == original
            && !fs::exists(old / "portable/slot.exnstate"), "Earlier progress changed");
    const auto wrong = root / "different";
    fs::create_directory(wrong);
    plain[0x224 + 12] ^= 1; // Different application ID in the only record.
    write(wrong / "eeprom.dat", plain);
    {
        Session skipped(gameA, wrong, system);
        require(skipped.priorProgress == Progress::Separate && !read(skipped),
                "Accepted a different game's data");
        skipped.stop();
    }
    const auto link = root / "linked";
    fs::create_directory(link);
    fs::create_symlink(fs::absolute(old / "eeprom.dat"), link / "eeprom.dat");
    {
        Session skipped(gameA, link, system);
        require(skipped.priorProgress == Progress::Separate && !read(skipped),
                "Followed a link outside this card");
        skipped.stop();
    }
    std::cout << "Plain matching image copied once, earlier state retained, bad files skipped, retry passed\n";
    first.advance(1, one);
    require(first.vm.state.now == 1, "Lost speed fraction");
    set(first, 51);
    const auto current = readGame(eeprom), live = first.vm.save();
    limitWrites([&] {
        rejects([&] { first.checkpoint(true); });
        rejects([&] { first.checkpoint(false); }); // restored EEPROM fails to commit
    });
    require(readGame(slot) == saved && readGame(eeprom) == current && first.vm.save() == live,
            "Short write changed durable or active state");
    require(std::distance(fs::directory_iterator(a / "portable"), fs::directory_iterator{}) == 2,
            "Leaked a temporary save");
    first.checkpoint(false);
    first.advance(1, one);
    require(first.vm.state.now == 1 && read(first) == 42 && readGame(eeprom) == prior,
            "Snapshot restore lost EEPROM or clock fraction");

    auto invalid = saved;
    invalid[25] ^= 1;
    write(slot, invalid);
    const auto before = first.vm.save();
    rejects([&] { first.checkpoint(false); });
    write(slot, Bytes(saved).first(1024));
    rejects([&] { first.checkpoint(false); });
    require(first.vm.save() == before && readGame(eeprom) == prior, "Bad slot changed play");
    write(slot, saved);
    first.stop();

    Session other(gameB, b, system);
    set(other, 7);
    write(b / "portable/slot.exnstate", saved);
    rejects([&] { other.checkpoint(false); });
    require(read(other) == 7, "Foreign checkpoint changed EEPROM");
    other.stop();
    rejects([&] { Session wrong(gameB, a, system); });
    require(readGame(eeprom) == prior, "Foreign game overwrote EEPROM");

    write(eeprom, Bytes(prior).first(2063));
    rejects([&] { Session shortFile(gameA, a, system); });
    require(fs::file_size(eeprom) == 2063, "Replaced truncated EEPROM with defaults");
    auto flipped = prior;
    flipped[100] ^= 2;
    write(eeprom, flipped);
    rejects([&] { Session damaged(gameA, a, system); });
    require(readGame(eeprom) == flipped, "Overwrote damaged EEPROM");
    write(eeprom, prior);
    write(system / "eeprom.dat", Buffer(44, 0)); // only a new card consults this seed
    fs::create_directory(root / "empty");
    rejects([&] { Session badSeed(gameB, root / "empty", system); });
    std::ofstream(a / "display.ini") << "[Manuf.003]\r\nEXEN_DISPLAY_WIDTH=128\r\nEXEN_DISPLAY_HEIGHT=128\r\n";
    Session square(gameA, a, system);
    require(square.vm.state.lcd.size() == 128 * 128 && read(square) == 42, "New LCD lost EEPROM");
    rejects([&] { square.checkpoint(false); });
    require(readGame(slot) == saved, "Wrong display overwrote slot");
    square.stop();
    require(readGame(a / "slot.exnstate") == original && readGame(a / "eeprom.dat") == original,
            "Legacy files changed");
    std::cout << "Two generated game editions, LCD, isolation, short writes and file rejection passed\n";
}
} // namespace

int main(int argc, char **argv) {
    try {
        require(argc == 3, "Usage: test-storage new-scratch-directory gensimu.exe");
        test(argv[1], argv[2]);
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    }
}
