// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <iostream>

namespace {
using namespace exn;

void rejects(auto operation) {
    try {
        operation();
    } catch (const Error &) {
        return;
    }
    throw Error("Invalid resource operation succeeded");
}

void setup(VM &vm) {
    auto &classes = vm.program.classes;
    classes.resize(54);
    classes[1].slots = 7; // Graphics
    classes[2].slots = 6; // Image
    classes[6].slots = 5; // Resource
    classes[7].slots = 7; // AnimBitmap
    classes[7].statics = 1;
    classes[7].fields.push_back({7, 0, memberHash("WITHMASK", "I"), 8, 0x59, 0});
    classes[33].slots = 3; // String
    vm.state.heap.emplace_back();
    vm.state.statics.resize(classes.size());
    vm.state.statics[7] = {1};
    vm.state.initialized.resize(classes.size(), 1);
}

struct Reader {
    VM &vm;
    Word handle;

    explicit Reader(VM &machine) : vm(machine), handle(vm.allocate(6)) {}

    Word call(Word index, Word arg = 0) {
        const bool parameter = index == 30 || (index >= 36 && index <= 38) || index == 40;
        const Word args[] = {handle, arg};
        const Result result = vm.resource(index, Args(args, parameter ? 2 : 1));
        require(result.count == 1, "Resource result width");
        return result.lo;
    }

    Word &cursor() { return vm.slot(handle, 6, 2); }
    std::string text(Word index, Word arg = 0) { return vm.object(call(index, arg)).text; }

    void open(Buffer bytes, Word tag = 6) {
        auto &p = vm.program;
        const Word start = p.game.size();
        p.game.insert(p.game.end(), bytes.begin(), bytes.end());
        const Word id = p.resources.size();
        p.resources.push_back({start, static_cast<Word>(p.game.size()), tag});
        vm.slot(handle, 6, 3) = none;
        require(call(30, id) == 0 && cursor() == 0, "Resource initialization");
        require(vm.slot(handle, 6, 3) == none && call(42) == 0, "Resource id ownership");
        vm.slot(handle, 6, 3) = id;
        require(call(42) == tag && vm.resource(41, {}).lo == id + 1, "Resource directory");
    }

    void array(Word index, Word n, Word type, const Words &expected) {
        const Object &result = vm.arrayObject(call(index, n));
        require(result.element == type && result.slots == expected, "Resource array values");
    }
};

void checkNumbers(VM &vm) {
    Reader r(vm);
    r.open({2, 3, 0x80, 0xfe, 1, 0x80, 0x78, 0x56, 0x34, 0xf2, 7});
    Reader other(vm);
    other.open({0x99, 0xaa, 0xbb});
    require(!r.call(31) && r.call(31) == 1, "Boolean low bit");
    require(r.call(34) == 0xffffff80 && r.call(35) == 0xfe, "Byte and char");
    require(r.call(33) == 0xffff8001 && r.call(32) == 0xf2345678, "Short and int");
    require(!r.call(33) && !r.call(36, 2) && r.cursor() == 10, "Read across resource boundary");
    require(r.call(34) == 7 && !r.call(31) && r.cursor() == 11, "End of resource");
    require(other.call(35) == 0x99, "Independent cursors");

    r.open({0xff, 1, 0, 0x80, 2, 0, 4, 3, 2, 1, 0, 0, 0, 0x80});
    r.array(36, 0x10002, 0x90, {none, 1});
    r.array(37, 0x20002, 0x15, {0xffff8000, 2});
    require(!r.call(38, 3) && r.cursor() == 6, "Short int array input");
    r.array(38, 0x10002, 0x59, {0x01020304, 0x80000000});
    r.array(36, 0, 0x90, {});
    require(!r.call(37, none) && r.cursor() == 14, "Array boundary");
    rejects([&] { r.call(30, none); });
    rejects([&] { vm.resource(36, {}); });
    vm.slot(r.handle, 6, 1) = none;
    rejects([&] { r.call(32); });
}

void checkPacked(VM &vm) {
    Reader r(vm);
    // Codec 2, one 128-bit row. A literal 0x80 followed by fifteen repeats.
    r.open({8, 0, 16, 0, 0x20, 0, 0, 8, 0, 0, 0, 0, 0x18, 0xc0, 0, 0}, 0x81);
    require(r.call(33) == 8 && r.call(33) == 16, "Packed bitmap dimensions");
    rejects([&] { r.call(36, 15); });
    rejects([&] { r.call(36, 17); });
    require(r.cursor() == 4, "Failed unpack consumed input");
    r.array(36, 16, 0x90, Words(16, 0xffffff80));
    require(r.cursor() == 20 && !r.call(34) && !r.call(36, 1), "Expanded resource cursor");
    r.open({0x20, 0, 0}, 0x81);
    rejects([&] { r.call(36, 8); });
}

void checkStrings(VM &vm) {
    Reader r(vm);
    r.open({9, 'x', 0xff, 0xff, 'y', 0, 'z'});
    require(r.call(35) == 9 && r.text(40, 2) == std::string("y\0z", 3), "Final string");
    require(r.text(40, 1).empty() && r.text(40) == "x" && !r.call(40, 3) && r.cursor() == 1,
            "Indexed strings must preserve position");
    r.open({0, 8, 'q', 0xc0, 0x80, 0xc3, 0xa9, 0xe2, 0x82, 0xac, 7});
    require(r.text(39) == std::string("q\0\xe9\xac", 4) && r.call(34) == 7, "Modified UTF");
    Buffer longText(259, 'x');
    longText[0] = longText[1] = 1;
    longText[2] = 'a';
    r.open(longText);
    r.cursor() = 2;
    require(r.text(40) == "a", "Eight-bit indexed string length");
    r.cursor() = 0;
    require(r.text(39) == "a" && r.cursor() == 259, "Eight-bit UTF length");
    r.open({0, 2, 1});
    require(!r.call(39) && !r.cursor(), "Short UTF payload");
    for (const Buffer &invalid : {Buffer{0, 1, 0xc0}, Buffer{0, 2, 0xc2, 'x'},
                                 Buffer{0, 3, 0xe0, 0x80, 0x80}, Buffer{0, 1, 0xf0}}) {
        r.open(invalid);
        rejects([&] { r.call(39); });
        require(!r.cursor(), "Corrupt UTF consumed input");
    }
}

void checkAnimation(VM &vm) {
    const Word anim = vm.allocate(7);
    auto frame = [&](Word index, Word value) {
        return vm.resource(index, std::array{anim, value}).lo;
    };
    rejects([&] { frame(45, 0); });
    vm.slot(anim, 7, 1) = 3;
    require(frame(44, none) == 2 && frame(45, 0x80000000) == 1, "Signed frame wrap");
    const Word order = vm.array(0x59, 2);
    vm.arrayObject(order).slots = {5, 0};
    vm.slot(anim, 7, 6) = order;
    require(frame(44, none) == 1 && frame(45, none) == 0 && frame(45, 2) == 2, "Frame sequence");
    vm.slot(anim, 7, 6) = vm.array(0x59, 0);
    rejects([&] { frame(44, 0); });

    const Word src = vm.allocate(2), dst = vm.allocate(2), graphics = vm.allocate(1);
    vm.graphics(24, std::array{src, 4u, 2u, 8u});
    vm.graphics(24, std::array{dst, 2u, 1u, 8u});
    vm.object(src).image.pixels = {5, 6, 7, 8, 9, 10, 11, 12};
    vm.slot(graphics, 1, 0) = dst;
    vm.graphics(11, std::array{graphics, 0u, 0u, 2u, 1u});
    vm.slot(anim, 7, 0) = src;
    vm.slot(anim, 7, 2) = 2;
    vm.slot(anim, 7, 3) = 1;
    vm.slot(anim, 7, 6) = 0;
    auto draw = [&](Word n) {
        const Word args[] = {anim, graphics, 0, 0, n, 0};
        require(vm.resource(43, args).count == 0, "Bitmap draw return value");
    };
    draw(2);
    require(vm.object(dst).image.pixels == Buffer{9, 10}, "Bitmap grid draw");
    const Word rect = vm.array(0x15, 4);
    vm.arrayObject(rect).slots = {1, 0, 2, 1};
    vm.slot(anim, 7, 5) = rect;
    draw(0);
    require(vm.object(dst).image.pixels == Buffer{6, 7}, "Bitmap coordinate draw");
    rejects([&] { draw(1); });
    vm.slot(anim, 7, 4) = 1;
    rejects([&] { draw(0); }); // Rectangle would extend into the mask.
    vm.slot(anim, 7, 5) = 0;
    vm.object(src).image.transparent = 5;
    draw(0);
    require(vm.object(dst).image.pixels == Buffer{7, 6}, "Mask precedes source pixels");
}

} // namespace

int main() {
    exn::VM vm;
    setup(vm);
    checkNumbers(vm);
    checkPacked(vm);
    checkStrings(vm);
    checkAnimation(vm);
    std::cout << "ExEn resource checks passed\n";
}
