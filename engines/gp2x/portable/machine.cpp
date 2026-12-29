// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
#include <exception>
namespace gph {
std::unique_ptr<Guest> guest;
static std::string lastError;

void Guest::fail(const std::string &reason) {
    if (!stopped) error = reason;
    stopped = true;
    arm_suspend();
}

U Guest::read(U address, U width) {
    if (valid(address, width)) return little(at(address), width);
    fail("ARM program read outside guest memory");
    return 0;
}
void Guest::write(U address, U value, U width) {
    if (valid(address, width)) {
        std::memcpy(at(address), &value, width);
        if (address==Blitter+52 && (value&1) && model==F100) blitter();
    }
    else fail("ARM program wrote outside guest memory");
}
U Guest::alloc(U bytes) {
    if (s.blockCount==MaxBlocks || bytes>s.limit) return 0;
    bytes=(std::max(bytes,1u)+7)&~7u;
    U address=s.heap;
    U slot=0;
    while (slot<s.blockCount && address+bytes>s.blocks[slot].address) {
        auto &block=s.blocks[slot++];
        address=block.address+block.bytes;
    }
    if (address>s.limit || bytes>s.limit-address) return 0;
    auto *p=s.blocks+slot;
    std::memmove(p+1,p,(s.blockCount-slot)*sizeof(Block));
    ++s.blockCount;
    *p={address,bytes};
    std::memset(at(address),0,bytes);
    return address;
}
void Guest::release(U address) {
    for (U i=0;i<s.blockCount;++i) if (s.blocks[i].address==address) {
        std::memmove(s.blocks+i,s.blocks+i+1,(--s.blockCount-i)*sizeof(Block));
        s.blocks[s.blockCount]={};
        return;
    }
}
std::string Guest::stringAt(U address, U max) {
    if (!valid(address,1)) return {};
    const char *begin = reinterpret_cast<const char*>(at(address));
    auto end = static_cast<const char*>(std::memchr(begin, 0, std::min(max,RamEnd - address)));
    return end ? std::string(begin, end) : std::string();
}
U Guest::copyString(U dest, Name str, U cap) {
    if (cap && valid(dest,cap)) {
        size_t n = std::min<size_t>(str.size(), cap - 1);
        std::memcpy(at(dest),str.data(),n);
        at(dest)[n] = 0;
    }
    return str.size();
}
void Guest::sleepMicros(U micros) {
    // Accumulate sub-frame waits instead of rounding every 1 ms poll up
    // to a full frame. Screen presentation itself already yields once.
    s.sleepFraction+=std::min(micros,10000000u)*60;
    U frames=s.sleepFraction/1000000;
    s.sleepFraction%=1000000;
    if (frames) yield(frames-1);
}
void Guest::yield(U delay) {
    if (inCallback) { fail("Unexpected wait inside ARM music callback"); return; }
    s.delay = std::min(delay, 600u);
    s.resume = arm_registers()[14];
    arm_suspend();
}
}
using namespace gph;
bool gph_open(const char *pack, const char *saves) {
    if (guest || !pack || !saves) return false;
    lastError.clear();
    try {
        guest = std::make_unique<Guest>();
        guest->saves = saves;
        if (guest->load(pack) && guest->mount()) return true;
        lastError = guest->error.empty() ? "Unsupported or invalid ARM game" : guest->error;
    } catch (const std::exception &) { lastError = "Could not load ARM game"; }
    guest.reset();
    return false;
}
void gph_close() {
    if (guest) {
        if (!gph_flush()) lastError="Could not save game files";
        else lastError=guest->error;
        guest.reset();
    }
}
const char *gph_error() { return guest ? guest->error.c_str() : lastError.c_str(); }
bool gph_done() { return !guest || guest->stopped; }
bool gph_screen(U *screen) {
    if (!guest || !screen || !guest->s.flips) return false;
    std::memcpy(screen,guest->at(Screen),Width*Height*4);
    return true;
}
unsigned gph_presented() { return guest ? guest->s.flips : 0; }

void gph_touch(int x, int y) {
    if (guest) guest->pointer = x >= 0 && y >= 0 ?
        0x80000000u | std::min(x,319) | (std::min(y,239) << 16) : 0;
}
void gph_axes(int x, int y) {
    if (guest) guest->axis = (U(std::clamp(x,-32767,32767)) & 65535) | (U(std::clamp(y,-32767,32767)) << 16);
}
bool gph_frame(U buttons, U *screen, int16_t *pcm) {
    if (!guest || !screen || !pcm || guest->stopped) return false;
    auto &s = guest->s;
    U before = s.flips;
    try {
        guest->held = buttons;
        guest->events();
        ++s.frames;
        s.ticks = uint64_t(s.frames) * 1000 / 60;
        uint64_t micros = uint64_t(s.frames)*1000000/60;
        guest->write(Io+0x1980,U(micros));
        guest->write(Io+0xa00,U(micros*73728/10000));
        guest->write(Io+0x308c,(s.frames&1) << 10,2);
        if (guest->model==F100) {
            guest->write(Io+0x1182,(s.frames&1)<<4,2);
            guest->write(Io+0x1198,0x100|(~s.buttons&255),2);
            guest->write(Io+0x1184,~s.buttons|255,2);
            guest->write(Io+0x1186,0x373b|((~s.buttons>>9)&0x80)|
                         ((~s.buttons>>11)&0x40)|((~s.buttons>>7)&0x800),2);
        }
        if (s.delay) --s.delay;
        else {
            if (s.resume) {
                arm_jump(s.resume);
                s.resume = 0;
            }
            guest->execute();
        }
        if (s.scanout && s.flips==before) guest->hardwareFrame();
        guest->mix(pcm);
        if (before != s.flips) std::memcpy(screen, guest->at(Screen), Width * Height * 4);
    } catch (const std::exception &) { guest->fail("Unable to process guest request"); }
    return before != s.flips;
}
