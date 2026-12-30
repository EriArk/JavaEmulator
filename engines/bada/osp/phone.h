// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "program.h"
#include <array>
#include <cstdio>
#include <cstring>
#include <map>
#include <memory>
#include <string_view>

namespace wave {
constexpr unsigned width = 800, height = 480;
using Args = std::array<u32, 12>;
class Cpu;
class Surface;
class Drive;

class Phone {
public:
    explicit Phone(const std::string& binary, const std::string& resources, const std::string& saves);
    ~Phone();
    bool frame(u32* pixels);
    void touch(unsigned type, int x, int y, unsigned contact = 0);
    bool has_keyboard() const;
    void key(unsigned value, bool down);
    void stop();

    // Every pointer from the guest, including stack arguments, is checked here.
    static constexpr u32 base = Program::base, gate = Program::limit, ram_end = 0x6100000;
    bool valid(u32 addr, size_t size) const {
        return addr >= base && addr < ram_end && size <= ram_end - addr;
    }
    u8* memory(u32 addr, size_t size) {
        if (!valid(addr, size)) throw std::runtime_error("Invalid OSP memory address");
        return ram.data() + (addr - base);
    }
    template<class T = u32> T read(u32 addr) {
        T value;
        memcpy(&value, memory(addr, sizeof(T)), sizeof(T));
        return value;
    }
    template<class T = u32> void write(u32 addr, T value) {
        memcpy(memory(addr, sizeof(T)), &value, sizeof(T));
    }
    std::string_view string(u32 addr, u32 limit = 1024 * 1024);
    u32 allocate(u64 size);
    void release(u32 addr);
    float floating(const Args& a, unsigned n);
    u32 result(float value);
    u32 result(double value);

    bool hard_float() const { return image.hard_float; }
    u64 time() const { return millis; }
    u64 presented() const { return frames; }
    bool finished() const { return exited; }

private:
    friend class Cpu;
    Program image;
    std::vector<u8> ram;
    std::unique_ptr<Cpu> cpu;
    std::unique_ptr<Surface> display;
    std::unique_ptr<Drive> drive;
    std::map<u32, u32> heap;
    u32 newlib = 0, registry = 0, application = 0, factory = 0, worker = 0;
    u32 vtable = 0, form = 0, touch_control = 0, listener = 0, point = 0, event = 0, app_frame = 0;
    u64 millis = 1000, frames = 0;
    bool exited = false, swapped = false, stopped = false;
    void link();
    u32 data_symbol(std::string_view name);
    void jump(u32 pc, u32 stack, u32 a, u32 b, u32 c, u32 d);
    u32 invoke(u32 pc, u32 a = 0, u32 b = 0, u32 c = 0, u32 d = 0);
    bool execute(bool until_swap);
    u32 dispatch(std::string_view name, const Args& args);
    std::string_view bounded_string(u32 addr, u32 count);
    u32 runtime(std::string_view name, const Args& args);
    u32 stream(std::string_view name, const Args& args);
    u32 formatted(std::string_view name, const Args& args);
};
} // namespace wave
