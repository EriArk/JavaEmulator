// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include "vm.h"

#include <filesystem>

namespace exn {
using Path = std::filesystem::path;

Buffer readGame(const Path &file);

// All calls for a session are serialized by its owner. Paths are chosen by
// the library. No guest string is ever interpreted as a host path.
class Session {
public:
    // Read only while the player owns this session. Values are shared with ExenCore.
    enum class PriorProgress { None = 0, Copied = 1, Separate = 2 };
    PriorProgress priorProgress = PriorProgress::None;
    VM vm;
    const Path directory;

    Session(const Path &game, const Path &saves, const Path &system);
    void button(int id, bool down);
    void pause(bool value);
    void speed(int percent);
    void advance(Word realMs, Pcm stereo);
    bool frame(std::span<Word> argb);
    void checkpoint(bool save);
    void flush();
    void stop();
    bool paused() const { return suspended; }
private:
    bool suspended = false;
    Word held = 0, percent = 100;
    std::vector<std::int16_t> resample;
    void release();
    void persist(const State &state) const;
};
} // namespace exn
