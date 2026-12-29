// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>
#include <cmath>

namespace exn {
namespace {
// EXN note/duration pairs and controls, NATIVES.md section 3.2.
// The even duration indices are dotted notes, the odd ones are powers of two.
constexpr Word longest = 192 * 1875;
Word duration(Word index) {
    return ((index & 1) ? 128u : 192u) >> ((index % 14) / 2);
}

Word pitch(Word note) {
    const double hz = 440.0 * std::exp2((int(note) - 69) / 12.0);
    return Word(std::round(hz * 4294967296.0 / Melody::rate));
}

void nextNote(Melody &m) {
    Word overrideUnits = 0;
    while (m.cursor + 1 < m.data.size()) {
        const Byte op = m.data[m.cursor++], value = m.data[m.cursor++];
        if (!op) break;
        if (op < 128) {
            m.note = op;
            m.remaining = (overrideUnits ? overrideUnits : duration(value)) * (1875 / m.tempo);
            m.phase = 1u << 30; // start the triangle at zero
            return;
        }
        // Use the existing AbyssME interpretation of duration and tempo commands.
        // Skip channel, instrument and unknown commands on this single voice.
        switch (op) {
        case 0x82: overrideUnits = duration(value); break;
        case 0x83: if (value) m.tempo = value; break;
        case 0x84: m.volume = value; break;
        case 0x85: m.balance = value; break;
        }
    }
    m = {};
}
} // namespace

void Melody::play(Args bytes) {
    require(bytes.size() <= UINT16_MAX, "ExEn melody too long");
    *this = {};
    if (bytes.size() < 2) return;
    data.assign(bytes.begin(), bytes.end());
    remaining = 10; // first event on the simulator's minimum timer interval
}

void Melody::validate() const {
    require(data.size() <= UINT16_MAX && cursor <= data.size() && !(cursor & 1) &&
            remaining <= longest && tempo && tempo <= 255 && volume <= 255 && balance <= 255 &&
            note < 128, "Invalid ExEn synthesizer state");
    if (data.empty()) {
        require(!note && !remaining && !cursor, "Invalid stopped ExEn voice");
    } else if (!note) {
        require(!cursor && data.size() >= 2 && remaining && remaining <= 10, "Invalid ExEn lead-in");
    } else {
        require(cursor >= 2 && data[cursor - 2] == note && remaining, "Invalid ExEn note");
    }
}

void Melody::advance(Word ms, Pcm stereo) {
    require(ms <= 60000 && (stereo.empty() || stereo.size() == ms * samplesPerMs),
            "Invalid ExEn PCM interval");
    std::fill(stereo.begin(), stereo.end(), 0);
    while (ms && remaining) {
        const Word interval = std::min(ms, remaining);
        const Word frames = interval * (rate / 1000);
        if (note) {
            const Word step = pitch(note);
            if (stereo.empty() || !volume) {
                phase += step * frames;
            } else {
                // One millisecond of release prevents a hard cut at each note boundary.
                constexpr Word ramp = rate / 1000;
                Word left = remaining * ramp;
                for (Word i = 0; i < frames; ++i, --left) {
                    const int wave = 16384 - std::abs(int(phase >> 16) - 32768);
                    const int sample = wave * int(volume) / 255 * int(std::min(left, ramp)) / int(ramp);
                    stereo[i * 2] = balance <= 128 ? sample : 0;
                    stereo[i * 2 + 1] = balance >= 128 ? sample : 0;
                    phase += step;
                }
            }
        }
        if (!stereo.empty()) stereo = stereo.subspan(2 * frames);
        ms -= interval;
        remaining -= interval;
        if (!remaining) nextNote(*this);
    }
}
} // namespace exn
