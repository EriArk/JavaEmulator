// SPDX-License-Identifier: GPL-3.0-only
// Crazy Cobra V2 continuation. The input card is only ever a copy source.
#include "session.h"

#include <algorithm>
#include <charconv>
#include <cstdio>
#include <fstream>
#include <zlib.h>

using namespace exn;
namespace fs = std::filesystem;

namespace {
constexpr Word period = 125;

Word crc(const auto &v) {
    return crc32(0, reinterpret_cast<const Byte *>(v.data()), v.size() * sizeof(v[0]));
}

void writeBytes(std::ofstream &out, const auto &v) {
    out.write(reinterpret_cast<const char *>(v.data()), v.size() * sizeof(v[0]));
    require(out.good(), "Cannot write ExEn evidence");
}

void play(Session &s, bool load, int count, char **commands) {
    const auto &state = s.vm.state;
    require(s.vm.program.title == "CrazyCobra.GameTopLevel" && state.width == 132 &&
            state.height == 176 && s.priorProgress == Session::PriorProgress::None,
            "Expected Crazy Cobra on a portable 132 x 176 card");
    const auto slot = s.directory / "portable/slot.exnstate";
    if (load) {
        s.checkpoint(false);
        require(s.vm.save() == readGame(slot), "Changed checkpoint on load");
    }
    std::ofstream lcd(s.directory / "lcd.argb", std::ios::binary);
    std::ofstream pcm(s.directory / "sound.pcm", std::ios::binary);
    Words frame(state.lcd.size());
    auto sample = [&](Word ms) {
        std::vector<std::int16_t> sound(ms * Melody::samplesPerMs);
        if (ms) s.advance(ms, sound);
        require(!state.done && state.period == period, "Game stopped or timer changed");
        const bool submitted = s.frame(frame);
        require(!s.frame(frame) && (ms || !load || submitted), "Unexpected LCD delivery");
        int peak = 0, nonzero = 0;
        for (int v : sound) {
            peak = std::max(peak, std::abs(v));
            if (v) ++nonzero;
        }
        std::printf("%u %u %d %08x %08x %08x %d %d %u %08x\n", state.now, ms, submitted,
                    crc(state.lcd), crc(frame), crc(sound), nonzero, peak, state.music.note,
                    crc(state.eeprom));
        writeBytes(lcd, frame);
        if (ms) writeBytes(pcm, sound);
    };
    auto until = [&](Word end) {
        require(state.now <= end && end <= 60000, "Invalid guest time");
        while (state.now < end) sample(std::min(end - state.now, period - state.timerElapsed));
    };
    // Each row logs clock, duration, submission, raw/ARGB/PCM CRCs, nonzero
    // samples, peak, current note and EEPROM payload CRC. The first row is
    // the initial poll. A mid-tick load finishes the existing timer interval.
    sample(0);
    for (int i = 0; i < count; ++i) {
        const std::string_view arg(commands[i]);
        if (arg == "save") {
            s.checkpoint(true);
            require(s.vm.save() == readGame(slot), "Checkpoint differs from live VM");
            continue;
        }
        // Absolute zero-based tick, optionally followed by a keypad press
        // (three ticks), a sub-tick offset in milliseconds or a raw LCD
        // CRC32. Check the selector before pressing 5 on an older EEPROM.
        const char *end = arg.data() + arg.size();
        Word tick = 0;
        const auto [sep, error] = std::from_chars(arg.data(), end, tick);
        require(error == std::errc{} && tick <= 480, "Expected an absolute tick");
        Word offset = 0;
        if (sep != end && *sep == '+') {
            const auto [tail, err] = std::from_chars(sep + 1, end, offset);
            require(err == std::errc{} && tail == end && offset < period, "Invalid sub-tick");
        }
        until(tick * period + offset);
        if (sep == end || *sep == '+') continue;
        if (*sep == '=') {
            Word expected = 0;
            const auto [tail, err] = std::from_chars(sep + 1, end, expected, 16);
            require(err == std::errc{} && tail == end, "Invalid LCD CRC32");
            if (crc(state.lcd) != expected) {
                std::fprintf(stderr, "At %u ms expected %08x, got %08x\n",
                             state.now, expected, crc(state.lcd));
                throw Error("Unexpected Crazy Cobra screen");
            }
            continue;
        }
        constexpr std::string_view keys = "5*CV2846";
        require(end - sep == 2 && *sep == ':' && keys.find(sep[1]) != keys.npos, "Invalid key");
        const int button = int(keys.find(sep[1]));
        s.button(button, true);
        until((tick + 3) * period);
        s.button(button, false);
    }
    const auto end = s.vm.save();
    std::ofstream final(s.directory / "final.exp2", std::ios::binary);
    writeBytes(final, end);
    lcd.close();
    pcm.close();
    final.close();
    require(lcd && pcm && final, "Failed to finish ExEn evidence");
    s.stop();
}
} // namespace

int main(int argc, char **argv) try {
    require(argc >= 7, "Usage: level cold|load game system input-portable new-directory steps...");
    const bool load = std::string_view(argv[1]) == "load";
    require(load || std::string_view(argv[1]) == "cold", "Unknown start mode");
    const Path source(argv[4]), root(argv[5]), card = root / "portable";
    require(fs::create_directory(root) && fs::create_directory(card), "Need a fresh directory");
    fs::copy_file(source / "eeprom.bin", card / "eeprom.bin");
    if (load) fs::copy_file(source / "slot.exnstate", card / "slot.exnstate");
    Session session(argv[2], root, argv[3]);
    play(session, load, argc - 6, argv + 6);
} catch (const std::exception &e) {
    std::fprintf(stderr, "%s\n", e.what());
    return 1;
} catch (const exn::Thrown &e) {
    std::fprintf(stderr, "Unhandled guest exception %u\n", e.object);
    return 1;
}
