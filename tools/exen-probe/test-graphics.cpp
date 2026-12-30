// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <cassert>

using namespace exn;

int main() {
    VM vm;
    vm.program.classes.resize(36);
    vm.state.heap.emplace_back(); // null
    auto make = [&](Word type, Word slots) {
        vm.program.classes[type].slots = slots;
        return vm.allocate(type);
    };
    auto call = [&](Word index, const Words &args) { return vm.graphics(index, args).lo; };
    auto rejects = [&](Word index, const Words &args) {
        try { call(index, args); } catch (const Error &) { return true; }
        return false;
    };
    const Word screen = make(2, 6), sprite = make(2, 6), g = make(1, 7);
    assert(call(22, {}) == 0x58 && call(23, {}) == 0);
    vm.slot(g, 1, 0) = screen;
    call(24, {screen, 6, 4, 8});
    const auto &pixels = vm.object(screen).image.pixels;
    assert(pixels == Buffer(24, 255));
    call(11, {g, Word(-2), 1, 6, 6});
    call(14, {g, 255, 0, 0});
    call(7, {g, 1, 0, 99, 3});
    assert(pixels[1] == 255 && pixels[7] == 224 && pixels[15] == 224 && pixels[16] == 255);
    assert(call(10, {g, 4, 2}) == Word(-5));
    call(0, {g, 1, 1, 2, 1});
    call(9, {g, 2, 1, 0x105});
    assert(pixels[7] == 255 && call(10, {g, 2, 1}) == 5);
    call(2, {g, Word(-9), 3, 8, 3});
    assert(pixels[18] == 224 && pixels[21] == 224 && pixels[22] == 255);
    call(11, {g, 1, 1, 0, 2});
    call(7, {g, 0, 0, 6, 4});
    assert(pixels[7] == 255);
    call(11, {g, 0, 0, 6, 4});
    call(4, {g, 0, 0, 3, 2});
    assert(pixels[0] == 224 && pixels[3] == 224 && pixels[7] == 255);
    call(6, {g, 0, 0, 4, 0, 0, 2});
    assert(pixels[7] == 224 && pixels[4] == 224 && pixels[5] == 255);

    call(24, {sprite, 3, 2, 8});
    Image &src = vm.object(sprite).image;
    src.pixels = {1, 2, 3, 4, 5, 6};
    call(0, {g, 0, 0, 6, 4});
    call(19, {sprite, 0x102});
    call(1, {g, sprite, Word(-1), 0, 3, 2, 0, 0, 0, 3, 2, 2});
    assert(pixels[0] == 255 && pixels[1] == 1 && pixels[6] == 5 && pixels[7] == 4);
    call(21, {sprite});
    assert(call(20, {sprite}) == 2);
    call(1, {g, sprite, 1, 0, 3, 2, 0, 0, 0, 3, 2, 4});
    assert(pixels[1] == 3 && pixels[2] == 6 && pixels[13] == 1 && pixels[14] == 4);
    call(1, {g, sprite, 0, 0, 6, 4, 0, 0, 0, 3, 2, 3});
    assert(pixels[1] == 1 && pixels[2] == 2 && pixels[23] == 6);
    call(1, {g, screen, 1, 0, 5, 1, 0, 0, 0, 5, 1, 0});
    assert(pixels[2] == 1 && pixels[3] == 2 && pixels[5] == 3);

    const Word palette = make(5, 2), table = vm.array(0x59, 2);
    vm.slot(sprite, 2, 5) = palette;
    vm.slot(palette, 5, 1) = table;
    src.palette = {0xffff0000, 0x800000ff};
    src.pixels = {0, 1, 0, 1, 0, 1};
    call(17, {sprite});
    assert(vm.arrayObject(table).slots == Words({0xff0000ff, 0x80ff0000}));
    call(18, {sprite, 1});
    call(1, {g, sprite, 0, 0, 3, 2, 0, 0, 0, 3, 2, 0});
    assert(pixels[0] == 3 && pixels[1] == 128);
    call(19, {sprite, 1});
    vm.arrayObject(table).slots[0] = 0xff00ff00;
    call(1, {g, sprite, 0, 0, 3, 2, 0, 0, 0, 3, 2, 0});
    assert(pixels[0] == 28 && pixels[1] == 128);
    call(15, {sprite});
    vm.state.width = 5;
    vm.state.height = 4;
    vm.present(sprite);
    assert(vm.presented && vm.state.lcd.size() == 20 && vm.state.lcd[6] == 0xff00ff00 &&
           vm.state.lcd[7] == 0x800000ff);
    vm.state.width = 6;
    vm.present(screen);
    assert(vm.state.lcd[0] == 0xff00ff00 && vm.state.lcd[1] == 0xff000091);

    const Word map = make(3, 3), u = vm.array(0x59, 3), v = vm.array(0x59, 3);
    vm.slot(map, 3, 0) = u;
    vm.slot(map, 3, 1) = v;
    vm.slot(map, 3, 2) = sprite;
    vm.arrayObject(u).slots = {0, 2, 0};
    vm.arrayObject(v).slots = {0, 0, 1};
    call(8, {g, 0, 0, 2, 0, 0, 2, map});
    assert(pixels[0] == 28 && pixels[1] == 224 && pixels[6] == 224);
    vm.arrayObject(table).slots[1] = 0xff00004a;
    call(19, {sprite, 1});
    call(25, {sprite});
    assert(src.pixels[1] == 74 && call(20, {sprite}) == 74);

    vm.program.system.resize(0x54dd0 + 1280, 255);
    vm.program.system[0x54dd0 + 1] = 0x7f; // one inked bit in synthetic glyph 1
    const Word text = vm.array(0x55, 3);
    vm.arrayObject(text).slots = {1, 255, 1};
    call(0, {g, 0, 0, 6, 4});
    call(5, {g, text, 0, 3, Word(-2), 0, 0});
    assert(pixels[0] == 255 && pixels[1] == 224 && pixels[2] == 255);
    assert(rejects(5, {g, text, 1, none, 0, 0, 0}));

    const Word displayable = make(13, 0), label = make(33, 0);
    vm.object(label).text = "\x01";
    call(24, {screen, 14, 10, 8});
    call(11, {g, 0, 0, 1, 1});
    const Words saved = vm.object(g).slots;
    call(66, {displayable, g, label, 0});
    assert(pixels[14 + 11] == 0 && pixels[14 + 4] == 255);
    call(66, {displayable, g, label, 1});
    assert(pixels[14 + 4] == 0 && vm.object(g).slots == saved);
    vm.object(label).text.assign(3, 1);
    call(66, {displayable, g, label, 0});
    assert(pixels[14 + 5] == 0 && vm.object(g).slots == saved);
    assert(rejects(66, {displayable, g, label}));
    assert(rejects(66, {displayable, g, 0, 0}));

    // Measure and paint the same synthetic DialogBox. Glyph 1 marks x + 3.
    const Word dialog = make(17, 14);
    vm.state.height = 176;
    vm.object(label).text = "abc def\nghijk";
    assert(call(101, {dialog, label, 24}) == 4);
    vm.object(label).text = "a\nb";
    assert(call(101, {dialog, label, 0}) == 3); // bounded even below one glyph
    vm.state.height = 80;
    assert(call(101, {dialog, label, 24}) == 3);
    vm.state.height = 176;
    const Word title = vm.string("\x01");
    vm.slot(dialog, 17, 0) = title;
    vm.slot(dialog, 17, 1) = label;
    vm.slot(dialog, 17, 13) = 2;
    vm.object(label).text = "\x01\n\x01\x01\n\x01\n\x01";
    call(24, {screen, 24, 40, 8});
    call(11, {g, 0, 0, 24, 40});
    call(102, {dialog, g, 24, 40, 0, 1});
    assert(pixels[0] == 3 && pixels[12] == 255 && pixels[13] == 255 && pixels[14] == 3);
    assert(pixels[10 * 24 + 21] == 0 && pixels[10 * 24 + 15] == 255);
    assert(pixels[20 * 24 + 15] == 0 && pixels[35 * 24 + 9] == 0);
    call(102, {dialog, g, 24, 40, 1, 1});
    assert(pixels[10 * 24 + 15] == 0 && pixels[35 * 24 + 9] == 255);

    // At 141 pixels the title and 13 body rows fit. The arrow only needs
    // space before the last page. Check both edges of the final glyph.
    vm.state.height = 141;
    vm.program.system[0x54dd0 + 7 * 160 + 1] = 0x7f;
    vm.object(label).text = std::string(13, '\n') + "\x01";
    call(24, {screen, 24, 141, 8});
    call(11, {g, 0, 0, 24, 141});
    assert(call(101, {dialog, label, 24}) == 14);
    call(102, {dialog, g, 24, 141, 0, 1});
    assert(pixels[130 * 24 + 21] == 255 && pixels[136 * 24 + 9] == 0);
    call(102, {dialog, g, 24, 141, 1, 1});
    assert(pixels[130 * 24 + 21] == 0 && pixels[137 * 24 + 21] == 0);
    assert(pixels[136 * 24 + 9] == 255);

    const Word list = make(20, 3), captions = vm.array(0x99, 5), properties = vm.array(0x59, 5);
    vm.arrayObject(captions).slots.assign(5, title);
    vm.arrayObject(properties).slots.assign(5, 1);
    vm.object(list).slots = {captions, properties, 4};
    call(24, {screen, 24, 44, 8});
    call(11, {g, 0, 0, 24, 44});
    call(109, {list, g, 24, 44});
    assert(pixels[24 + 8] == 0 && pixels[33 * 24] == 16 && pixels[34 * 24 + 8] == 255);
    vm.arrayObject(captions).slots.pop_back();
    assert(rejects(109, {list, g, 24, 44}));

    const Word resource = make(6, 5);
    vm.program.game = {3, 0, 2, 0, 2, 0, 0xa0, 0x40};
    vm.program.resources.push_back({0, 8, 0x0d});
    vm.slot(resource, 6, 1) = 8;
    assert(call(27, {resource, 1}) == 4);
    vm.slot(resource, 6, 2) = 6;
    call(24, {sprite, 3, 2, 4});
    vm.slot(sprite, 2, 5) = 0;
    call(26, {sprite, resource, 1});
    assert(src.pixels == Buffer({1, 0, 1, 0, 1, 0}) && call(16, {sprite}) == 2);
    const Word bytes = vm.array(0x90, 2);
    vm.arrayObject(bytes).slots = {Word(-96), 64};
    assert(call(29, {bytes, 1}) == 4);
    call(28, {sprite, bytes, 1});
    assert(src.pixels == Buffer({1, 0, 1, 0, 1, 0}));
    vm.slot(resource, 6, 2) = none;
    assert(rejects(26, {sprite, resource, 1}));
    assert(rejects(24, {sprite, none, 2, 8}));
    assert(rejects(1, {g, sprite}));
    assert(rejects(30, {}));

    // FX reads signed offsets in source order even when the destination
    // clip hides the first row or column. Byte 0xff must move by -1.
    call(24, {sprite, 4, 3, 8});
    src.pixels = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
    const Word offsets = vm.array(0x90, 4);
    auto &delta = vm.arrayObject(offsets).slots;
    delta = {1, 255, 2, 0};
    call(24, {screen, 6, 4, 8});
    call(11, {g, 1, 1, 4, 2});
    const Words clip = vm.object(g).slots;
    call(105, {g, sprite, 1, 0, offsets});
    assert(pixels == Buffer({255,255,255,255,255,255,
                             255,  6,  7,  8,255,255,
                             255,255,255,  9, 10,255,
                             255,255,255,255,255,255}));
    call(0, {g, 0, 0, 6, 4});
    call(106, {g, sprite, 0, 0, offsets});
    assert(pixels == Buffer({255,255,255,255,255,255,
                             255, 10,255,  8,255,255,
                             255,255,  3, 12,255,255,
                             255,255,255,255,255,255}));
    assert(vm.object(g).slots == clip);

    // In-place shifts must sample the original rows and columns.
    call(24, {screen, 4, 3, 8});
    call(11, {g, 0, 0, 4, 3});
    auto &dst = vm.object(screen).image.pixels;
    delta.assign(4, 0);
    dst = src.pixels;
    call(105, {g, screen, 0, 1, offsets});
    assert(pixels == Buffer({1, 2, 3, 4, 1, 2, 3, 4, 5, 6, 7, 8}));
    dst = src.pixels;
    call(106, {g, screen, 1, 0, offsets});
    assert(pixels == Buffer({1, 1, 2, 3, 5, 5, 6, 7, 9, 9, 10, 11}));

    // At x = -1 the V2 vertical effect starts reading from source column 2.
    dst.assign(12, 0);
    call(19, {sprite, 7});
    call(106, {g, sprite, Word(-1), 0, offsets});
    assert(pixels == Buffer({3, 4, 0, 0, 0, 8, 0, 0, 11, 12, 0, 0}));
    dst.assign(12, 0);
    delta = {Word(-1)};
    call(105, {g, sprite, 0, 0, offsets});
    delta.clear();
    call(106, {g, sprite, 0, 0, offsets});
    delta.assign(4, 127);
    call(106, {g, sprite, 0x80000000, 0, offsets});
    call(105, {g, sprite, 0x7fffffff, 0, offsets});
    assert(pixels == Buffer({2, 3, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0}));
    assert(rejects(105, {g, sprite, 0, 0}));
    assert(rejects(106, {g, sprite, 0, 0, table}));
    assert(rejects(105, {g, sprite, 0, 0, 0}));
}
