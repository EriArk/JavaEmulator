// SPDX-License-Identifier: GPL-3.0-only
// Generated data only. Exercise native dispatch without a simulator or game.
#include "vm.h"

#include <algorithm>
#include <iostream>

namespace {
using namespace exn;

void rejects(auto operation) {
    try { operation(); } catch (const Error &) { return; }
    throw Error("Malformed ExEn SMS operation succeeded");
}

struct Fixture {
    VM vm;
    Word sms, data;
    Fixture() {
        vm.program.game = {0, 0, 0, 0, 0xcd, 0xab};
        vm.program.classes.resize(54);
        vm.program.classes[16].slots = 8;
        sms = vm.allocate(16);
        data = vm.array(0x90, 142);
        vm.slot(sms, 16, 2) = data;
    }
    Word call(Word index, Words args = {}) {
        args.insert(args.begin(), sms);
        return vm.native(index, args).lo;
    }
    std::string price(Word index, Word fixed) {
        vm.slot(sms, 16, 7) = index;
        const Word base = 0x1a8 + index * 28;
        for (Word i = 0; i < 4; ++i) vm.state.eeprom.at(base + i) = Byte(fixed >> (8 * i));
        const auto &text = vm.object(call(100));
        require(text.type == 33, "Tariff is not a String");
        return text.text;
    }
};

void tariffs() {
    Fixture f;
    auto &vm = f.vm;
    require(f.price(0, 0) == "0.00 ", "Missing plain default tariff");
    const Buffer currency{'A', 'B', 0xff, 'X'};
    std::copy(currency.begin(), currency.end(), vm.state.eeprom.begin() + 0x168);
    require(f.price(0, 0x00071000) == "7.06 AB" && f.price(1, 0x01418000) == "321.0 AB" &&
            f.price(2, 0x0000ffff) == "0.9 AB" && f.price(3, 0x03e9c000) == "1.5 AB" &&
            f.price(4, 0x00010000) == "1.00 AB", "V2 fixed-width tariff mismatch");
    vm.slot(f.sms, 16, 7) = 0;
    require(vm.object(f.call(100)).text == "7.06 AB", "Tariff slots interfered");
    std::fill_n(vm.state.eeprom.begin() + 0x168, 41, 'Z');
    require(f.price(0, 0) == "0.00 " + std::string(40, 'Z'), "Currency ran into number table");
    for (Word index : {5u, none}) {
        vm.slot(f.sms, 16, 7) = index;
        rejects([&] { f.call(100); });
    }
    rejects([&] { vm.native(100, {}); });
    rejects([&] { vm.native(100, Words{f.data}); });
    auto property = [&](std::string_view name) { return vm.native(87, Words{vm.string(name)}).lo; };
    require(vm.object(property("FrameWork")).text == "V2.00" && !property("Framework") &&
            !property("FrameWork ") && !property({}), "Incorrect V2 property lookup");
    rejects([&] { vm.native(87, Words{0}); });
    rejects([&] { vm.native(87, Words{f.sms}); });
}

void blocks() {
    Fixture f;
    auto &vm = f.vm;
    auto &bytes = vm.arrayObject(f.data).slots;
    auto &pos = vm.object(f.sms).auxiliary;
    vm.state.eeprom[5] = 0x85;
    vm.state.eeprom[7] = 0x80;
    f.call(90);
    require(pos == 147 && bytes.size() == 142 && bytes[0] == 'E' && bytes[3] == 'N' &&
            Byte(bytes[4]) == 0x85 && Byte(bytes[5]) == 0x80 && Byte(bytes[6]) == 0xab &&
            Byte(bytes[7]) == 0xcd && bytes[20] == 0x60, "Bad V2 header");
    f.call(92, {0xa5});
    f.call(94, {5, 3});
    f.call(94, {0x4d, 9}); // V2 clamps writes to eight bits
    f.call(94, {1, 1});
    require(f.call(95) == 12 && pos == 178 && bytes[22] == 0x14 && Byte(bytes[23]) == 0xa0 &&
            bytes[24] == 0x32 && Byte(bytes[25]) == 0xa6 && Byte(bytes[26]) == 0xc0,
            "Misaligned block id, length or payload");
    pos = 1069;
    f.call(92, {0xff});
    const auto full = bytes;
    f.call(94, {0x80, 8});
    f.call(92, {0x44});
    require(pos == 1088 && full == bytes && f.call(95) == 0, "Write limit overrun");
    f.call(89);
    pos = 1121;
    rejects([&] { f.call(95); });
    pos = 0;
    vm.slot(f.sms, 16, 2) = vm.array(0x90, 139);
    rejects([&] { f.call(90); });
    vm.slot(f.sms, 16, 2) = vm.array(0x59, 142);
    rejects([&] { f.call(90); });
}

void incoming() {
    Fixture f;
    auto &vm = f.vm;
    auto &pos = vm.object(f.sms).auxiliary;
    const Word packet = vm.array(0x90, 136);
    const Buffer data{0xa5, 0x01, 0xb5, 0x8c, 0x68, 0, 0xb0, 0x18};
    std::copy(data.begin(), data.end(), vm.arrayObject(packet).slots.begin());
    f.call(91, {packet});
    require(f.call(97) == 0xa5 && f.call(98) == 13 && f.call(93, {3}) == 5,
            "Invalid incoming header");
    f.call(99, {2});
    require(f.call(93, {8}) == 0x8c && f.call(97) == 0x68, "Wrong bit order");
    f.call(96);
    require(f.call(97) == 0x18 && pos == 64, "Wrong next block");
    f.call(99, {none});
    require(pos == 64, "Invalid skip advanced the cursor");
    f.call(99, {1048});
    require(!f.call(93, {8}) && f.call(97) == none && pos == 1120, "Invalid native padding");
    rejects([&] { f.call(93, {33}); });
    rejects([&] { f.call(91, {vm.array(0x90, 135)}); });
    rejects([&] { f.call(91, {vm.array(0x59, 136)}); });
    f.call(91, {f.data});
    require(pos == 0 && !f.call(93, {32}) && f.call(97) == 0xa5, "Aliased receive input");
}
} // namespace

int main() {
    try {
        tariffs();
        blocks();
        incoming();
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    }
}
