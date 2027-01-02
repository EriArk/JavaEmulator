// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "runtime.h"
#include "arm.h"
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <map>
#include <memory>
#include <string>
#include <string_view>
#include <vector>

namespace gph {
using U = uint32_t;
using Bytes = std::vector<uint8_t>;
using Name = std::string_view;
constexpr U Width = 320, Height = 240, Rate = 48000;
constexpr U Vram = 64u << 20, RamEnd = Vram + (32u << 20);
constexpr U VideoBase = 0x02000000, FrameBase = 0x03100000;
constexpr U Blitter = 0x03e20000;
constexpr U AudioBuffer = 0x03df4000, AudioCapacity = 32768;
constexpr U Gate = 0x03c00000, Stack = 0x03fff000;
constexpr U Screen = 0x03d00000;
constexpr U Input = 0x03df0000, Io = 0x03e00000;
enum : U { DeviceFd=70, FrameFd, KeysFd, SoundFd, MixerFd };
constexpr U Service = 0xf0000;
constexpr U BiosExit = Gate;
constexpr U MaxSymbols = 4096;
constexpr U MaxFiles = 2048, MaxSaves = 64, MaxSave = 2u << 20;
constexpr U MaxSaveBytes = 8u << 20;
enum : U { Eof = 1, Writable = 2, Append = 4, Readable = 8 };
bool symbolOk(Name name);
bool pathOk(Name path);
enum Platform : U { F100 = 56, Wiz = 57, Caanoo = 58 };

constexpr U MaxBlocks=4096;
struct Block { U address, bytes; };
struct Member { U index, offset, bytes; };
struct OpenFile { U index, position, flags; };
constexpr U MaxThreads=8, MaxPipes=4, PipeFd=80;
constexpr U ThreadHandles=Input+7168, FinishedHook=Input+7200, ThreadReturn=MaxSymbols+2;
struct Task {
    ArmState cpu, interrupted;
    U active, resume, wake, suspended, signals[2], deliver, returning, interruptedPc;
};
struct Pipe {
    U ends, used;
    uint8_t bytes[4096];
};
struct Event { uint8_t bytes[24]; };
struct Channel { U clip, position, loops, volume; };
struct Sample {
    U rate;
    Bytes raw;
    std::vector<int16_t> stereo;
};
constexpr U MaxAudioData=12u<<20, MaxPCM=24u<<20, MaxSounds=128;
bool decodeSample(std::map<U,Sample> &bank, U id, Bytes raw);
// Only fixed-width guest state belongs here. Open descriptors refer to
// validated member indices, never to host handles or platform pointers.
struct State {
    ArmState cpu;
    U scanout, sleepFraction;
    U dspRate, dspChannels, dspFormat, fragment, queued, dspPhase;
    U heap, limit, mapping, ceiling, brk, screen, resume, frames, flips, delay, random;
    U buttons, mouse, axes, eventCount, ticks;
    U current, actions[64][5];
    U blockCount;
    Block blocks[MaxBlocks];
    Task tasks[MaxThreads];
    Pipe pipes[MaxPipes];
    OpenFile files[64];
    Event events[64];
    Channel channels[17];
    U mixRate, mixChannels, channelCount, hook, hookData, hookRemainder;
};

struct Guest {
    State s{};
    std::unique_ptr<uint8_t,decltype(&std::free)> ram{nullptr, std::free};
    std::unique_ptr<FILE, int(*)(FILE*)> pack{nullptr, fclose};
    std::map<std::string, Member, std::less<>> directory;
    std::vector<std::string> paths, imports;
    std::map<U, Sample> samples;
    std::string saves, error;
    std::vector<std::pair<std::string,Bytes>> changes;
    bool changed = false;
    U model = 0, identity = 0, base = 0;
    bool stopped = false, inCallback = false;
    // Translated input is held outside snapshots. The next poll reconciles
    // held controls with the restored guest input state.
    U held = 0, axis = 0, pointer = 0;

    void fail(const std::string &reason);
    bool load(const char *path);
    bool enterDynamic();
    bool executable(const Bytes &data);
    bool relocate(U dynamic, U length, U bias);
    void initStack(U entry, U programHeaders, U count);

    bool valid(U a, size_t n) const { return a >= 0x1000 && a <= RamEnd && n <= RamEnd - a; }
    uint8_t *at(U a) { return ram.get() + a; }
    U read(U address, U width = 4);
    void write(U address, U value, U width = 4);
    U alloc(U bytes);
    void release(U address);
    std::string stringAt(U address, U max = 4096);
    U copyString(U dest, Name str, U cap);
    U fileIndex(Name path) const;
    Bytes content(U index);
    Bytes resource(U source);
    U openFile(Name name, U flags);
    U fileSize(U index) const;
    U seekFile(U fd, int64_t offset, U whence);
    U transfer(U fd, U data, U count, bool storing);
    U fileCall(Name name, const U *args);
    U semaphore(Name name,U arg);
    U sdlThread(Name name,const U *args);
    bool flush();
    bool mount();
    bool checkpoint(bool save);
    U library(Name name, const U *args);
    U syscall(U id, U *r);
    U threadCall(U number, U *r);
    void execute();
    void suspend(U ticks,bool retry);
    U video(Name name, const U *args);
    U sound(Name name, const U *args);
    U surface(U w, U h, U bpp, U pixelFormat = 0, U pixels = 0);
    void display(U surface);
    void events();
    void mix(int16_t *pcm);
    U mapDevice(U fd, U offset, U length);
    U deviceCommand(U fd, U command, U data);
    void hardwareFrame();
    void blitter();
    void sleepMicros(U micros);
    void yield(U delay = 0);
};
extern std::unique_ptr<Guest> guest;
U writeFile(Guest &game, U fd, const void *data, U count);
inline U little(const uint8_t *p, unsigned n = 4) {
    U v = 0;
    std::memcpy(&v, p, n);
    return v;
}
inline bool starts(Name value, Name prefix) { return value.substr(0, prefix.size()) == prefix; }
}
