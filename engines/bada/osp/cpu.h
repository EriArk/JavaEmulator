// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "phone.h"
#include <dynarmic/interface/A32/a32.h>
#include <dynarmic/interface/exclusive_monitor.h>

namespace wave {
class Cpu final : public Dynarmic::A32::UserCallbacks {
public:
    explicit Cpu(Phone& phone);
    Phone& p;
    Dynarmic::ExclusiveMonitor monitor{1};
    std::array<u8*, Dynarmic::A32::UserConfig::NUM_PAGE_TABLE_ENTRIES> pages{};
    std::unique_ptr<Dynarmic::A32::Jit> jit;
    u32 service = 0, fault = 0;
    const char* failure = nullptr;
    u64 remaining = 0;

    // JIT callbacks only record errors. Throw from the outer C++ loop.
    void fail(const char* reason, u32 addr) {
        if (!failure) { failure = reason; fault = addr; }
        jit->HaltExecution();
    }
    template<class T> T load(u32 addr) {
        if (p.valid(addr, sizeof(T))) return p.read<T>(addr);
        fail("Invalid OSP read", addr);
        return 0;
    }
    template<class T> void store(u32 addr, T value) {
        if (p.valid(addr, sizeof(T))) p.write<T>(addr, value);
        else fail("Invalid OSP write", addr);
    }
    std::optional<u32> MemoryReadCode(u32 addr) override {
        if (addr >= Phone::gate && addr - Phone::gate < 8 * (p.image.imports.size() + 1))
            return load<u32>(addr);
        if (p.image.executable(addr | 1)) return load<u32>(addr);
        return std::nullopt;
    }
    u8 MemoryRead8(u32 a) override { return load<u8>(a); }
    u16 MemoryRead16(u32 a) override { return load<u16>(a); }
    u32 MemoryRead32(u32 a) override { return load<u32>(a); }
    u64 MemoryRead64(u32 a) override { return load<u64>(a); }
    void MemoryWrite8(u32 a, u8 v) override { store(a, v); }
    void MemoryWrite16(u32 a, u16 v) override { store(a, v); }
    void MemoryWrite32(u32 a, u32 v) override { store(a, v); }
    void MemoryWrite64(u32 a, u64 v) override { store(a, v); }
    void InterpreterFallback(u32 pc, size_t) override { fail("Unsupported ARM instruction", pc); }
    void CallSVC(u32 n) override { service = n; jit->HaltExecution(); }
    void ExceptionRaised(u32 pc, Dynarmic::A32::Exception) override { fail("Guest CPU exception", pc); }
    void AddTicks(u64 n) override { remaining = n < remaining ? remaining - n : 0; }
    u64 GetTicksRemaining() override { return remaining; }
};
} // namespace wave
