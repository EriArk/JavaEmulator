// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

namespace exn {
namespace {

constexpr Word resourceClass = 6, bitmapClass = 7;
constexpr Word startSlot = 0, lengthSlot = 1, cursorSlot = 2, idSlot = 3;

Word number(Bytes data, Word width) {
    if (width == 1) return static_cast<std::int8_t>(data[0]);
    if (width == 2) return static_cast<std::int16_t>(u16(data, 0));
    return u32(data, 0);
}

Word readArray(VM &vm, Word index, Word requested, Word tag, Bytes tail, Word &cursor) {
    const Word count = requested & 0xffff;
    const Word width = Word{1} << (index - 36);
    const Word size = count * width;
    Buffer decoded;
    if (index == 36 && tag == 0x81 && count != 0) {
        if (tail.empty()) return 0;
        decoded = unpack(tail, count);
        require(decoded.size() == count, "Wrong packed ExEn resource length");
        tail = decoded;
    } else if (size > tail.size()) {
        return 0;
    }
    // Packed reads advance by the output size, which can exceed the on-disk length.
    require(size <= UINT32_MAX - cursor, "ExEn resource cursor overflow");
    constexpr Word types[] = {0x90, 0x15, 0x59};
    const Word handle = vm.array(types[index - 36], count);
    auto &values = vm.arrayObject(handle).slots;
    for (Word i = 0; i < count; ++i) values[i] = number(tail.subspan(i * width), width);
    cursor += size;
    return handle;
}

Word readUtf(VM &vm, Bytes tail, Word &cursor) {
    if (tail.size() < 2) return 0;
    const Word length = (Word(tail[0]) << 8) | tail[1];
    if (length > tail.size() - 2) return 0;
    const Bytes encoded = tail.subspan(2, length);

    // Modified UTF-8 encodes UTF-16 units separately, including surrogate pairs.
    // The guest retains the low byte of each unit and an eight-bit count.
    std::array<char, 255> text;
    size_t count = 0;
    size_t pos = 0;
    auto continuation = [&]() -> Word {
        require(pos < length && (encoded[pos] & 0xc0) == 0x80, "Invalid ExEn UTF continuation");
        return encoded[pos++] & 0x3f;
    };
    while (pos < length) {
        Word unit = encoded[pos++];
        if ((unit & 0xe0) == 0xc0) {
            unit = ((unit & 31) << 6) | continuation();
            require(unit == 0 || unit >= 0x80, "Overlong ExEn UTF character");
        } else if ((unit & 0xf0) == 0xe0) {
            unit = ((unit & 15) << 6) | continuation();
            unit = (unit << 6) | continuation();
            require(unit >= 0x800, "Overlong ExEn UTF character");
        } else {
            require(unit < 0x80, "Invalid ExEn UTF character");
        }
        if (count < text.size()) text[count] = static_cast<char>(unit);
        ++count;
    }
    const Word handle = vm.string({text.data(), count & 0xff});
    cursor += 2 + length;
    return handle;
}

Word readString(VM &vm, Bytes tail, Word skip) {
    if (skip > tail.size()) return 0;
    size_t start = 0;
    for (size_t i = 0; i < tail.size(); ++i) {
        if (tail[i] != 0xff) continue;
        if (skip == 0) {
            tail = tail.first(i);
            break;
        }
        --skip;
        start = i + 1;
    }
    if (skip != 0) return 0;
    const size_t length = (tail.size() - start) & 0xff;
    if (!length) return vm.string({});
    return vm.string({reinterpret_cast<const char *>(tail.data() + start), length});
}

Word modulo(Word value, Word count) {
    require(count && count <= INT32_MAX, "Invalid ExEn frame count");
    const auto remainder = static_cast<std::int32_t>(value) % static_cast<std::int32_t>(count);
    return remainder < 0 ? count + remainder : Word(remainder);
}

Word frameIndex(VM &vm, Word handle, Word frame, bool real) {
    const Word sequence = vm.slot(handle, bitmapClass, 6);
    if (sequence) {
        const Object &order = vm.arrayObject(sequence);
        require(order.element == 0x59 && order.slots.size() <= INT32_MAX, "Bad ExEn frame sequence");
        frame = modulo(frame, static_cast<Word>(order.slots.size()));
        if (!real) return frame;
        frame = order.slots[frame];
    }
    return modulo(frame, vm.slot(handle, bitmapClass, 1));
}

void drawFrame(VM &vm, Args args) {
    const Word frame = frameIndex(vm, args[0], args[4], true);
    auto field = [&](Word index) { return vm.slot(args[0], bitmapClass, index); };
    const Word source = field(0);
    const Image &image = vm.object(source).image;
    const Word mask = vm.cell(0, vm.program.field(bitmapClass, memberHash("WITHMASK", "I")));
    const bool masked = (field(4) & mask) != 0;
    const Word sheetWidth = masked ? image.width / 2 : image.width;
    Word x, y, w, h;
    if (const Word coords = field(5)) {
        const Object &rects = vm.arrayObject(coords);
        require(rects.element == 0x15 && frame < rects.slots.size() / 4, "Missing ExEn frame rectangle");
        const size_t pos = size_t(frame) * 4;
        x = rects.slots[pos];
        y = rects.slots[pos + 1];
        w = rects.slots[pos + 2];
        h = rects.slots[pos + 3];
    } else {
        w = field(2);
        h = field(3);
        require(w && w <= sheetWidth && h, "Invalid ExEn frame dimensions");
        const Word columns = sheetWidth / w;
        require(frame / columns < image.height / h, "ExEn frame outside grid");
        x = (frame % columns) * w;
        y = (frame / columns) * h;
    }
    require(w && h && x <= sheetWidth && w <= sheetWidth - x &&
            y <= image.height && h <= image.height - y, "ExEn frame outside image");
    auto blit = [&](Word sx) {
        const Word draw[] = {args[1], source, args[2], args[3], w, h, 0, sx, y, w, h, args[5]};
        vm.graphics(1, draw);
    };
    if (masked) blit(x + sheetWidth);
    blit(x);
}

} // namespace

Result VM::resource(Word index, Args args) {
    require(index >= 30 && index <= 45, "Unknown ExEn resource native");
    if (index == 41) {
        require(args.empty(), "Invalid ExEn resource count arguments");
        return static_cast<Word>(program.resources.size());
    }
    if (index == 43) {
        require(args.size() == 6, "Invalid ExEn bitmap draw arguments");
        drawFrame(*this, args);
        return {};
    }
    const bool parameter = index == 30 || (index >= 36 && index <= 38) || index == 40 || index >= 44;
    require(args.size() == (parameter ? 2u : 1u), "Invalid ExEn resource arguments");
    const Word handle = args[0];
    if (index >= 44) return frameIndex(*this, handle, args[1], index == 45);

    auto field = [&](Word n) -> Word & { return slot(handle, resourceClass, n); };
    if (index == 30) {
        const Word id = args[1];
        require(id < program.resources.size(), "Invalid ExEn resource index");
        const Bytes bytes = program.resource(id);
        // The framework constructor owns _id.
        field(startSlot) = program.resources[id].start;
        field(lengthSlot) = static_cast<Word>(bytes.size());
        field(cursorSlot) = 0;
        return 0;
    }
    const Word id = field(idSlot);
    if (index == 42) return id < program.resources.size() ? program.resources[id].tag : 0;
    require(id < program.resources.size(), "Invalid ExEn resource id");
    const Resource &entry = program.resources[id];
    const Bytes bytes = program.resource(id);
    require(field(startSlot) == entry.start && field(lengthSlot) == bytes.size(),
            "Inconsistent ExEn resource bounds");
    Word &cursor = field(cursorSlot);
    if (cursor > bytes.size()) return 0;
    const Bytes tail = bytes.subspan(cursor);
    if (index == 39) return readUtf(*this, tail, cursor);
    if (index == 40) return readString(*this, tail, args[1]);
    if (index >= 36) return readArray(*this, index, args[1], entry.tag, tail, cursor);

    const Word width = index == 32 ? 4 : index == 33 ? 2 : 1;
    if (tail.size() < width) return 0;
    cursor += width;
    if (index == 31) return tail[0] & 1;
    if (index == 35) return tail[0];
    return number(tail, width);
}

} // namespace exn
