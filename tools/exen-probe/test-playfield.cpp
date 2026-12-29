// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <iostream>

namespace {
using namespace exn;

void exercise() {
    VM v;
    v.program.classes.resize(54);
    v.state.statics.resize(54);
    v.state.initialized.resize(54, 1);
    auto make = [&](Word type, Word slots) {
        v.program.classes[type].slots = slots;
        return v.allocate(type);
    };
    const Word field = make(8, 16), graphics = make(1, 7), screen = make(2, 6), sheet = make(2, 6);
    auto put = [&](Word idx, Word val) { v.slot(field, 8, idx) = val; };
    auto call = [&](Word method, const Words &args) { return v.native(method, args).lo; };
    auto get = [&](Word x, Word y) { return call(50, {field, x, y}); };
    put(7, 4);
    put(8, 2);
    put(3, 1);
    for (Word bits : {8, 16}) {
        const Word cells = v.array(0x90, bits);
        put(6, cells);
        put(9, bits);
        call(46, {field, Word(-1), 0, 4, 3, 1});
        require(get(0, 0) == 1 && get(2, 1) == 1 && !get(3, 1) && !get(none, 0), "Map clipping");
        call(49, {field, 0, 0, bits == 8 ? 200u : 0xabcd});
        call(49, {field, 1, 0, none});
        call(47, {field, 1, 0, 0, 0, 3, 1});
        require(get(1, 0) == (bits == 8 ? 200u : 0xabcdu) && get(2, 0) == none && get(3, 0) == 1,
                "Overlapping move or signed animated cell");
        call(47, {field, 0, 0, 1, 0, 3, 1});
        require(get(1, 0) == none && get(2, 0) == 1, "Reverse move");
    }
    call(24, {screen, 5, 4, 8});
    call(24, {sheet, 4, 1, 8});
    v.object(sheet).image.pixels = {1, 2, 3, 4};
    v.slot(graphics, 1, 0) = screen;
    call(11, {graphics, 0, 0, 5, 4});
    const Words clip = v.object(graphics).slots;
    put(0, 6);
    put(1, sheet);
    put(4, 1);
    put(5, 1);
    const Word animation = v.array(0x15, 2);
    v.arrayObject(animation).slots[1] = 2;
    put(2, animation);
    put(10, 1);
    put(11, 1);
    put(12, 3);
    put(13, 2);
    const auto &pixels = v.object(screen).image.pixels;
    auto draw = [&] { call(48, {field, graphics, 1, 0}); };
    draw();
    require(pixels[5] == 255 && pixels[6] == 2 && pixels[7] == 1 && pixels[8] == 1 &&
            pixels[9] == 255 && v.object(graphics).slots == clip, "Tile or view clipping");

    v.program.classes[7].fields.push_back({7, 0, memberHash("WITHMASK", "I"), 8, 0x59, 0});
    v.state.statics[7] = {1};
    const auto frames = make(7, 7);
    v.object(frames).slots = {sheet, 4, 1, 1, 0, 0, 0};
    auto add = [&](Word n, Word z) {
        const Word item = make(9, 9);
        v.object(item).slots = {frames, n, 1, 0, z, 1, 0, 0, 0};
        call(51, {field, item});
        return item;
    };
    const Word high = add(2, 9), low = add(0, none), same = add(3, 9);
    call(51, {field, low});
    draw();
    require(pixels[6] == 4 && v.slot(field, 8, 14) == low && v.slot(field, 8, 15) == same &&
            v.slot(low, 9, 7) == high && v.slot(high, 9, 8) == low &&
            v.slot(high, 9, 7) == same && v.slot(same, 9, 8) == high, "Stable sprite order");
    v.slot(same, 9, 5) = 0;
    draw();
    require(pixels[6] == 3, "Invisible sprite");
    call(52, {field, high});
    require(v.slot(low, 9, 7) == same && v.slot(same, 9, 8) == low &&
            !v.slot(high, 9, 7) && !v.slot(high, 9, 8), "Sprite unlink");
    call(53, {field});
    require(!v.slot(field, 8, 14) && !v.slot(field, 8, 15) &&
            !v.slot(low, 9, 7) && !v.slot(same, 9, 8), "Sprite clear");
    v.arrayObject(animation).slots.clear();
    bool rejected = false;
    try { draw(); } catch (const Error &) { rejected = true; }
    require(rejected && v.object(graphics).slots == clip, "Failed draw changed clip");
}
} // namespace

int main() {
    exercise();
    std::cout << "ExEn map, clipping, sprite order and unlink checks passed\n";
}
