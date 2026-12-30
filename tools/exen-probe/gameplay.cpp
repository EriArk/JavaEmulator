// SPDX-License-Identifier: GPL-3.0-only
// Each command runs in its own process. The caller supplies a disposable save directory.
#include "session.h"

#include <algorithm>
#include <cstdlib>
#include <fstream>
#include <iostream>
#include <zlib.h>

namespace {
using namespace exn;
using Sound = std::vector<std::int16_t>;
struct Input { int step, button; };
// ExenActivity button IDs, three 125 ms game ticks per press.
constexpr Input route[] = {
    {10, 0}, {34, 0}, {50, 0}, {64, 0}, // 5 through Play and level selection
    {72, 4}, {84, 7}, {92, 5}, {96, 6}, {110, 4}, {120, 6},
    {126, 5}, {142, 7}, {164, 4},        // eight pickups
    {225, 2}                             // No, save in the game
};
constexpr int split = 87;
constexpr Word partial = 37;

Word digest(const auto &v, Word previous = 0) {
    return crc32(previous, reinterpret_cast<const Byte *>(v.data()), v.size() * sizeof(v[0]));
}

struct Run {
    Session &s;
    Words frame;
    Word lcd = 0, pcm = 0, frames = 0, audible = 0;
    int peak = 0;
    explicit Run(Session &session) : s(session), frame(session.vm.state.lcd.size()) {}
    void step(int tick, Word ms = 125) {
        Sound sound(ms * Melody::samplesPerMs);
        s.advance(ms, sound);
        require(!s.vm.state.done && s.vm.state.period == 125, "ExEn stopped or timer changed");
        for (auto sample : sound) {
            if (sample) ++audible;
            peak = std::max(peak, std::abs(sample));
        }
        pcm = digest(sound, pcm);
        if (s.frame(frame)) ++frames;
        require(!s.frame(frame), "Duplicate ExEn LCD submission");
        lcd = digest(frame, lcd);
        const auto crc = digest(s.vm.state.lcd);
        if (std::getenv("EXEN_TRACE")) {
            std::cerr << tick << " " << std::hex << crc << std::dec << '\n';
            if (std::getenv("EXEN_CAPTURE")) {
                std::ofstream out(s.directory / ("frame" + std::to_string(tick) + ".rgb"), std::ios::binary);
                for (const Word p : s.vm.state.lcd) out.write(reinterpret_cast<const char *>(&p), 3);
            }
        }
    }
    void drive(int begin, int end) {
        for (int tick = begin; tick < end; ++tick) {
            for (const auto &action : route) {
                if (tick == action.step) s.button(action.button, true);
                if (tick == action.step + 3) s.button(action.button, false);
            }
            step(tick);
            switch (tick) {
            case 35: expect(0x2c4893f4); break; // Choose level 001
            case 72: expect(0xd4ba6e12); break; // turned upwards
            case 86: expect(0x4d6867b9); break; // first pickup
            case 178: expect(0x28ba4a76); break; // last pickup
            case 217: expect(0x71696172); break; // end-of-level choice
            case 225: expect(0x5a49de21); break; // game confirms save
            }
        }
    }
    void expect(Word checksum) {
        if (digest(s.vm.state.lcd) != checksum) {
            std::cerr << "Unexpected LCD at " << s.vm.state.now << " ms: " << std::hex
                      << digest(s.vm.state.lcd) << std::dec << '\n';
            throw Error("Unexpected Crazy Cobra screen");
        }
    }
    void report() const {
        const auto snapshot = s.vm.save();
        std::cout << "LCD " << std::hex << lcd << ", PCM " << pcm << ", state "
                  << u32(snapshot, snapshot.size() - 4)
                  << std::dec << ", " << frames << " submissions, " << audible
                  << " nonzero samples, peak " << peak << ", " << s.vm.state.now << " ms\n";
    }
};

void instructions(Session &s) {
    const auto &state = s.vm.state;
    require(state.width == 128 && (state.height == 128 || state.height == 141),
            "Unexpected ExEn instruction screen size");
    Run play(s);
    int tick = 0;
    auto wait = [&](int count) {
        while (count-- > 0) play.step(tick++);
    };
    auto press = [&](int button, int held, int released) {
        s.button(button, true);
        wait(held);
        s.button(button, false);
        wait(released);
    };
    wait(10);
    press(0, 3, 21); // title to Play
    press(5, 1, 2); // Scores
    press(5, 1, 2); // Instructions
    press(0, 1, 3);
    press(5, 1, 3); // Game
    press(5, 1, 3); // Special pills
    press(0, 1, 3);

    // V2 GameletEnhanced.m_displayable and DialogBox scroll fields.
    const Word dialog = s.vm.slot(state.gamelet, 19, 0);
    const Word last = state.height == 141 ? 12 : 14;
    require(s.vm.slot(dialog, 17, 4) == last, "Unexpected Crazy Cobra scroll range");
    for (Word i = 0; i < last; ++i) press(5, 1, 2);
    const Word y = state.height == 141 ? 130 : 110;
    auto line = [&](Word top) { return digest(Args(play.frame).subspan(top * 128, 8 * 128)); };
    require(s.vm.slot(dialog, 17, 3) == last && line(y - 10) == 0x51e08a54,
            "Did not reach the final Crazy Cobra instruction");
    // Same font, width and words as the square LCD, two rows lower on the tall LCD.
    std::cout << "ExEn 128 x " << state.height << " scroll " << last << " final row "
              << std::hex << line(y) << std::dec << '\n';
    require(line(y) == 0xb8d40dae, "Missing last line of Special pills");
    press(4, 1, 2);
    require(s.vm.slot(dialog, 17, 3) == last - 1 && line(y) != 0xb8d40dae,
            "Last line remained after scrolling up");
    press(5, 1, 2);
    require(s.vm.slot(dialog, 17, 3) == last && line(y) == 0xb8d40dae,
            "Last line missing after scrolling back");
}

// Use a copy of the first pickup slot. The next process gets only the
// resulting EEP1 file, so it cannot recover the score from a VM snapshot.
void outcome(Session &s, bool cold) {
    Run play(s);
    const auto &state = s.vm.state;
    const auto card = s.directory / "portable";
    auto wait = [&](int ticks) {
        while (ticks-- > 0) play.step(state.now / 125);
    };
    auto press = [&](int button, int held, int released) {
        s.button(button, true);
        wait(held);
        s.button(button, false);
        wait(released);
    };
    auto checkScore = [&] {
        const auto stored = readGame(card / "eeprom.bin");
        require(state.eeprom.at(state.context + 3) == 5 && stored.size() == 2064 &&
                std::equal(state.eeprom.begin(), state.eeprom.end(), stored.begin() + 12),
                "Missing Crazy Cobra score in the card EEPROM");
    };
    if (cold) {
        require(!std::filesystem::exists(card / "slot.exnstate") && !state.now,
                "Expected a fresh ExEn launch without a slot");
        checkScore();
        wait(10);
        press(0, 3, 21); // Play
        press(5, 1, 2);  // Scores
        press(0, 1, 4);  // My scores
        press(0, 1, 4);
        const Word dialog = s.vm.slot(state.gamelet, 19, 0);
        const auto &title = s.vm.object(s.vm.slot(dialog, 17, 0)).text;
        const auto &table = s.vm.object(s.vm.slot(dialog, 17, 1)).text;
        require(title == "My scores" && table.starts_with("\n1\nScore      5\nLevel      0\n"),
                "Unexpected Crazy Cobra first score");
        play.expect(0xfbdbbf9e);
        checkScore();
        std::cout << "Cold My scores: first score 5, level 0\n";
    } else {
        s.checkpoint(false);
        require(state.now == 10912 && s.frame(play.frame) && !s.frame(play.frame),
                "Expected the first pickup checkpoint");
        play.expect(0x4d6867b9);
        auto expected = state.eeprom;
        require(!expected.at(state.context + 3), "Expected an empty first score");
        s.button(2, true); // Clear opens Quit? with No selected.
        play.step(split, 125 - partial);
        s.button(2, false);
        wait(8);
        play.expect(0x3a7d2dd2);
        press(6, 1, 2); // 4 selects Yes
        play.expect(0x4588dd57);
        press(0, 1, 1); // 5 confirms
        play.expect(0x2a238ac9);
        wait(12);
        require(state.eeprom == expected && state.music.note,
                "Expected a melody and the old score before dismissing the result");
        press(0, 1, 1);
        expected[state.context + 3] = 5;
        require(state.eeprom == expected, "Unexpected Crazy Cobra result write");
        checkScore();
        wait(14);
        play.expect(0x6537c559); // New game
        press(0, 3, 11);
        play.expect(0x2c4893f4); // Choose level 001
        press(0, 3, 7);
        press(4, 1, 3); // 2 during the banner
        play.expect(0x1b119878);
        checkScore();
        std::cout << "Quit confirmed, score 5 retained in a new game on level 001\n";
    }
    play.report();
}

void run(Session &s, std::string_view mode) {
    require(s.vm.program.title == "CrazyCobra.GameTopLevel", "Unexpected game");
    if (mode == "instructions") return instructions(s);
    if (mode == "display" || mode == "continue") {
        Run load(s);
        const bool cold = mode == "continue";
        for (int i = 0; i < (cold ? 84 : 77); ++i) {
            for (int start : {10, 34, 50, 64}) {
                if (i == start) s.button(0, true);
                if (i == start + 3) s.button(0, false);
            }
            load.step(i);
            if (cold) {
                if (i == 35) load.expect(0x492a3518); // Level 002, no checkpoint load
                if (i == 62) load.expect(0xb2c65bef); // new maze and Level 002 banner
                if (i == 74) load.expect(0x7c5b7ad1); // moving on the new field
            }
        }
        if (!cold) {
            const Word w = s.vm.state.width, h = s.vm.state.height;
            if (w == 128 && h == 128) load.expect(0x18225152);
            else if (w == 101 && h == 80) load.expect(0xe6aee280);
            else if (w == 128 && h == 160) load.expect(0x0d08d927);
            else throw Error("Unexpected ExEn screen profile");
            std::cout << "ExEn " << w << " x " << h << " playfield passed\n";
            return;
        }
        load.report();
        return;
    }
    require(s.vm.state.width == 132 && s.vm.state.height == 176, "Unexpected display");
    if (mode == "outcome" || mode == "scores") return outcome(s, mode == "scores");
    Run resume(s);
    if (mode == "record") {
        Run play(s);
        play.drive(0, split);
        play.step(split, partial);
        require(play.peak && s.vm.state.music.note && s.vm.state.timerElapsed == partial,
                "No active pickup melody at checkpoint");
        s.pause(true);
        s.checkpoint(true);
        const auto unchanged = s.vm.save();
        Sound paused(16 * Melody::samplesPerMs, 1);
        s.advance(16, paused);
        s.button(0, true);
        require(unchanged == s.vm.save() && !s.frame(play.frame) &&
                std::all_of(paused.begin(), paused.end(), [](auto x) { return !x; }),
                "Pause advanced the game");
        s.pause(false);
        resume.frame = play.frame;
    } else {
        require(mode == "replay", "Unknown ExEn run");
        s.checkpoint(false);
        require(s.frame(resume.frame) && !s.frame(resume.frame), "No restored frame");
    }
    resume.expect(0x4d6867b9);
    require(s.vm.state.now == 10912 && s.vm.state.music.note, "Incorrect clock or note at restore");
    resume.step(split, 125 - partial);
    resume.drive(split + 1, 230);
    require(resume.peak > 1000 && resume.frames > 70, "Missing ExEn audio or video");
    resume.report();
}
} // namespace

int main(int argc, char **argv) {
    try {
        exn::require(argc == 5, "Usage: gameplay record|replay|continue|display|instructions|outcome|scores game saves system");
        Session session(argv[2], argv[3], argv[4]);
        run(session, argv[1]);
        session.stop();
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    } catch (const exn::Thrown &e) {
        std::cerr << "Unhandled guest exception " << e.object << '\n';
        return 1;
    }
}
