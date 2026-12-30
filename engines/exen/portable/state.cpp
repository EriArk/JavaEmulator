// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"
#include "math_state.h"

#include <algorithm>
#include <utility>
#include <zlib.h>

namespace exn {
namespace {
constexpr size_t maxState = 32u << 20;
constexpr Word prototype = 0x31505845; // EXP1 had no sound position or timer fraction.
constexpr Word version = 0x32505845;   // EXP2, separate from the Handyplay format

Word checksum(Bytes bytes) {
    return Word(crc32(0, bytes.data(), static_cast<uInt>(bytes.size())));
}

struct Writer {
    Buffer data;
    void word(Word value) {
        require(data.size() <= maxState - 4, "ExEn state too large");
        for (unsigned i = 0; i < 32; i += 8) data.push_back(Byte(value >> i));
    }
    void bytes(Bytes bytes) {
        word(Word(bytes.size()));
        require(bytes.size() <= maxState - data.size(), "ExEn state too large");
        data.insert(data.end(), bytes.begin(), bytes.end());
    }
    void words(Args values) {
        word(Word(values.size()));
        for (Word value : values) word(value);
    }
};

struct Reader {
    Bytes rest;
    Word word() {
        Word value = u32(rest, 0);
        rest = rest.subspan(4);
        return value;
    }
    bool flag() {
        const Word value = word();
        require(value <= 1, "Invalid ExEn state flag");
        return value != 0;
    }
    Bytes bytes(size_t limit) {
        const Word count = word();
        require(count <= limit, "Oversized ExEn state data");
        auto data = part(rest, 0, count);
        rest = rest.subspan(count);
        return data;
    }
    Words words(size_t limit) {
        const Word count = word();
        require(count <= limit && count <= rest.size() / 4, "Invalid ExEn state array");
        Words data(count);
        for (Word &value : data) value = word();
        return data;
    }
};
} // namespace

Buffer VM::save() const {
    require(depth == 0 && !state.done && state.gamelet, "ExEn checkpoint outside game");
    Writer out;
    out.word(version);
    out.word(checksum(program.game));
    out.word(checksum(program.system));
    out.word(state.width);
    out.word(state.height);
    out.word(state.gamelet);
    out.word(state.now);
    out.word(state.period);
    out.word(state.seed);
    out.word(state.context);
    out.bytes(state.eeprom);
    out.words(state.lcd);
    out.bytes(state.initialized);
    for (const auto &values : state.statics) out.words(values);
    out.word(Word(state.heap.size()));
    for (const auto &item : state.heap) {
        out.word(item.type);
        if (item.type == none) continue;
        out.word(item.element);
        out.words(item.slots);
        out.bytes({reinterpret_cast<const Byte *>(item.text.data()), item.text.size()});
        out.word(item.auxiliary);
        const auto &image = item.image;
        out.word(image.width);
        out.word(image.height);
        out.word(image.depth);
        out.word(image.transparent);
        out.word(image.alpha);
        out.bytes(image.pixels);
        out.words(image.palette);
    }
    out.word(state.timerElapsed);
    out.word(state.speedRemainder);
    const auto &music = state.music;
    music.validate();
    out.bytes(music.data);
    out.word(music.cursor);
    out.word(music.remaining);
    out.word(music.note);
    out.word(music.phase);
    out.word(music.tempo);
    out.word(music.volume);
    out.word(music.balance);
    out.word(checksum(out.data));
    return std::move(out.data);
}

void VM::restore(Bytes encoded, const std::function<void(const State &)> &beforeCommit) {
    require(!depth && state.gamelet && encoded.size() >= 8 && encoded.size() <= maxState,
            "Invalid ExEn checkpoint");
    const auto body = encoded.first(encoded.size() - 4);
    Reader in{body};
    const Word format = in.word();
    require(u32(encoded, body.size()) == checksum(body) &&
            (format == version || format == prototype) &&
            in.word() == checksum(program.game) && in.word() == checksum(program.system),
            "Wrong ExEn checkpoint or firmware");
    State next;
    next.width = in.word();
    next.height = in.word();
    require(next.width == state.width && next.height == state.height, "ExEn display size changed");
    next.gamelet = in.word();
    next.now = in.word();
    next.period = in.word();
    require(!next.period || (next.period >= 10 && next.period <= 60000), "Invalid ExEn timer");
    next.seed = in.word();
    next.context = in.word();
    auto eeprom = in.bytes(next.eeprom.size());
    require(next.context == eepromContext(eeprom),
            "Invalid ExEn EEPROM record");
    std::copy(eeprom.begin(), eeprom.end(), next.eeprom.begin());
    next.lcd = in.words(state.lcd.size());
    require(next.lcd.size() == state.lcd.size(), "Truncated ExEn LCD");
    const auto &classes = program.classes;
    auto initialized = in.bytes(classes.size());
    require(initialized.size() == classes.size() &&
            std::all_of(initialized.begin(), initialized.end(), [](Byte flag) { return flag <= 1; }),
            "Invalid ExEn class flags");
    next.initialized.assign(initialized.begin(), initialized.end());
    for (size_t i = 0; i < classes.size(); ++i) {
        const size_t declared = classes[i].statics;
        auto slots = in.words(declared + (i == mathClass ? mathStateWords : 0));
        // Before the first Math call a valid checkpoint contains only the declared fields.
        require(slots.size() == declared ||
                (i == mathClass && slots.size() == declared + mathStateWords &&
                 std::int32_t(slots[declared]) > 0), "Invalid ExEn static fields");
        next.statics.push_back(std::move(slots));
    }
    const Word count = in.word();
    require(count > 1 && count <= 32768, "Invalid ExEn heap length");
    size_t remaining = 4u << 20, pixelBudget = 16u << 20;
    Words holes;
    for (Word i = 0; i < count; ++i) {
        auto &item = next.heap.emplace_back();
        item.type = in.word();
        if (item.type == none) {
            if (i) holes.push_back(i);
            continue;
        }
        require(i && item.type < classes.size(), "Invalid ExEn object class");
        item.element = in.word();
        item.slots = in.words(remaining);
        remaining -= item.slots.size();
        if (item.element) {
            require(item.type == 29 && (item.element != 0x6e || item.slots.size() % 2 == 0),
                    "Invalid ExEn array class");
        } else {
            size_t slots = 0;
            for (Word t = item.type; t != none; t = classes[t].parent) slots += classes[t].slots;
            require(slots == item.slots.size(), "Invalid ExEn instance length");
        }
        auto text = in.bytes(65535);
        item.text.assign(reinterpret_cast<const char *>(text.data()), text.size());
        item.auxiliary = in.word();
        auto &image = item.image;
        image.width = in.word();
        image.height = in.word();
        image.depth = in.word();
        image.transparent = in.word();
        image.alpha = in.flag();
        auto pixels = in.bytes(std::min<size_t>(1u << 20, pixelBudget));
        pixelBudget -= pixels.size();
        require(image.width <= 4096 && image.height <= 4096 &&
                image.width * image.height == pixels.size() &&
                ((!image.width && !image.height) ||
                 (image.width && image.height && (image.depth == 4 || image.depth == 8))),
                "Invalid ExEn image dimensions");
        image.pixels.assign(pixels.begin(), pixels.end());
        image.palette = in.words(256);
    }
    if (format == version) {
        next.timerElapsed = in.word();
        require(next.period ? next.timerElapsed < next.period : !next.timerElapsed,
                "Invalid ExEn timer position");
        next.speedRemainder = in.word();
        require(next.speedRemainder < 100, "Invalid ExEn clock fraction");
        auto &music = next.music;
        const auto data = in.bytes(UINT16_MAX);
        music.data.assign(data.begin(), data.end());
        music.cursor = in.word();
        music.remaining = in.word();
        music.note = in.word();
        music.phase = in.word();
        music.tempo = in.word();
        music.volume = in.word();
        music.balance = in.word();
        music.validate();
    }
    require(in.rest.empty() && next.gamelet && next.gamelet < count &&
            next.heap[next.gamelet].type == program.entry, "Invalid ExEn root");
    std::reverse(holes.begin(), holes.end());
    if (beforeCommit) beforeCommit(next);
    state = std::move(next);
    freeHandles = std::move(holes);
    wordsUsed = (4u << 20) - remaining;
    dirty = presented = true;
}
} // namespace exn
