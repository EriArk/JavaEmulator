// SPDX-License-Identifier: GPL-3.0-only
#include "card.h"
#include "thumb.h"
#include <algorithm>
#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <string>

namespace samd {
#ifdef ABYSS_TINY_ARCADE
constexpr u32 origin = 0x10000, width = 96, height = 64, sdPin = 1 << 18;
#else
constexpr u32 origin = 0x4000, width = 160, height = 128, sdPin = 1 << 27;
#endif
static u16 pix[width * height];
static unsigned meta_pixels;
static u8 buttonData;
#ifdef ABYSS_TINY_ARCADE
static u32 portA_out;
#include "../tinyarcade/native/tiny-board.h"
#else
// ST7735, horizontal orientation used by the META SDK.
struct Display {
    u16 x{}, y{}, left{}, top{}, right = width-1, bottom = height-1;
    u8 cmd{}, args[4]{}, index{};
    void send(bool data, u8 value) {
        if (!data) {
            cmd = value; index = 0;
            if (cmd == 0x2c) { x = left; y = top; }
        } else if (cmd == 0x2a || cmd == 0x2b) {
            args[index++] = value;
            if (index == 4) {
                u16 lo = args[0]*256 + args[1], hi = args[2]*256 + args[3];
                if (cmd == 0x2a) { left = lo; right = hi; }
                else { top = lo; bottom = hi; }
                index = 0;
            }
        } else if (cmd == 0x2c) {
            if (!index) { args[0] = value; index = 1; return; }
            index = 0;
            if (x < width && y < height) { pix[y*width + x] = args[0]*256 + value; ++meta_pixels; }
            if (++x > right) { x = left; if (++y > bottom) y = top; }
        }
    }
};
#endif

static u32 get(const u8 *p, unsigned size) {
    if (size == 1) return *p;
    u32 x = p[0] | (p[1] << 8);
    if (size == 4) x |= (p[2] << 16) | (u32(p[3]) << 24);
    return x;
}
static void set(u8 *p, u32 x, unsigned size) {
    p[0] = x;
    if (size > 1) p[1] = x >> 8;
    if (size == 4) { p[2] = x >> 16; p[3] = x >> 24; }
}
static constexpr u32 sram = 0x20000000, port = 0x41004400, dmac = 0x41004800,
                     nvm = 0x41004000, spi = 0x42000800, tc5 = 0x42003400,
                     adc = 0x42004000, dac = 0x42004800, scs = 0xe000e000;

struct Machine;
// Reset the CPU and its on-chip peripherals together. Keep the memory
// arrays and open storage outside this small, assignable part of the board.
struct Controller : Thumb<Machine> {
    bool resetRequested{};
    u8 resetCause{};
    u32 page = ~0u;
    u8 buffer[64]{};
    u32 dir[2]{}, out[2]{}, enabled{}, pending{}, vectorTable = origin;
    u8 priorities[48]{}, response[6]{}, ready[6]{};
    u32 tick{}, reload{}, systick{}, flags{};
    u32 period{}, divider{}, timerMask{}, timerFlags{}, random = 42;
    int sound{}, bias = -1;
    struct Channel {
        u32 desc{}, config{};
        u8 control{}, mask{}, flags{};
        u32 receive{}, remaining{};
    } channels[12];
    unsigned selected{};
    u32 work{};
};

struct Machine final : Controller {
    u8 flash[256*1024]{}, ram[32*1024]{}, regs[3][0x5000]{};
    Card card;
    std::string flashFile;
    bool flashChanged{};
    size_t programLength{};
    u64 clocks{}, nextSample = 1000;
    int16_t *pcm{};
    unsigned samples{};
#ifndef ABYSS_TINY_ARCADE
    Display display;
#endif
#ifdef SAMD_TRACE
    u32 lastIO{}, transfers{}, irqs[48]{}, bytes[6]{}, sdBytes{}, keys{}, audio{};
#endif

    ~Machine() { card.close(); }
    bool boot(const std::string &game, const std::string &saves);
    bool loadVectors();
    void softwareReset();
    bool flush();
    void frame(int16_t *mono);
    void interrupt(unsigned id) { flags |= 1u << id; }
    void service();
    void advance(unsigned cycles);
    void transfer(u32 id);
    void complete(u32 id, u32 src, u32 dst);
    void dmaIRQ();
    void dmaWrite(unsigned off, u32 value);
    u32 dmaRead(unsigned off);
    void transmit(unsigned id, u8 value);
    void systemWrite(u32 off, u32 value, unsigned size);
    u32 systemRead(u32 off, unsigned size);
    void ioWrite(u32 a, u32 x, unsigned size);
    u32 ioRead(u32 a, unsigned size);
    u8 *reg(u32 a) { return &regs[(a >> 24) - 64][a & 65535]; }
    u16 fetch(u32 a) {
        if (a <= sizeof(flash)-2) return get(flash+a, 2);
        if (a-sram <= sizeof(ram)-2) return get(ram+(a-sram), 2);
        stopped = true;
        return 0xbf00;
    }
    u32 load(u32 a, unsigned size) {
        if (a-sram <= sizeof(ram)-size) return get(ram+(a-sram), size);
        if (a <= sizeof(flash)-size) return get(flash+a, size);
        return ioRead(a, size);
    }
    void store(u32 a, u32 x, unsigned size) {
        if (a-sram <= sizeof(ram)-size) set(ram+(a-sram), x, size);
        else if (a <= sizeof(flash)-size) {
            if (a < origin || (a & 63) > 64-size) return;
            if ((a & ~63u) != page) { memset(buffer, 255, 64); page = a & ~63u; }
            set(buffer+(a & 63), x, size);
            if (!(reg(nvm+4)[0] & 128) && (a & 63) + size == 64) program();
        } else ioWrite(a, x, size);
    }
    void program() {
        if (page == ~0u) return;
        for (unsigned i = 0; i < 64; ++i) flash[page+i] &= buffer[i];
        page = ~0u; flashChanged = true;
    }
};

void Machine::transmit(unsigned id, u8 value) {
    ready[id] = 4;
    response[id] = 255;
#ifdef SAMD_TRACE
    ++bytes[id];
#endif
#ifdef ABYSS_TINY_ARCADE
    if (id == 4) { portA_out = out[0]; tiny_display(value); }
    if (id != 1) return;
#else
    if (id != 4) return;
    if (!(out[1] & (1 << 22))) { display.send(out[1] & (1 << 23), value); return; }
    if (!(out[1] & 8)) {
        response[id] = buttonData;
#ifdef SAMD_TRACE
        ++keys;
#endif
        return;
    }
#endif
    if (!(out[0] & sdPin)) {
        response[id] = card.transfer(value);
#ifdef SAMD_TRACE
        ++sdBytes;
#endif
    }
}

// The display library uses linked descriptors and suspends at the end of
// each scan line. Consume one bounded descriptor at a time, outside MMIO
// writes. A circular list cannot recursively invoke the DMA controller.
void Machine::transfer(u32 id) {
    Channel &ch = channels[id];
    work &= ~(1u << id);
    u32 a = ch.desc;
    if (a-sram > sizeof(ram)-16 || (a & 15)) { ch.flags |= 1; dmaIRQ(); return; }
    u32 ctrl = load(a, 2), count = load(a+2, 2), bytes = 1u << (ctrl >> 8 & 3);
    u32 src = load(a+4, 4), dst = load(a+8, 4);
    bool incS = ctrl & 1024, incD = ctrl & 2048;
    if (incS) src -= bytes*count;
    if (incD) dst -= bytes*count;
    constexpr u32 data = spi + 0x1028;
    u32 length = bytes * (incD ? count : 1);
    bool send = dst == data && !incD;
    if (!(ctrl & 1) || bytes > 4 || !count || length > sizeof(ram) ||
        (!send && dst-sram > sizeof(ram)-length)) {
        ch.flags |= 1;
        dmaIRQ();
        return;
    }
    // A receive descriptor is armed first. Bytes arrive only when its
    // partner clocks the SPI bus. A read cannot repeat the last byte.
    if (src == data && !incS && !send && bytes == 1) {
        ch.receive = dst;
        ch.remaining = count;
        return;
    }
    for (unsigned i = 0; i < count; ++i) {
        store(dst, load(src, bytes), bytes);
        if (send) {
            for (unsigned j = 0; j < 12; ++j) {
                Channel &rx = channels[j];
                if (!rx.remaining) continue;
                store(rx.receive, load(data, 1), 1);
                if (load(rx.desc, 2) & 2048) ++rx.receive;
                if (!--rx.remaining) complete(j, data, rx.receive);
                break;
            }
        }
        if (incS) src += bytes;
        if (incD) dst += bytes;
    }
    complete(id, src, dst);
    advance(count * 2);
}
void Machine::complete(u32 id, u32 src, u32 dst) {
    Channel &ch = channels[id];
    u32 ctrl = load(ch.desc, 2), next = load(ch.desc+12, 4);
    u32 wb = get(reg(dmac+0x38), 4) + 16*id;
    if (wb-sram <= sizeof(ram)-16) {
        store(wb, ctrl & ~1u, 4);
        store(wb+4, src, 4); store(wb+8, dst, 4); store(wb+12, next, 4);
    }
    ch.desc = next;
    if (!next) ch.control &= ~2;
    if (!next || (ctrl & 8)) ch.flags |= 2;
    if (ctrl & 16) ch.flags |= 4;
    else if (next) work |= 1u << id;
#ifdef SAMD_TRACE
    ++transfers;
#endif
    dmaIRQ();
}
void Machine::dmaIRQ() {
    if (dmaRead(0x24)) pending |= 1u << 6;
}
u32 Machine::dmaRead(unsigned off) {
    Channel &ch = channels[selected];
    switch (off) {
    case 0x20:
        for (unsigned i = 0; i < 12; ++i)
            if (channels[i].flags & channels[i].mask) return i | ((channels[i].flags & channels[i].mask) << 8);
        return 0;
    case 0x24: {
        u32 bits = 0;
        for (unsigned i = 0; i < 12; ++i) if (channels[i].flags & channels[i].mask) bits |= 1u << i;
        return bits;
    }
    case 0x28: case 0x2c: return work;
    case 0x3f: return selected;
    case 0x40: return ch.control;
    case 0x44: return ch.config;
    case 0x4c: case 0x4d: return ch.mask;
    case 0x4e: return ch.flags;
    default: return 0;
    }
}
void Machine::dmaWrite(unsigned off, u32 value) {
    Channel &ch = channels[selected];
    switch (off) {
    case 0x10: work |= value & 0xfff; break;
    case 0x3f: selected = value % 12; break;
    case 0x40:
        if (value & 1) ch = Channel{};
        ch.control = value & ~1;
        ch.remaining = 0;
        if (value & 2) {
            ch.desc = get(reg(dmac+0x34), 4) + selected*16;
            work |= 1u << selected;
        } else work &= ~(1u << selected);
        break;
    case 0x44:
        ch.config = value & 0x00ffffff;
        if ((value >> 24 & 3) == 2 && (ch.control & 2)) work |= 1u << selected;
        break;
    case 0x4c: ch.mask &= ~value; break;
    case 0x4d: ch.mask |= value; break;
    case 0x4e: ch.flags &= ~value; dmaIRQ(); break;
    }
}

u32 Machine::systemRead(u32 off, unsigned size) {
    switch (off) {
    case 0x10: { u32 x = systick; systick &= 7; return x; }
    case 0x14: return reload;
    case 0x18: return tick;
    case 0x100: case 0x180: return enabled;
    case 0x200: case 0x280: return pending;
    case 0xd00: return 0x410cc601;
    case 0xd04: return exception | ((flags & 0x8000) << 11);
    case 0xd08: return vectorTable;
    case 0xd0c: return 0xfa050000; // AIRCR.VECTKEYSTAT
    }
    if (off >= 0x400 && off < 0x420 && size <= 0x420-off) return get(priorities+16+(off-0x400), size);
    if (off >= 0xd1c && off < 0xd24 && size <= 0xd24-off) return get(priorities+8+(off-0xd1c), size);
    return 0;
}
void Machine::systemWrite(u32 off, u32 x, unsigned size) {
    switch (off) {
    case 0x10: systick = x & 7; break;
    case 0x14: reload = x & 0xffffff; break;
    case 0x18: tick = 0; systick &= 7; break;
    case 0x100: enabled |= x; break;
    case 0x180: enabled &= ~x; break;
    case 0x200: pending |= x; break;
    case 0x280: pending &= ~x; break;
    case 0xd04:
        if (x & (1 << 25)) flags &= ~(1u << 15);
        if (x & (1 << 26)) interrupt(15);
        if (x & (1 << 27)) flags &= ~(1u << 14);
        if (x & (1 << 28)) interrupt(14);
        break;
    case 0xd08: vectorTable = x & ~127u; break;
    case 0xd0c: // AIRCR.SYSRESETREQ requires a keyed, privileged word write.
        if (size == 4 && (x >> 16) == 0x05fa && (x & 4) && (exception || !(control & 1)))
            resetRequested = true;
        break;
    }
    if (off >= 0x400 && off < 0x420 && size <= 0x420-off) set(priorities+16+(off-0x400), x, size);
    if (off >= 0xd1c && off < 0xd24 && size <= 0xd24-off) set(priorities+8+(off-0xd1c), x, size);
}

static u32 normalize(u32 a) { return a-0x60000000 < 256 ? port + (a-0x60000000) : a; }
static bool peripheral(u32 a, unsigned size) {
    return a-0x40000000 < 0x03000000 && (a & 0xffffff) <= 0x5000-size;
}
u32 Machine::ioRead(u32 a, unsigned size) {
#ifdef SAMD_TRACE
    lastIO = a;
#endif
    if (a-scs < 4096) return systemRead(a-scs, size);
    a = normalize(a);
    if (!peripheral(a, size)) return 0;
    if (a-port < 256) {
        unsigned i = (a-port)/128, off = a & 127;
        if (off < 32) return off < 16 ? dir[i] : out[i];
        if (off >= 0x20 && off + size <= 0x24) {
            u32 pins = out[i] | ~dir[i];
#ifdef ABYSS_TINY_ARCADE
#ifdef SAMD_TRACE
            ++keys;
#endif
            pins &= tiny_inputs(i);
#endif
            // PORT.IN is little-endian. Tiny Arcade's A and B are in
            // the high byte of group A, even on a byte or halfword read.
            pins >>= (off - 0x20) * 8;
            return size == 1 ? u8(pins) : size == 2 ? u16(pins) : pins;
        }
    }
    if (a-spi < 6*1024) {
        unsigned id = (a-spi)/1024;
        switch (a & 1023) {
        case 0x18: return 3 | ready[id];
        case 0x28: ready[id] = 0; return response[id];
        }
    }
    if (a-dmac >= 32 && a-dmac < 80 && !(a-dmac >= 52 && a-dmac < 60)) return dmaRead(a-dmac);
    switch (a) {
    case 0x40000438: return resetCause; // PM.RCAUSE
    case 0x4000080c: return 0xfe; // oscillator locks and DFLL ready
    case 0x40000c01: return 0; // GCLK synchronized
    case 0x41002018: return 0x10010005; // D21G18A
    case nvm+8: return 4096 | (3u << 16);
    case nvm+0x14: return 1;
    case tc5+0xc: case tc5+0xd: return timerMask;
    case tc5+0xe: return timerFlags;
    case adc+0x18: return 1;
    case adc+0x1a:
#ifdef ABYSS_TINY_ARCADE
#ifdef SAMD_TRACE
        ++keys;
#endif
        return tiny_adc();
#else
        random = 1664525u * random + 1013904223u;
        return random >> 22;
#endif
    }
    return get(reg(a), size);
}
void Machine::ioWrite(u32 a, u32 x, unsigned size) {
    if (size == 1) x &= 255;
    if (size == 2) x &= 65535;
    if (a-scs < 4096) { systemWrite(a-scs, x, size); return; }
    a = normalize(a);
    if (!peripheral(a, size)) return;
    if (a-port < 256 && (a & 127) < 32) {
        unsigned i = (a-port)/128;
        u32 &value = a & 16 ? out[i] : dir[i];
        switch (a & 12) {
        case 0: value = x; break;
        case 4: value &= ~x; break;
        case 8: value |= x; break;
        case 12: value ^= x; break;
        }
        if (!i && (out[0] & sdPin)) card.deselect();
        return;
    }
    if (a-spi < 6*1024 && (a & 1023) == 0x28) {
        transmit((a-spi)/1024, x);
        return;
    }
    if (a-dmac < 80) dmaWrite(a-dmac, x);
    if ((a-spi < 6*1024 && !(a & 1023)) || a == tc5 || a == dmac ||
        a == adc || a == dac || a == 0x40000c00 || a == 0x41005000) x &= ~1u;
    set(reg(a), x, size);
    switch (a) {
    case nvm:
        if ((x & 0xff00) == 0xa500) {
            u32 addr = (get(reg(nvm+0x1c), 4) & 0x3fffff) * 2;
            if ((x & 127) == 2 && addr >= origin && addr < sizeof(flash)) {
                memset(flash + (addr & ~255u), 255, 256);
                flashChanged = true;
            } else if ((x & 127) == 4) program();
            else if ((x & 127) == 0x44) page = ~0u;
        }
        break;
    case tc5: case tc5+0x18: {
        constexpr unsigned divisors[] = {1,2,4,8,16,64,256,1024};
        u32 config = get(reg(tc5), 2);
        period = config & 2 ? (get(reg(tc5+0x18), 2)+1) * divisors[config >> 8 & 7] : 0;
        divider = 0;
        break;
    }
    case tc5+0xc: timerMask &= ~x; break;
    case tc5+0xd: timerMask |= x; break;
    case tc5+0xe: timerFlags &= ~x; break;
    case dac+8: case dac+12:
        sound = x & 1023;
        // The SDK clears DATA before it sets the initial speaker bias.
        if (bias < 0 && sound) bias = sound << 14;
#ifdef SAMD_TRACE
        ++audio;
#endif
        break;
#ifdef ABYSS_TINY_ARCADE
    case adc+0x10: tiny_mux = x & 31; break;
#endif
    }
}

void Machine::service() {
    u64 requests = (u64(pending & enabled) << 16) | flags;
    if (!requests) return;
    sleeping = false;
    if (mask) return;
    unsigned best = 0, level = exception && exception < 48 ? priorities[exception] : 256;
    while (requests) {
        unsigned n = __builtin_ctzll(requests);
        if (priorities[n] < level) { best = n; level = priorities[n]; }
        requests &= requests - 1;
    }
    if (!best) return;
    if (best < 16) flags &= ~(1u << best); else pending &= ~(1u << (best-16));
    u32 address = load(vectorTable + best*4, 4);
    if (!(address & 1)) { stopped = true; return; }
#ifdef SAMD_TRACE
    ++irqs[best];
#endif
    enter(best, address);
}
void Machine::advance(unsigned cycles) {
    clocks += cycles;
    if ((systick & 1) && reload) {
        if (cycles > tick) {
            tick = reload - ((cycles - tick - 1) % (reload + 1));
            systick |= 1u << 16;
            if (systick & 2) interrupt(15);
        } else tick -= cycles;
    }
    if (period && (divider += cycles) >= period) {
        divider %= period;
        timerFlags |= 0x11;
        if (timerMask & timerFlags) pending |= 1u << 20;
    }
    while (samples < 804 && nextSample <= clocks) {
        // The speaker is AC coupled. Some titles park the DAC at zero,
        // others at mid-scale. Both idle levels must yield digital silence.
        int delta = bias < 0 ? 0 : (sound << 14) - bias;
        if (delta) bias += (delta + (delta > 0 ? 383 : -383)) / 384;
        pcm[samples++] = int16_t(std::clamp(delta / 256, -32768, 32767));
        nextSample += 1000;
    }
}

void Machine::frame(int16_t *mono) {
    samples = 0;
    pcm = mono;
    // 48 MHz divided into 804-sample slices. Bound DMA as well as guest
    // instruction execution so malformed circular chains cannot hang JNI.
    unsigned budget = 4096;
    while (samples < 804 && !stopped) {
        if (work && budget) { --budget; transfer(__builtin_ctz(work)); }
        if (flags || (enabled & pending)) service();
        if (!sleeping) step();
        if (resetRequested) {
            // Stop this slice at the instruction boundary. Even a guest
            // that resets on entry can request at most one reset per slice.
            softwareReset();
            break;
        }
        advance(sleeping ? 32 : 3);
    }
    std::fill(mono + samples, mono + 804, 0);
}

bool Machine::loadVectors() {
    r[13] = get(flash+origin, 4);
    u32 reset = get(flash+origin+4, 4);
    if (r[13] <= sram || r[13]-sram > sizeof(ram) || (r[13] & 3) ||
        !(reset & 1) || reset-origin >= programLength) return false;
    r[15] = reset & ~1u;
    return true;
}

void Machine::softwareReset() {
    static_cast<Controller &>(*this) = Controller{};
    memset(regs, 0, sizeof(regs));
    resetCause = 1 << 6; // SYST
    // SRAM survives until the guest startup code initializes its sections.
    // Drop the partial SPI transaction but retain dirty sectors and flash.
    card.deselect();
#ifdef ABYSS_TINY_ARCADE
    tiny_reset();
#endif
    stopped = !loadVectors();
}

bool Machine::boot(const std::string &game, const std::string &saves) {
    auto slash = game.rfind('/');
    if (slash == std::string::npos) return false;
    memset(flash, 255, sizeof(flash));
    FILE *fp = fopen(game.c_str(), "rb");
    if (!fp) return false;
    programLength = fread(flash+origin, 1, sizeof(flash)-origin, fp);
    bool ok = programLength >= 96 && fgetc(fp) == EOF && !ferror(fp);
    fclose(fp);
    if (!ok) return false;
    flashFile = saves + "/flash.bin";
    fp = fopen(flashFile.c_str(), "rb");
    if (fp) {
        ok = fread(flash, 1, sizeof(flash), fp) == sizeof(flash) && fgetc(fp) == EOF && !ferror(fp);
        fclose(fp);
        if (!ok) return false;
    } else if (errno != ENOENT) return false;
    if (!loadVectors()) return false;
    if (!card.open(game.substr(0, slash) + "/sd", saves + "/sd.img")) return false;
    memset(pix, 0, sizeof(pix));
    meta_pixels = 0;
    buttonData = 255;
#ifdef ABYSS_TINY_ARCADE
    tiny_reset();
#endif
    return true;
}
bool Machine::flush() {
    if (!card.flush() || (flashChanged && !replaceFile(flashFile, flash, sizeof(flash)))) return false;
    flashChanged = false;
    return true;
}

static std::unique_ptr<Machine> machine;
extern "C" bool meta_open(const char *game, const char *saves) {
    if (!game || !saves || machine) return false;
    try {
        auto next = std::make_unique<Machine>();
        if (!next->boot(game, saves)) return false;
        machine = std::move(next);
        return true;
    } catch (...) { return false; }
}
extern "C" bool meta_flush() {
    try { return !machine || machine->flush(); } catch (...) { return false; }
}
extern "C" void meta_close() { machine.reset(); }
extern "C" const u16 *meta_frame(u8 held, int16_t *mono) {
    buttonData = u8(~held);
    unsigned before = meta_pixels;
    if (machine) machine->frame(mono);
    else std::fill_n(mono, 804, 0);
    return before != meta_pixels ? pix : nullptr;
}
} // namespace samd
