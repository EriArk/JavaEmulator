// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include <array>
#include <cstdint>
#include <deque>
#include <functional>
#include <span>
#include <stdexcept>
#include <string>
#include <string_view>
#include <vector>

namespace exn {
using Byte = std::uint8_t;
using Word = std::uint32_t;
using Bytes = std::span<const Byte>;
using Args = std::span<const Word>;
using Words = std::vector<Word>;
using Buffer = std::vector<Byte>;
constexpr Word none = UINT32_MAX;

// A failed host invariant stops the VM. A guest throw can be handled by bytecode.
struct Error : std::runtime_error { using runtime_error::runtime_error; };
struct Thrown { Word object; };
inline void require(bool condition, const char *message) {
    if (!condition) throw Error(message);
}
inline Bytes part(Bytes data, size_t offset, size_t count) {
    require(offset <= data.size() && count <= data.size() - offset, "Truncated ExEn data");
    return data.subspan(offset, count);
}
inline Word u16(Bytes data, size_t offset) {
    const auto b = part(data, offset, 2);
    return b[0] | (Word(b[1]) << 8);
}
inline Word u32(Bytes data, size_t offset) {
    const auto b = part(data, offset, 4);
    return u16(b, 0) | (u16(b, 2) << 16);
}
struct Method {
    Word owner = none, offset = 0, hash = 0, flags = 0, args = 0, code = 0;
};
struct Field {
    Word owner = none, offset = 0, hash = 0, flags = 0, type = 0, slot = 0;
};
struct Class {
    Buffer block;
    std::string name;
    Word hash = 0, parent = none, flags = 0, statics = 0, slots = 0, init = 0, clinit = 0;
    Words interfaces;
    std::vector<Method> methods;
    std::vector<Field> fields;
};
struct Resource { Word start = 0, end = 0, tag = 0; };

struct Program {
    Buffer game, system;
    std::string title;
    Word entry = none;
    std::vector<Resource> resources;
    std::vector<Class> classes;
    void load(Buffer exn, Buffer simulator);
    Bytes resource(Word index) const;
    Word resolve(Word owner, Word offset) const;
    Word lookup(Word hash) const;  // returns none if absent
    bool instance(Word type, Word base) const;
    const Method &method(Word type, Word hash) const;
    const Field &field(Word type, Word hash) const;
    const Method &localMethod(Word type, Word offset) const;
    const Field &localField(Word type, Word offset) const;
};
Word classHash(std::string_view dotted);
Word memberHash(std::string_view name, std::string_view descriptor);
std::vector<Resource> directory(Bytes game);

// Indexed images use one byte per pixel. Palettes and submitted LCDs use 0xAABBGGRR.
struct Image {
    Word width = 0, height = 0, depth = 0;
    Buffer pixels;
    Words palette;
    Word transparent = none;
    bool alpha = false;
};
Buffer unpack(Bytes packed, size_t limit, size_t *used = nullptr);
Image decode(Bytes bytes, Word width, Word height, bool indexed);
Word bitmapDepth(Bytes bytes, bool indexed);
size_t icon(Bytes game, Word *out, size_t capacity);

struct Object {
    Word type = none;   // class number. none marks a vacant handle
    Word element = 0;   // zero for objects, otherwise bytecode array type
    Words slots;        // parent classes first. Arrays use one word per element, two for longs
    std::string text;   // String and StringBuffer contents
    Word auxiliary = 0; // Class index, StringBuffer capacity or Sms bit cursor
    Image image;
};

using Pcm = std::span<std::int16_t>;
struct Melody {
    static constexpr Word rate = 48000, samplesPerMs = 2 * rate / 1000;
    Buffer data;
    Word cursor = 0, remaining = 0, note = 0, phase = 0;
    Word tempo = 120, volume = 128, balance = 128;
    void play(Args bytes);
    void advance(Word ms, Pcm stereo);
    void validate() const;
};

struct State {
    std::deque<Object> heap;
    std::vector<Words> statics;
    Buffer initialized;
    Word gamelet = 0, width = 132, height = 176, now = 0, period = 0, seed = 1;
    Word timerElapsed = 0, speedRemainder = 0, context = 0;
    Melody music;
    std::array<Byte, 2048> eeprom{};
    Words lcd;
    bool done = false;
};

// Words are returned low word first. A void method returns {}.
struct Result {
    Word lo = 0, hi = 0, count = 0;
    Result() = default;
    Result(Word value) : lo(value), count(1) {}
    Result(Word low, Word high) : lo(low), hi(high), count(2) {}
};

class VM {
public:
    Program program;
    State state;
    bool presented = false, dirty = false, trace = false;
    Word budget = 0, depth = 0;
    void start();
    void stop();
    // Advance the guest clock. An empty buffer skips output but keeps audio in sync.
    void tick(Word ms, Pcm stereo = {});
    void key(int code, bool pressed);
    void finishEvent();
    void initialize(Word type);
    Word allocate(Word type);
    Word array(Word element, Word count);
    Word string(std::string_view text);
    Object &object(Word handle);
    Object &arrayObject(Word handle);
    Word &field(Word handle, Word hash);
    Word &slot(Word handle, Word owner, Word index);
    Word &cell(Word handle, const Field &field, Word extra = 0);
    void collect();
    Result invoke(const Method &method, Args args);
    Result execute(const Method &method, Args args);
    Result native(Word index, Args args);
    Result graphics(Word index, Args args);
    Result playfield(Word index, Args args);
    Result resource(Word index, Args args);
    Result language(Word index, Args args);
    Result gamelet(Word index, Args args);
    Result sms(Word index, Args args);
    void present(Word image);
    Buffer save() const;
    void restore(Bytes encoded, const std::function<void(const State &)> &beforeCommit = {});
    Word eepromContext(Bytes bytes) const;
private:
    Word failedSends = 0; // drained within the same host event, before a checkpoint
    void event(Word hash, Args args);
    Word reserve(Word type, Word element, size_t count);
    std::vector<Word> freeHandles;
    size_t wordsUsed = 0;
};

} // namespace exn
