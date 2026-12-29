// SPDX-License-Identifier: GPL-3.0-only
// Host-only checks against the patched loader, system calls and thread scheduler.
#include "host.h"
#include "loader.h"
#include "vfs.h"
#include <cassert>
#include <chrono>
#include <cstring>
#include <fstream>

HostConfig g_host;
uint32_t hostMillis() {
    using namespace std::chrono;
    return duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}

int main(int argc, char **argv) {
    assert(argc == 4);
    const bool resume = std::string(argv[3]) == "restore";
    assert(resume || std::string(argv[3]) == "write");
    Emu emu;
    assert(emu.init());
    Loader loader(emu);
    loader.searchPaths.emplace_back(argv[1]);
    assert(!loader.load("truncated.so"));
    assert(!loader.load("wrong-abi.so"));
    assert(!loader.load("missing-null.so"));
    assert(!loader.load("bad-path.so"));
    assert(!loader.load("symlink.so"));
    assert(!loader.load("../App.so"));
    Module *app = loader.load("App.so");
    assert(app && app->base == LIB_BASE && loader.relocateAll());
    const auto tp = loader.setupTls();
    assert(tp && emu.call(0xffff0fe0) == tp);
    const gaddr entry = app->base + 0x100;
    assert(emu.r32(app->base + 0x170) == entry);
    assert(emu.call(entry, {23, 19}) == 42);
    assert(emu.call(entry + 9) == 1000); // Thumb gettid via SVC
    emu.hleTable["nested"] = [entry](Emu &e) {
        auto addend = e.arg(4);
        e.ret(e.call(entry, {e.arg(0), addend}));
    };
    auto nested = emu.addThunk("nested");
    assert(emu.call(nested, {87, 0, 0, 0, 12}) == 99);
    auto child = HEAP_BASE + 0x100;
    assert(emu.call(entry + 16, {0x80000, STACK_BASE + 0x1000, 0, child}) == 1001);
    threads_yield(emu, 4);
    assert(emu.r32(child) == 1001 && emu.call(0xffff0fe0) == tp);
    assert(!emu.exited && emu.reg(13) == STACK_BASE + STACK_SIZE);

    g_vfs.overlay = argv[2];
    const gaddr name = HEAP_BASE, data = HEAP_BASE + 64;
    emu.wstr(name, "/Didj/Data/GameData.bin");
    auto syscall = [&](uint32_t nr, uint32_t a = 0, uint32_t b = 0, uint32_t c = 0) {
        return emu.call(entry + 64, {a, b, c, nr});
    };
    assert(resume == std::ifstream(g_vfs.overlay + "/Didj/Data/GameData.bin").good());
    auto fd = syscall(5, name, resume ? 0 : 0101);
    assert(fd >= 3 && fd < 1024);
    if (resume) {
        assert(syscall(3, fd, data, 4) == 4 && emu.r32(data) == 0xa57123);
    } else {
        emu.w32(data, 0xa57123);
        assert(syscall(4, fd, data, 4) == 4);
    }
    assert(syscall(6, fd) == 0 && !emu.exited);
    assert(!emu.mmapAlloc(0xffffffff));
    if (resume) {
        emu.call(0x80000000); // Unmapped instruction fetch.
    } else {
        emu.w32(THUNK_BASE + 0x200, 0xef000000);
        emu.call(THUNK_BASE + 0x200); // Unallocated service slot.
    }
    assert(emu.exited && emu.exitCode == 139);
    puts(resume ? "Didj overlay restored" : "Didj overlay written");
}
