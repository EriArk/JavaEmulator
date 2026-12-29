// SPDX-License-Identifier: GPL-3.0-only
// No simulator, game, font or EEPROM needed.
#include "vm.h"

#include <algorithm>
#include <iostream>
#include <zlib.h>

namespace {
using namespace exn;
using Sound = std::vector<std::int16_t>;

void rejects(auto test) {
    try { test(); } catch (const Error &) { return; }
    throw Error("Invalid ExEn operation succeeded");
}

bool quiet(const Sound &s) {
    return std::all_of(s.begin(), s.end(), [](auto x) { return x == 0; });
}

Sound render(VM &vm, Word ms) {
    Sound samples(ms * Melody::samplesPerMs, -1);
    vm.tick(ms, samples);
    return samples;
}

void play(VM &vm, const Words &bytes) {
    const Word id = vm.array(0x90, bytes.size());
    vm.arrayObject(id).slots = bytes;
    vm.native(82, std::array{vm.state.gamelet, id});
    vm.arrayObject(id).slots.clear(); // the guest can reuse its array immediately
}

VM example() {
    VM v;
    auto &p = v.program;
    p.classes.resize(55);
    p.entry = 54;
    p.game = {0, 0, 0, 0, 128, 0};
    auto &entry = p.classes[54];
    entry.parent = 14;
    entry.init = 32;
    // Constructor, onInit and onTimerTick each return immediately.
    entry.block = {0, 0, 1, 0, 1, 0, 0, 0, 0xb1};
    entry.methods = {{54, 32, memberHash("<init>", "()V"), 1, 0, 2},
                     {54, 44, memberHash("onInit", "()V"), 1, 0, 2},
                     {54, 56, memberHash("onTimerTick", "()V"), 1, 0, 2}};
    v.state.width = 12;
    v.state.height = 10;
    v.start();
    return v;
}

void sound() {
    VM v = example();
    play(v, {69, 5, 0, 0});
    require(quiet(render(v, 10)), "Missing 10 ms lead-in");
    const auto a = render(v, 480);
    int crossings = 0;
    for (size_t i = 2; i < a.size(); i += 2) {
        require(a[i] == a[i + 1] && std::abs(a[i]) <= 8225, "Invalid centred PCM");
        if (a[i] > 0 && a[i - 2] <= 0) ++crossings;
    }
    require(crossings == 212 && quiet(render(v, 100)), "Wrong A4 pitch or note length");

    play(v, {0x80, 1, 0x81, 4, 0x83, 0, 0x83, 60, 0x82, 13, 0x84, 255, 0x85, 0,
             57, 0, 0x85, 255, 76, 13, 0x84, 0, 69, 13, 0xff});
    render(v, 10);
    for (unsigned side = 0; side < 2; ++side) {
        const auto part = render(v, 62);
        int peak = 0;
        for (size_t n = 0; n < part.size(); n += 2) {
            require(!part[n + 1 - side], "Sound on muted channel");
            peak = std::max(peak, std::abs(part[n + side]));
        }
        require(peak > 16000 && peak <= 16384, "Incorrect full-volume level");
    }
    require(quiet(render(v, 64)) && v.state.music.data.empty(), "Muted note or odd tail");

    play(v, {69, 1});
    render(v, 50);
    play(v, {71, 13});
    require(quiet(render(v, 10)) && !quiet(render(v, 30)) && quiet(render(v, 1)), "Restart");
    play(v, {69, 5});
    v.native(83, std::array{v.state.gamelet});
    require(quiet(render(v, 50)), "Stop");
    play(v, Words(65535, 0xff));
    require(quiet(render(v, 12)) && v.state.music.data.empty(), "Unbounded command stream");
    rejects([&] { play(v, Words(65536, 0)); });
    rejects([&] { v.native(82, {}); });
    rejects([&] { v.native(82, std::array{v.state.gamelet, v.array(0x59, 1)}); });
    rejects([&] { Sound shortBuffer(95); v.tick(1, shortBuffer); });
    std::cout << "A4 positive crossings in 480 ms: " << crossings << '\n';
}

void seal(Buffer &state) {
    const Word sum = crc32(0, state.data(), state.size() - 4);
    for (size_t i = 0; i < 4; ++i) state[state.size() - 4 + i] = Byte(sum >> (8 * i));
}

void clockAndState() {
    VM v = example();
    const auto game = v.state.gamelet;
    v.native(76, std::array{game, 0u});
    require(v.state.period == 10, "Short period");
    v.native(76, std::array{game, 99999u});
    require(v.state.period == 60000, "Long period");
    v.native(76, std::array{game, 50u});
    v.tick(49);
    require(v.state.timerElapsed == 49, "Early tick");
    v.native(76, std::array{game, none});
    require(v.state.timerElapsed == 49, "Negative period restarted the timer");
    v.native(76, std::array{game, 50u});
    v.tick(151);
    require(v.state.timerElapsed == 1 && v.native(75, {}).lo == 200 &&
            v.native(177, {}).lo == 200, "Timer deadline or milliseconds");
    v.native(77, std::array{game});
    v.state.now = UINT32_MAX - 9;
    play(v, {69, 13, 72, 13, 77, 5});
    require(!quiet(render(v, 27)) && v.state.now == 17 && !v.state.timerElapsed,
            "Stopped timer blocked sound or wrapped clock");
    v.native(76, std::array{game, 125u});
    v.tick(7);
    const auto slot = v.save();
    const auto audio = render(v, 207);
    const auto after = v.save();
    v.restore(slot);
    require(v.save() == slot, "Restore changed VM");
    Sound split = render(v, 19);
    const Sound tail = render(v, 188);
    split.insert(split.end(), tail.begin(), tail.end());
    require(split == audio && after == v.save(), "Timer or audio changed with chunk size");
    v.restore(slot);
    v.tick(207);
    require(after == v.save(), "Discarded audio changed VM state");
    for (size_t pos : {slot.size() - 12, slot.size() - 32, size_t(36), size_t(44 + 0x224 + 8)}) {
        auto invalid = slot;
        std::fill_n(invalid.begin() + pos, 4, 0xff);
        seal(invalid);
        rejects([&] { v.restore(invalid); });
        require(v.save() == after, "Invalid state affected live VM");
    }
    v.state.period = 0;
    v.state.timerElapsed = 0;
    v.state.music = {};
    auto legacy = v.save();
    legacy.resize(legacy.size() - 40);
    legacy[3] = '1';
    seal(legacy);
    v.restore(legacy);
    require(v.state.music.data.empty() && !v.state.timerElapsed, "EXP1 compatibility");
}

void context() {
    VM v = example();
    const Word ref = v.array(0x90, 301);
    auto &bytes = v.arrayObject(ref).slots;
    for (Word i = 0; i < 301; ++i) bytes[i] = 255 - i;
    const auto before = v.state.eeprom;
    v.dirty = false;
    v.native(79, std::array{v.state.gamelet, ref});
    require(v.dirty && v.state.eeprom[v.state.context + 300] == before[v.state.context + 300],
            "ExEn context boundary");
    std::fill(bytes.begin(), bytes.end(), 0);
    v.native(80, std::array{v.state.gamelet, ref});
    for (Word i = 0; i < 300; ++i)
        require(bytes[i] == Word(std::int8_t(255 - i)), "Context sign extension");
    require(!bytes[300], "Oversized load");
    v.state.eeprom[0x21c] = 2;
    rejects([&] { v.eepromContext(v.state.eeprom); });
}

} // namespace

int main() {
    sound();
    clockAndState();
    context();
    std::cout << "ExEn voice, clock, checkpoint and EEPROM checks passed\n";
}
