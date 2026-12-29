// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <initializer_list>
#include <iostream>

namespace {
using namespace exn;
using Inputs = std::initializer_list<Word>;

struct Fixture {
    VM vm;
    Fixture() {
        auto &classes = vm.program.classes;
        classes.resize(56);
        for (Word i = 0; i < classes.size(); ++i) {
            if (i != 29) classes[i].parent = 29;
        }
        classes[21].statics = 2;
        classes[30].slots = 2;
        classes[33].slots = 6;
        classes[35].slots = 3;
        classes[41].flags = 0x600;
        classes[54].name = "sample.Game";
        classes[54].hash = classHash(classes[54].name);
        classes[54].interfaces.push_back(41);
        classes[54].slots = 1;
        classes[55].hash = classHash("sample.Stripped");
        vm.program.entry = 55;
        vm.program.title = "sample.Stripped";
        vm.state.heap.emplace_back();
        vm.state.statics.resize(classes.size());
        vm.state.statics[21] = {123, 456};
        vm.state.initialized.resize(classes.size());
    }

    Result call(Word index, Inputs args) {
        return vm.language(index, Args(args.begin(), args.size()));
    }

    Word value(Word index, Inputs args = {}) {
        const auto result = call(index, args);
        require(result.count == 1, "Expected a single return word");
        return result.lo;
    }

    void effect(Word index, Inputs args = {}) {
        require(call(index, args).count == 0, "Expected a void result");
    }

    void rejects(Word index, Inputs args = {}) {
        try {
            call(index, args);
        } catch (const Error &) {
            return;
        }
        throw Error("Expected rejection by native " + std::to_string(index));
    }

    void strings() {
        const std::string binary("a\0\x80\xff", 4);
        const Word original = vm.string(binary);
        const Word chars = value(159, {original}), bytes = value(160, {original});
        require(value(158, {original}) == 4, "Length stopped at NUL");
        require(vm.arrayObject(chars).slots == Words{97, 0, 128, 255}, "Wrong unsigned chars");
        require(vm.arrayObject(bytes).slots == Words{97, 0, Word(-128), none}, "Wrong signed bytes");
        const Word str = vm.allocate(33);
        effect(164, {str, bytes});
        vm.arrayObject(bytes).slots[2] = 0;
        require(vm.object(str).text == binary, "String aliases bytes");
        effect(163, {str, chars});
        vm.arrayObject(chars).slots[0] = 0;
        require(value(161, {str, original}) == 0, "String aliases chars");
        const Word prefix = vm.string("a");
        require(value(161, {str, prefix}) == none && value(161, {prefix, str}) == 1,
                "Expected reversed prefix order");
        effect(162, {str, vm.string("\xff")});
        require(value(161, {str, prefix}) == 1, "Expected unsigned comparison");
        require(vm.object(value(165, {0x80000000u})).text == "-2147483648", "INT_MIN conversion");
        rejects(158);
        rejects(161, {original, 0});
        rejects(163, {original, bytes});
        rejects(164, {original, chars});
        rejects(160, {chars});
        rejects(159, {none});
    }

    void buffers() {
        const Word b = vm.allocate(35);
        rejects(166, {b, 0});
        rejects(166, {b, none});
        rejects(166, {b, 0x4001});
        effect(166, {b, 2});
        require(value(169, {b, 0}) == b && value(167, {b}) == 0, "Null String append");
        const Word label = vm.string("P");
        const Word suffix = value(159, {vm.string("!")});
        require(value(169, {b, label}) == b && value(171, {b, 0x13a}) == b, "Chained append");
        require(value(168, {b}) == 2 && value(172, {b, Word(-7)}) == b &&
                value(168, {b}) == 13, "Integer reserve size");
        require(value(170, {b, suffix}) == b, "Character array append");
        const Word saved = value(174, {b});
        require(value(173, {b, 0, 0x80000000u}) == b, "Long append");
        require(vm.object(saved).text == "P:-7!", "StringBuffer snapshot changed");
        require(vm.object(b).text == "P:-7!-9223372036854775808" &&
                value(167, {b}) == 25 && value(168, {b}) == 25, "Long length and capacity");
        effect(166, {b, 1});
        value(173, {b, 3, 1});
        require(vm.object(b).text == "4294967299", "Long word order");
        effect(166, {b, 0x4000});
        value(169, {b, vm.string(std::string(0x4000, 'x'))});
        rejects(171, {b, 'y'});
        rejects(170, {b, 0});
        rejects(169, {label, label});
        require(value(167, {b}) == 0x4000, "Overflow changed buffer");
    }

    void reflection() {
        const Word cls = value(155, {vm.string("sample.Game")});
        const Word obj = value(156, {cls});
        require(vm.object(cls).auxiliary == 54 && vm.object(obj).type == 54, "Class lookup");
        require(vm.object(value(157, {value(151, {obj})})).text == "sample.Game", "Class name");
        require(value(152, {obj}) == obj, "Identity hash");
        vm.object(obj).slots[0] = cls;
        const Word copy = value(153, {obj});
        require(copy != obj && vm.object(copy).slots[0] == cls, "Shallow object clone");
        rejects(153, {cls});
        effect(154, {obj, none, 0});
        rejects(154, {obj, 0, 0x80000000u});
        const Word array = vm.array(0x6e, 2);
        vm.arrayObject(array).slots = {0, 1, 2, 3};
        const Word duplicate = value(153, {array});
        vm.arrayObject(array).slots[1] = 0;
        require(vm.arrayObject(duplicate).slots == Words{0, 1, 2, 3}, "Long array clone");
        const Word arrayClass = value(151, {array});
        require(vm.object(value(157, {arrayClass})).text == "[J", "Array class name");
        rejects(156, {arrayClass});
        for (const auto *name : {"[B", "[[Lsample.Game;", "sample.Stripped"}) {
            const Word found = value(155, {vm.string(name)});
            require(vm.object(value(157, {found})).text == name, "Class name round trip");
        }
        const Word entryClass = value(151, {vm.allocate(vm.program.entry)});
        require(vm.object(value(157, {entryClass})).text == vm.program.title, "Stripped entry name");
        for (const auto *name : {"", "missing", "[", "[L;", "[Q", "[II", "[Lsample.Game"})
            rejects(155, {vm.string(name)});
        rejects(155, {0});
        rejects(156, {obj});
        vm.object(cls).auxiliary = none;
        rejects(157, {cls});
    }

    void math() {
        require(value(119, {0x80000000u}) == 0x80000000u && value(119, {none}) == 1,
                "Absolute value wrap");
        require(value(122, {none}) == none && value(122, {0}) == 0 &&
                value(122, {15}) == 3 && value(122, {16}) == 4 &&
                value(122, {0x7fffffffu}) == 46340, "Integer square root");
        require(value(121) == 0x05980cb6, "Default random seed");
        const auto snapshot = vm.state;
        for (int run = 0; run < 2; ++run) {
            effect(120, {1});
            for (Word expected : {0x85967cb5u, 0x8000f09au, 0x05985ccau, 0x000ae3b0u})
                require(value(121) == expected, "Random state mismatch");
        }
        vm.state = snapshot;
        require(value(121) == 0x000e7870, "Restored random state");
        vm.state.period = 1234;
        require(value(114) == 1, "Default sinus period");
        effect(113, {4});
        effect(113, {0});
        effect(113, {none});
        require(value(114) == 4 && vm.state.period == 1234, "Sinus period changed timer");
        require(vm.state.statics[21][0] == 123 && vm.state.statics[21][1] == 456,
                "Math constants changed");
        rejects(111, {0});
        // Synthetic linear samples make interpolation and quadrant errors visible.
        constexpr size_t offset = 0x567f8;
        vm.program.system.resize(offset + 1026);
        for (Word i = 0; i <= 512; ++i) {
            const Word sample = (512 - i) * 100;
            vm.program.system[offset + 2 * i] = Byte(sample);
            vm.program.system[offset + 2 * i + 1] = Byte(sample >> 8);
        }
        require(value(110, {512}) == 51200 && value(111, {1024}) == Word(-51200) &&
                value(111, {none}) == 51100, "Quarter wave reflection");
        require(value(115, {none}) == Word(-51200) && value(116, {4}) == 51200,
                "Period scaling");
        effect(113, {4096});
        require(value(117, {1}) == 51149 && value(118, {1}) == 50 &&
                value(118, {none}) == Word(-50), "Precise interpolation");
        require(value(112, {0, 0}) == 0 && value(112, {none, 0}) == 1024 &&
                value(112, {0, none}) == 1536 && value(112, {0x80000000u, 0x80000000u}) == 1072,
                "Angle normalization");
    }

    void services() {
        const Word name = vm.string("test");
        effect(147, {value(159, {name})});
        effect(148);
        effect(149);
        effect(150, {none});
        effect(175);
        const Word bytes = value(160, {name});
        require(value(176, {bytes, 4}) == 0, "Temporary classes disabled");
        rejects(176, {bytes, 5});
        rejects(176, {bytes, none});
        vm.state.now = 101;
        require(value(177) == 101, "Runtime tick count");
        const Word catalog = vm.allocate(52), property = vm.allocate(53);
        require(!value(178, {catalog, property}) && !value(179, {catalog, property}) &&
                !value(180, {catalog}), "Unexpected catalog state");
        effect(181, {catalog, property});
        effect(182, {catalog, name});
        effect(184, {property});
        require(!vm.state.done, "Catalog interrupted VM");
        require(value(183, {catalog, vm.string("  -12x")}) == Word(-12) &&
                value(183, {catalog, vm.string("4294967296")}) == 0 &&
                value(183, {catalog, vm.string(" -")}) == none, "Catalog decimal parsing");
        rejects(109);
        rejects(123);
        rejects(146);
        rejects(185);
        rejects(none);
        rejects(173, {name, 1});
        rejects(177, {1});
    }
};
} // namespace

int main() {
    try {
        Fixture fixture;
        fixture.strings();
        fixture.buffers();
        fixture.reflection();
        fixture.math();
        fixture.services();
        std::cout << "ExEn language tests passed\n";
        return 0;
    } catch (const std::exception &error) {
        std::cerr << "ExEn language test failed: " << error.what() << '\n';
        return 1;
    }
}
