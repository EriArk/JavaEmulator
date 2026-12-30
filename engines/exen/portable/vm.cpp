// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>
#include <cstdio>

namespace exn {
namespace {
constexpr Word objects = 32768, wordLimit = 4u << 20;
constexpr Word maxDepth = 96;
constexpr Word maxSteps = 2000000;
constexpr Word gameletClass = 14, objectClass = 29, stringClass = 33;
constexpr Word contextSize = 300, tableStart = 0x224, countOffset = 0x21c;
constexpr Word recordSize = 0x260, dataOffset = 0x3c;
constexpr Word staticFlag = 8, nativeFlag = 0x100;

struct Call {
    Word &depth;
    explicit Call(Word &level) : depth(level) {
        require(depth < maxDepth, "ExEn call depth exceeded");
        ++depth;
    }
    ~Call() { --depth; }
};

Word scanRecords(Bytes data, Word id, Word &pos) {
    require(data.size() == 2048 && !u32(data, 0), "Expected a plain ExEn EEPROM");
    const Word count = u16(data, countOffset);
    Word context = 0;
    pos = tableStart;
    for (Word i = 0; i < count; ++i) {
        require(pos + 28 <= data.size(), "Truncated ExEn EEPROM table");
        const Word size = u32(data, pos + 8);
        require(size >= 28 && size <= data.size() - pos, "Invalid ExEn EEPROM record");
        if (u32(data, pos + 12) == id && size >= dataOffset + contextSize && !context)
            context = pos + dataOffset;
        pos += size;
    }
    return context;
}

Word prepareEeprom(State &s, Bytes game) {
    // Each library card owns a copy of the original 2048-byte handset settings.
    // Select its record without disturbing other records from the optional seed.
    auto &data = s.eeprom;
    const Word id = Word(int16_t(u16(game, 4)));
    Word pos;
    if (Word found = scanRecords(data, id, pos)) return found;
    const Word count = u16(data, countOffset);
    require(recordSize <= data.size() - pos, "No room in ExEn EEPROM table");
    std::fill_n(data.begin() + pos, recordSize, 0);
    for (Word n = 0; n < 4; ++n) {
        data[pos + 8 + n] = Byte(recordSize >> (n * 8));
        data[pos + 12 + n] = Byte(id >> (n * 8));
    }
    data[countOffset] = Byte(count + 1);
    data[countOffset + 1] = Byte((count + 1) >> 8);
    return pos + dataOffset;
}
} // namespace

Word VM::eepromContext(Bytes data) const {
    Word end;
    const Word context = scanRecords(data, Word(int16_t(u16(program.game, 4))), end);
    require(context, "Missing ExEn EEPROM record");
    return context;
}

Word VM::reserve(Word type, Word element, size_t count) {
    require(count <= wordLimit - wordsUsed, "ExEn heap exhausted");
    Word handle;
    if (freeHandles.empty()) {
        if (state.heap.empty()) state.heap.emplace_back(); // null
        require(state.heap.size() < objects, "ExEn object limit exceeded");
        handle = Word(state.heap.size());
        state.heap.emplace_back();
    } else {
        handle = freeHandles.back();
        freeHandles.pop_back();
    }
    auto &item = state.heap[handle];
    item.type = type;
    item.element = element;
    item.slots.resize(count);
    wordsUsed += count;
    return handle;
}

Word VM::allocate(Word type) {
    require(type < program.classes.size(), "Unknown ExEn class");
    size_t count = 0;
    for (Word t = type; t != none; t = program.classes.at(t).parent)
        count += program.classes.at(t).slots;
    return reserve(type, 0, count);
}

Word VM::array(Word element, Word count) {
    require(element != 0 && count <= wordLimit, "Invalid ExEn array length");
    return reserve(objectClass, element, element == 0x6e ? count * 2 : count);
}

Word VM::string(std::string_view text) {
    require(text.size() <= 65535, "ExEn string too long");
    const Word ref = allocate(stringClass);
    object(ref).text.assign(text);
    return ref;
}

Object &VM::object(Word ref) {
    require(ref && ref < state.heap.size() && state.heap[ref].type != none, "Invalid ExEn object");
    return state.heap[ref];
}

Object &VM::arrayObject(Word ref) {
    Object &item = object(ref);
    require(item.element != 0, "Expected an ExEn array");
    return item;
}

Word &VM::slot(Word ref, Word owner, Word index) {
    const Object &item = object(ref);
    require(!item.element && owner < program.classes.size() &&
            index < program.classes[owner].slots && program.instance(item.type, owner),
            "Invalid ExEn instance field");
    for (Word t = program.classes[owner].parent; t != none; t = program.classes.at(t).parent)
        index += program.classes.at(t).slots;
    return state.heap[ref].slots.at(index);
}

Word &VM::cell(Word ref, const Field &f, Word extra) {
    require(!extra || (extra == 1 && f.type == 0x6e), "Invalid ExEn field width");
    if (f.flags & staticFlag) {
        initialize(f.owner);
        return state.statics.at(f.owner).at(f.slot + extra);
    }
    return slot(ref, f.owner, f.slot + extra);
}

Word &VM::field(Word ref, Word hash) {
    return cell(ref, program.field(object(ref).type, hash));
}

// Run only between guest callbacks. At this point there are no C++ stack roots.
void VM::collect() {
    Buffer marked(state.heap.size(), 0);
    Words live;
    auto follow = [&](Word ref) {
        if (ref && ref < marked.size() && !marked[ref] && state.heap[ref].type != none) {
            marked[ref] = 1;
            live.push_back(ref);
        }
    };
    follow(state.gamelet);
    for (const auto &c : program.classes) {
        for (const auto &f : c.fields) {
            if ((f.flags & staticFlag) && (f.type == 0x99 || f.type > 255))
                follow(state.statics.at(f.owner).at(f.slot));
        }
    }
    while (!live.empty()) {
        const Word ref = live.back();
        live.pop_back();
        const auto &item = state.heap[ref];
        if (item.element) {
            if (item.element == 0x99 || item.element > 255)
                for (Word val : item.slots) follow(val);
        } else {
            for (Word t = item.type; t != none; t = program.classes.at(t).parent) {
                for (const auto &f : program.classes[t].fields) {
                    if (!(f.flags & staticFlag) && (f.type == 0x99 || f.type > 255))
                        follow(slot(ref, t, f.slot));
                }
            }
        }
    }
    freeHandles.clear();
    wordsUsed = 0;
    for (size_t i = state.heap.size(); i > 1; --i) {
        auto &item = state.heap[i - 1];
        if (!marked[i - 1]) {
            item = Object{};
            freeHandles.push_back(Word(i - 1));
        } else {
            wordsUsed += item.slots.size();
        }
    }
}

void VM::initialize(Word type) {
    if (type == none || state.initialized.at(type)) return;
    const Call guard(depth);
    state.initialized[type] = 1;
    const auto &c = program.classes.at(type);
    initialize(c.parent);
    for (Word i : c.interfaces) initialize(i);
    if (c.clinit) invoke(program.localMethod(type, c.clinit), {});
}

Result VM::invoke(const Method &method, Args args) {
    const Call guard(depth);
    const bool instance = !(method.flags & staticFlag);
    require(args.size() == method.args + instance, "ExEn argument count mismatch");
    if (instance) {
        require(program.instance(object(args.front()).type, method.owner), "ExEn receiver type mismatch");
    }
    initialize(method.owner);
    if (trace) std::fprintf(stderr, "%u call %u:%08x @%04x\n",
                            depth, method.owner, method.hash, method.offset);
    if (method.flags & nativeFlag) {
        require(method.owner < 54, "No game-defined ExEn natives");
        return native(u32(program.classes[method.owner].block, method.code), args);
    }
    require(method.code && !(method.flags & 0x400), "Abstract ExEn method");
    return execute(method, args);
}

Result VM::native(Word index, Args args) {
    if (trace) {
        std::fprintf(stderr, "native %u", index);
        for (Word v : args) std::fprintf(stderr, " %08x", v);
        std::fputc('\n', stderr);
    }
    if (index <= 29 || index == 66 || index == 101 || index == 102 ||
        index == 105 || index == 106 || index == 109)
        return graphics(index, args);
    if (index == 65) return 1; // Both soft keys are available on this profile.
    if (index <= 45) return resource(index, args);
    if (index <= 53) return playfield(index, args);
    if (index >= 67 && index <= 88) return gamelet(index, args);
    if (index >= 89 && index <= 100) return sms(index, args);
    if (index >= 110 && index <= 184) return language(index, args);
    throw Error("Unsupported ExEn native " + std::to_string(index));
}

Result VM::gamelet(Word index, Args args) {
    static constexpr Byte arity[] = {
        0, 0, 0, 0, 0, 3, 1, 1, 0, 2, 1, 2, 2, 2, 1, 2, 1, 1, 1, 1, 1, 2
    };
    require(index >= 67 && index <= 88 && args.size() == arity[index - 67],
            "Invalid ExEn gamelet arguments");
    auto &s = state;
    switch (index) {
    case 67: return 1;
    case 68: return 256;
    case 69: return 8;
    case 70: return s.width;
    case 71: return s.height;
    case 72:
        present(slot(args[0], gameletClass, 1));
        return {};
    case 73:
        s.done = true;
        s.music = {};
        return {};
    case 74:
        throw Error("ExEn game requested an internal exception");
    case 75: return s.now;
    case 76:
        if (int32_t(args[1]) >= 0) {
            s.period = std::clamp(args[1], 10u, 60000u);
            s.timerElapsed = 0;
        }
        return {};
    case 77:
        s.period = s.timerElapsed = 0;
        return {};
    case 78:
        // Offline only. Notify the game after it returns from this callback.
        require(program.instance(object(args[1]).type, 16), "Expected an ExEn Sms");
        ++failedSends;
        return {};
    case 79: case 80: {
        auto &array = arrayObject(args[1]);
        require(array.element == 0x90, "Expected ExEn byte context");
        auto &data = array.slots;
        require(s.context >= tableStart + dataOffset && s.context <= s.eeprom.size() - contextSize,
                "Invalid ExEn EEPROM context");
        for (Word i = 0; i < std::min<size_t>(contextSize, data.size()); ++i) {
            if (index == 79) s.eeprom[s.context + i] = Byte(data[i]);
            else data[i] = Word(int8_t(s.eeprom[s.context + i]));
        }
        if (index == 79) dirty = true;
        return {};
    }
    case 81: return {}; // No haptics in the portable player.
    case 82: {
        const auto &array = arrayObject(args[1]);
        require(array.element == 0x90, "Expected ExEn melody bytes");
        s.music.play(array.slots);
        return {};
    }
    case 83:
        s.music = {};
        return {};
    case 84: {
        Word len = 0;
        while (len < 16 && s.eeprom[0x66 + len] != 0xff && s.eeprom[0x66 + len]) ++len;
        const Word nickname = array(0x55, len);
        std::copy_n(s.eeprom.begin() + 0x66, len, object(nickname).slots.begin());
        return nickname;
    }
    case 86:
        return (Word(int8_t(s.eeprom[4])) << 24) | (Word(int8_t(s.eeprom[5])) << 16) |
               (Word(int8_t(s.eeprom[6])) << 8) | Word(int8_t(s.eeprom[7]));
    case 87: {
        require(args[0], "java.lang.NullPointerException");
        const auto &name = object(args[0]);
        require(name.type == stringClass, "Expected an ExEn property name");
        return name.text == "FrameWork" ? string("V2.00") : 0;
    }
    case 88:
        return 0; // No external requests.
    default:
        throw Error("Unsupported ExEn gamelet service " + std::to_string(index));
    }
}

void VM::finishEvent() {
    if (state.heap.size() > 128 || wordsUsed > 65536) collect();
}

void VM::event(Word hash, Args args) {
    budget = maxSteps;
    invoke(program.method(program.entry, hash), args);
    // V2 SMS_SENT_UNSUCCESSFULLY is zero. Share the event's instruction
    // budget with any retries and never enter a callback recursively.
    while (failedSends && !state.done) {
        --failedSends;
        const std::array status{state.gamelet, 0u};
        invoke(program.method(program.entry, memberHash("onSmsSent", "(I)V")), status);
    }
    failedSends = 0;
    finishEvent();
}

void VM::start() {
    auto &s = state;
    require(s.heap.empty() && s.width && s.height && s.width <= 320 && s.height <= 320,
            "Invalid ExEn startup");
    require(program.entry < program.classes.size() && program.instance(program.entry, gameletClass),
            "No ExEn gamelet");
    s.context = prepareEeprom(s, program.game);
    dirty = true;
    s.lcd.assign(s.width * s.height, 0xff000000u);
    s.initialized.resize(program.classes.size());
    for (const auto &c : program.classes) s.statics.emplace_back(c.statics);
    s.period = 100;
    budget = maxSteps;
    initialize(program.entry);
    s.gamelet = allocate(program.entry);
    const std::array<Word, 1> receiver{s.gamelet};
    invoke(program.localMethod(program.entry, program.classes[program.entry].init), receiver);
    event(memberHash("onInit", "()V"), receiver);
}

void VM::stop() {
    if (state.done) return;
    event(memberHash("onExit", "()V"), std::array{state.gamelet});
    state.music = {};
    state.done = true;
}

void VM::tick(Word ms, Pcm stereo) {
    require(ms <= 60000 && (stereo.empty() || stereo.size() == ms * Melody::samplesPerMs),
            "Invalid ExEn clock interval");
    while (ms && !state.done) {
        // A callback can rearm the timer or replace the melody at this boundary.
        const Word step = state.period ? std::min(ms, state.period - state.timerElapsed) : ms;
        const size_t samples = stereo.empty() ? 0 : step * Melody::samplesPerMs;
        state.music.advance(step, stereo.first(samples));
        stereo = stereo.subspan(samples);
        state.now += step;
        ms -= step;
        if (state.period) {
            state.timerElapsed += step;
            if (state.timerElapsed == state.period) {
                state.timerElapsed = 0;
                const std::array<Word, 1> args{state.gamelet};
                event(memberHash("onTimerTick", "()V"), args);
            }
        }
    }
    std::fill(stereo.begin(), stereo.end(), 0);
}

void VM::key(int code, bool pressed) {
    if (state.done) return;
    const std::array<Word, 2> args{state.gamelet, Word(code)};
    event(memberHash(pressed ? "onKeyPress" : "onKeyRelease", "(I)V"), args);
}
} // namespace exn
