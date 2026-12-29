// SPDX-License-Identifier: GPL-3.0-only
// Leapster audio register and LFC format references in NOTICE.txt.
#include "hardware.h"

namespace pocket::leap {
namespace {
int expand(Byte encoded) {
    // Companded samples on the legacy mixer have inverted polarity and
    // half the scale of the usual signed 16-bit G.711 representation.
    unsigned bits = encoded ^ 0x55;
    unsigned band = (bits >> 4) & 7;
    int value = 4 + (bits & 15) * 8;
    if (band) value = (value + 128) << (band - 1);
    return bits & 128 ? -value : value;
}

struct Lfc {
    Machine &m;
    Speech &voice;

    unsigned next() {
        unsigned word = m.peek(voice.pointer, 2) & 65535;
        voice.pointer += 2;
        return word;
    }
    int table(unsigned offset) const {
        Word base = (m.s.audio.table << 15) | 0x900;
        return int16_t(m.peek(base + offset, 2));
    }
    void block(double *out, bool pulses) {
        uint64_t data = next();
        if (!pulses) {
            int scale = table(0x840 + ((data >> 7) & 62));
            if (data & 0x2000) scale = -scale;
            unsigned start = 0xf00 + (data & 255) * 64;
            for (unsigned i = 0; i < 32; ++i) out[i] = scale * (table(start + 2 * i) / 32768.0);
            return;
        }
        unsigned mode = voice.mode;
        for (unsigned n = 1; n <= mode + 1; ++n) data |= uint64_t(next()) << (16 * n);
        constexpr unsigned shapes[]{0, 0x180, 0x400};
        unsigned count = 4 + mode * 2;
        unsigned shape = shapes[mode] + 2 * (count - 1) * ((data >> 5) & 63);
        int scale = table(0x780 + 64 * mode + 2 * (data & 31));
        for (unsigned i = 0; i < count; ++i) {
            unsigned sign = i < 6 ? 16 + i : i == 6 ? 47 : 63;
            unsigned shift = !mode ? (i ? 16 + i * 4 : 12)
                                   : (i ? 17 + i * 5 + (i >= 6) : 11);
            unsigned pos = mode ? (data >> shift) & 31 : ((data >> shift) & 15) * 2;
            double gain = i ? table(shape + 2 * (i - 1)) / 32768.0 : 1.0;
            out[pos] += ((data >> sign) & 1 ? -scale : scale) * gain;
        }
    }

    bool decode() {
        if (voice.tail == 2) return false;
        // Each header describes the excitation carried in the next record.
        // Convert the pending reflection coefficients before replacing them.
        double filter[10]{}, excitation[192]{};
        for (unsigned n = 0; n < 10; ++n) {
            double old[10];
            std::copy_n(filter, n, old);
            filter[n] = voice.coefficients[n];
            for (unsigned j = 0; j < n; ++j) filter[j] -= filter[n] * old[n - 1 - j];
        }
        if (voice.tail) ++voice.tail;
        else {
            unsigned flags = next();
            if (flags & 0xf000) return false;
            if (flags & 63) {
                Word bits = next();
                bits |= next() << 16;
                constexpr Byte widths[]{5, 4, 4, 3, 3, 3, 3, 3, 2, 2};
                unsigned offset = 0x880;
                for (unsigned j = 0; j < 10; ++j) {
                    unsigned length = 1u << widths[j];
                    voice.coefficients[j] = table(offset + (bits & (length - 1)) * 2) / 32768.0;
                    offset += 2 * length;
                    bits >>= widths[j];
                }
            }
            for (unsigned j = 0; j < 6; ++j)
                if (voice.mask & (32 >> j)) block(excitation + j * 32, voice.mask & (2048 >> j));
            voice.mask = flags;
            if (flags == 0xfc0) voice.tail = 1;
        }
        for (unsigned i = 0; i < 192; ++i) {
            double sample = excitation[i];
            for (unsigned j = 0; j < 10; ++j) sample += filter[j] * voice.history[j];
            for (unsigned j = 9; j; --j) voice.history[j] = voice.history[j - 1];
            // Keep malformed streams bounded, even with extreme coefficients.
            voice.history[0] = std::clamp(sample, -1048576.0, 1048576.0);
            voice.samples[i] = int16_t(std::clamp(sample, -32768.0, 32767.0));
        }
        voice.phase = 0;
        return true;
    }
};
} // namespace

void Machine::soundWrite(Word reg, Word value, Word mask) {
    Audio &a = s.audio;
    if (reg == 0x2070) {
        unsigned index = value & 7;
        Voice &v = a.voice[index];
        v.playing = (value >> 3) == 16;
        v.phase = index < 5 ? uint64_t(v.start & 65535) << 15 : 0;
        if (v.playing && index == 7) {
            Speech &f = a.speech;
            f = {};
            f.pointer = v.start + 2;
            f.mode = peek(v.start, 2) & 65535;
            f.phase = 192;
            f.skip = 256;
            if (f.mode > 2 || !a.table) { v.playing = 0; f.mode = 0; }
        }
        irq(29);
        return;
    }
    if (reg >= 0x3000 && reg <= 0x300c) {
        Pcm &p = a.pcm[(reg - 0x3000) / 8];
        Word &slot = reg & 4 ? p.base : p.control;
        slot = combine(slot, value, mask);
        p.offset = 0;
        return;
    }
    auto half = [=](Word &word, bool hi) {
        unsigned shift = hi ? 16 : 0;
        word = combine(word, value << shift, (mask & 65535) << shift);
    };
    if (reg == 0x20e0 || reg == 0x20e4) half(a.table, reg == 0x20e4);
    if (reg >= 0x40c4 && reg < 0x4104) half(a.voice[(reg - 0x40c4) / 8].start, reg & 4);
    if (reg >= 0x4104 && reg < 0x413c) half(a.voice[(reg - 0x4104) / 8].end, reg & 4);
    if (reg >= 0x413c && reg < 0x415c) {
        auto &v = a.voice[(reg - 0x413c) / 4].volume;
        v = uint16_t(combine(v, value, mask));
    }
    if (reg >= 0x415c && reg < 0x4170) {
        auto &p = a.voice[(reg - 0x415c) / 4].pitch;
        p = uint16_t(combine(p, value, mask));
    }
}

Word Machine::soundRead(Word reg) const {
    if (reg == 0x2078) {
        Word running = 0;
        for (unsigned i = 0; i < 8; ++i) running |= s.audio.voice[i].playing << ((i + 7) & 7);
        return running;
    }
    if (reg >= 0x3000 && reg <= 0x300c) {
        const Pcm &p = s.audio.pcm[(reg - 0x3000) / 8];
        return reg & 4 ? p.base + p.offset : p.control;
    }
    return 0;
}

int Machine::legacy() {
    int64_t mix = 0;
    Audio &a = s.audio;
    for (unsigned i = 0; i < 7; ++i) {
        Voice &v = a.voice[i];
        if (!v.playing) continue;
        Word addr = v.start + Word(v.phase >> 15);
        if (i < 5) addr = combine(v.start, Word(v.phase >> 15), 65535);
        mix += int64_t(expand(Byte(peek(addr, 1)))) * v.volume;
        if (i < 5) {
            v.phase += v.pitch;
            unsigned end = v.end >> 16, loop = v.end & 65535;
            if ((v.phase >> 15) >= end) {
                if (end < loop + 2) v.playing = 0;
                else v.phase -= uint64_t(end - loop) << 15;
            }
        } else {
            v.phase += 32768;
            if (addr + 1 >= v.end) v.playing = 0;
        }
    }
    auto &f = a.speech;
    auto &speech = a.voice[7];
    while (speech.playing) {
        if (f.phase == 192 && !Lfc{*this, f}.decode()) {
            speech.playing = 0;
            break;
        }
        int x = f.samples[f.phase++];
        if (f.skip) --f.skip;
        else { mix += int64_t(x) * speech.volume; break; }
    }
    return clip(mix / 131072);
}

void Machine::sample() {
    Audio &a = s.audio;
    if (!a.phase) {
        a.previous = a.current;
        a.current = int16_t(legacy());
    }
    int sample = (int(a.previous) * (4 - int(a.phase)) + int(a.current) * int(a.phase)) / 4;
    a.phase = (a.phase + 1) & 3;
    for (unsigned i = 0; i < 2; ++i) {
        Pcm &p = a.pcm[i];
        if (!(p.control & 1)) continue;
        Word addr = (p.base + p.offset) & ~1u;
        if (i) sample = int16_t(peek(addr, 2));
        else if (writable(addr)) write(addr, Word(sample), 2);
        unsigned halfBytes = 2 * (1 + ((p.control >> 8) & 127));
        p.offset = (p.offset + 2) % (2 * halfBytes);
        if (!p.offset || p.offset == halfBytes) {
            s.flags |= 1u << (20 + i);
            pcmInterrupt();
        }
    }
    a.output = int16_t(sample);
}
} // namespace pocket::leap
