// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>
#include <iostream>

namespace {
using namespace exn;

// Synthetic classes. Test instructions always start at block offset 64.
// Keep the tables and callee bodies above the test code and its literals.
struct Example {
    VM vm;
    static constexpr Word base = 54, child = 55;
    Method entry{base, 192, 11, 8, 0, 58};

    Example() {
        vm.program.classes.resize(56);
        vm.state.heap.emplace_back();
        vm.state.statics.resize(56);
        vm.state.initialized.resize(56);
        auto &parent = vm.program.classes[base];
        auto &derived = vm.program.classes[child];
        parent.block.resize(320);
        derived.block.resize(320);
        parent.parent = 29;
        derived.parent = base;
        parent.slots = 1;
        parent.statics = 2;
        vm.state.statics[base].resize(parent.statics);
        parent.fields = {{base, 160, 12, 1, 0x90, 0}, {base, 172, 13, 9, 0x6e, 0}};
        parent.methods = {entry, {base, 204, 14, 1, 0, 256}, {base, 216, 15, 9, 2, 272},
                          {base, 228, 16, 9, 1, 288}};
        derived.methods = {{child, 204, 14, 1, 0, 256}};
        put(0x22, {114,0});
        put(114, {2,0, base,0,0,0, child,0,0,0});
        put(128, {14,0,0,0, 0,0,116,0, 12,0,0,0, 0x90,0,116,0});
        put(144, {15,0,0,0, 2,0,116,0, 13,0,0,0, 0x6e,0,116,0});
        put(256, {1,0,1,0,0,0, 0x04,0xe9});
        put(256, {1,0,1,0,0,0, 0x05,0xe9}, child);
        put(272, {2,0,2,0,0,0, 0xd9,0xdd,0x64,0xe9});
        put(288, {1,0,1,0,0,0, 0x2a,0xbf});
    }

    void put(Word offset, const Buffer &bytes, Word type = base) {
        auto &block = vm.program.classes[type].block;
        require(offset <= block.size() && bytes.size() <= block.size() - offset, "Bad test layout");
        std::copy(bytes.begin(), bytes.end(), block.begin() + offset);
    }
    Result run(const Buffer &code, const Words &args = {}, Word budget = 100) {
        vm.budget = budget;
        entry.args = Word(args.size());
        put(58, {8,0,6,0,0,0});
        put(64, code);
        return vm.execute(entry, args);
    }
    void check(const Buffer &code, Result expected, const Words &args = {}) {
        const Result r = run(code, args);
        require(r.count == expected.count && r.lo == expected.lo && r.hi == expected.hi,
                "Unexpected ExEn result");
    }
    void rejects(const Buffer &code, const Words &args = {}) {
        try { run(code, args); }
        catch (const Error &) { return; }
        throw Error("Invalid bytecode was accepted");
    }
};

void arithmetic() {
    Example t;
    t.check({0x00,0xb1}, {});
    t.check({0x10,0xff,0x11,0,0,0x80,0x60,0xe9}, Word(-32769));
    t.put(96, {1,2,3,4,5,6,7,8});
    t.check({0x12,0,96,0,0xe9}, 0x04030201);
    t.check({0x14,0,96,0,0xd8,4,0xd7,4,0xea}, {0x04030201,0x08070605});
    t.check({0x02,0x85,0xe8,0xe7,0xea}, {none,none});
    t.check({0xd9,0x04,0x60,0xe9}, 0x80000000, {0x7fffffff});
    t.check({0xd9,0x02,0x6c,0xe9}, 0x80000000, {0x80000000});
    t.check({0xdb,0x02,0x85,0x6d,0xea}, {0,0x80000000}, {0,0x80000000});
    t.check({0xdb,0x02,0x85,0x71,0xea}, {0,0}, {0,0x80000000});
    t.check({0xdb,0x0a,0x61,0xea}, {0,0}, {none,none});
    t.check({0x02,0x85,0x0a,0x94,0xe9}, none);
    t.check({0x04,0x02,0x78,0xe9}, 0x80000000);
    t.check({0x02,0x10,33,0x7c,0xe9}, 0x7fffffff);
    t.check({0x02,0x85,0x10,64,0x7b,0xea}, {none,none});
    t.check({0x0a,0x10,64,0x79,0xea}, {0,0});
    t.check({0x02,0x85,0x10,65,0x7d,0xea}, {none,0x7fffffff});
    t.check({0x02,0x92,0xe9}, 255);
    t.check({0x02,0x92,0x91,0xe9}, none);
    t.check({0x04,0x05,0x06,0x07,0x5e,0x58,0x58,0xea}, {3,4});
    t.check({0x05,0x06,0x5a,0x57,0xea}, {3,2});
    t.check({0x04,0x05,0x5f,0x64,0xe9}, 1);
}

void control() {
    Example t;
    // Decrement a local until zero, branching back to 66.
    t.check({0x06,0xda,0x84,0,0xff,0xd9,0x9d,0,66,0,0xd9,0xe9}, 0);
    require(t.vm.budget == 87, "Instruction budget miscount");
    t.check({0x02,0x04,0xa1,0,72,0,0x03,0xe9,0x04,0xe9}, 1);
    t.check({0x01,0xc6,70,0,0x03,0xe9,0x04,0xe9}, 1);
    t.check({0xa8,0,70,0,0xe9,0,0x57,0xa9}, 0);
    t.put(96, {0x03,0xe9,0x04,0xe9,0x05,0xe9});
    const Buffer dense{0xd9,0xcd,96,0,0xfe,0xff,0xff,0xff,98,0,100,0};
    t.check(dense, 2, {none});
    t.check(dense, 0, {0});
    t.check({0xd9,0xcc,96,0,2,0,0xff,0xff,9,0,98,0,100,0}, 1, {none});
    t.check({0xd9,0xab,96,0,2,0,0,0, 2,0,0,0, 3,0,1,0,98,0,100,0}, 2, {65539});
    t.check({0xd9,0xaa,96,0,0xff,0xff,0xff,0xff,0,0,0,0,98,0,100,0}, 1, {none});
    t.rejects({0xa7,0,64,0});
    require(t.vm.budget == 0, "Loop stopped before budget exhaustion");
}

void arrays() {
    Example t;
    t.check({0x05,0xbc,0x90,0,0x59,0x04,0x02,0x54,0x04,0x33,0xe9}, none);
    t.check({0x05,0xbc,0x50,0,0x59,0x04,0x02,0x55,0x04,0x34,0xe9}, 255);
    t.check({0x04,0xbc,0x15,0,0x59,0x03,0x02,0x56,0x03,0x35,0xe9}, none);
    t.check({0x04,0xbc,0xd0,0,0x59,0x03,0x04,0x54,0x03,0x33,0xe9}, 1);
    t.check({0x04,0xbc,0x6e,0,0x59,0x03,0xdb,0x50,0x03,0x2f,0xea},
            {42,73}, {42,73});
    t.check({0x04,0xbc,0x99,0,116,0,0x59,0x03,0x01,0x53,0x03,0x32,0xb0}, 0);
    t.check({0x05,0x06,0xc5,2,0x59,0,0x04,0x32,0xbe,0xe9}, 3);
    t.rejects({0x02,0xbc,0x90,0,0xb0});
    t.rejects({0x04,0xbc,0x59,0,0x02,0x2e,0xe9});
    t.rejects({0x04,0xbc,0x6e,0,0x04,0x2f,0xea});
    t.rejects({0x04,0xbc,0x90,0,0x03,0x2f,0xea});
    t.rejects({0x11,0,0xff,0x7f,0x59,0xc5,2,0,0x59,0,0xb0});
}

void initialization() {
    Example t;
    auto &cls = t.vm.program.classes[Example::base];
    cls.clinit = 240;
    cls.methods.push_back({Example::base, 240, memberHash("<clinit>", "()V"), 8, 0, 304});
    t.put(304, {2,0,0,0,0,0, 0x0a,0xf4,172,0,0xb1});
    t.check({0xf3,0,172,0,0xea}, {1,0});
    t.check({0x09,0xf4,172,0,0xbb,0,116,0,0x57,0xf3,172,0,0xea}, {0,0});
}

void members() {
    Example t;
    t.check({0xbb,0,120,0,0xc1,0,0x99,0,116,0,0xe9}, 1);
    t.check({0x01,0xc1,0x99,0,116,0,0xe9}, 0);
    const Word h = t.vm.allocate(Example::child);
    t.check({0x2a,0xee,128,0,0xe9}, 2, {h});
    t.check({0x2a,0xf0,128,0,0xe9}, 1, {h});
    t.check({0x2a,0xef,204,0,0xe9}, 1, {h});
    t.check({0x2a,0xed,204,0,0xe9}, 1, {h});
    t.check({0x2a,0xc0,0x99,0,116,0,0xb0}, h, {h});
    t.check({0x08,0x05,0xf1,0,216,0,0xe9}, 3);
    t.check({0x05,0x08,0xf2,0,144,0,0xe9}, Word(-3));
    t.check({0x2a,0x02,0xf6,0,160,0,0x2a,0xf9,136,0,0xe9}, 255, {h});
    t.check({0x2a,0x05,0xfa,0,136,0,0x2a,0xf5,160,0,0xe9}, 2, {h});
    t.check({0xdb,0xf4,172,0,0xf7,0,152,0,0xea}, {42,73}, {42,73});
    t.check({0xdb,0xf8,152,0,0xf3,0,172,0,0xea}, {93,18}, {93,18});
    t.put(96, {3,0,'A',0,'B'});
    const Buffer literal{0xd0,0,96,0,0xb0};
    const Word s = t.run(literal).lo;
    require(t.vm.object(s).text == std::string("A\0B", 3) && t.run(literal).lo != s,
            "Incorrect ExEn literal");

    // A callee throws. The caller's return PC is exactly the inclusive end.
    t.put(58, {2,0,1,0,96,0, 0x08,0x2a,0xf1,0,228,0,0xb1,0x57,0xe9});
    t.put(96, {1,0, 66,0,70,0,71,0,116,0});
    t.vm.budget = 20;
    t.entry.args = 1;
    require(t.vm.execute(t.entry, Words{h}).lo == 5, "ExEn exception propagation");
}

void invalid() {
    Example t;
    t.rejects({0x04,0x03,0x6c,0xe9});
    t.rejects({0xff,0xb1});
    t.rejects({0x57,0xb1});
    t.rejects({0x0a,0x0a,0x0a,0x0a,0x59,0xb1});
    t.rejects({0xd7,5,0xea});
    t.rejects({0xa7,0,0xff,0xff});
    t.rejects({0x03,0xaa,64,0,0,0,0,128,0xff,0xff,0xff,127});
    t.rejects({0x03,0xcc,64,0,0xff,0xff});
    t.rejects({0x14,0,63,1,0xea});
    t.rejects({0x03,0xc5,0,0,0x59,0,0xb0});
    t.rejects({0x04,0xf1,216,0,0xe9});
    t.rejects({0x09,0xfa,152,0,0xb1});
    t.rejects({0x01,0xee,128,0,0xe9});
    t.vm.program.classes[Example::base].block.resize(67);
    t.rejects({0x11,0,0});
}
} // namespace

int main() {
    arithmetic();
    control();
    arrays();
    initialization();
    members();
    invalid();
    std::cout << "ExEn interpreter checks passed\n";
}
