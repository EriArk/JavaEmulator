// SPDX-License-Identifier: GPL-3.0-only
// Local exen.Sms data operations. There is no network or messaging backend.
// V2 field layout and native observations in NATIVES.md sections 2.4 and 3.1.
#include "vm.h"

#include <algorithm>

namespace exn {
namespace {
constexpr Word smsClass = 16;
constexpr Word typeSlot = 7, dataSlot = 2;
constexpr Word receivedBytes = 136, writeLimit = 1069, readLimit = 1120;
constexpr Word blockHeader = 8 + 11;

Word price(VM &vm, Word index) {
    // Five entries end immediately before the gamelet count at 0x21c.
    require(index < 5, "Invalid ExEn tariff index");
    const Bytes config = vm.state.eeprom;
    const Word fixed = u32(config, 0x1a8 + index * 28);
    const Word cents = ((fixed & 0xffff) * 100) >> 16;
    // The V2 formatter has room for three whole digits but just one digit
    // after the optional leading zero. Preserve that guest-visible quirk.
    auto label = std::to_string((fixed >> 16) % 1000) + (cents < 10 ? ".0" : ".");
    label += char('0' + cents % 10);
    label += ' ';
    for (Byte c : config.subspan(0x168, 0x190 - 0x168)) {
        if (!c || c == 0xff) break;
        label += char(c);
    }
    return vm.string(label);
}

struct Message {
    Words &bytes;
    Word &pos, &start, &tag, &length, &used;

    Message(VM &vm, Word ref)
        : bytes(byteArray(vm, vm.slot(ref, smsClass, dataSlot))),
          pos(vm.object(ref).auxiliary), start(vm.slot(ref, smsClass, 3)),
          tag(vm.slot(ref, smsClass, 4)), length(vm.slot(ref, smsClass, 5)),
          used(vm.slot(ref, smsClass, 6)) {
        // The framework allocates 142 bytes. Its cursor at offset 144 in
        // the original native layout cannot fit there. Keep it in the Sms
        // object's serialized auxiliary word and never index past the array.
        require(bytes.size() >= 4 + receivedBytes && pos <= readLimit, "Invalid ExEn SMS buffer");
    }

    static Words &byteArray(VM &vm, Word ref) {
        auto &array = vm.arrayObject(ref);
        require(array.element == 0x90, "Expected ExEn SMS bytes");
        return array.slots;
    }

    void reset() { start = tag = length = used = 0; }

    Word read(Word count) {
        require(count <= 32, "Invalid ExEn SMS read width");
        if (count > readLimit - pos) {
            pos = readLimit;
            return 0;
        }
        Word value = 0;
        for (Word i = 0; i < count; ++i, ++pos) {
            const Word at = 4 + pos / 8;
            // Unused native padding reads as zero, never adjacent heap data.
            const Word byte = at < bytes.size() ? bytes[at] : 0;
            value = (value << 1) | ((byte >> (7 - pos % 8)) & 1);
        }
        return value;
    }

    void write(Word value, Word count) {
        require(count <= 32 && pos + count <= receivedBytes * 8, "Invalid ExEn SMS write");
        for (Word i = 0; i < count; ++i, ++pos) {
            const Word mask = 0x80 >> (pos % 8);
            Word &byte = bytes[4 + pos / 8];
            const bool bit = (value >> (count - 1 - i)) & 1;
            byte = Word(int8_t(bit ? byte | mask : byte & ~mask));
        }
    }

    void create(const VM &vm) {
        std::fill(bytes.begin(), bytes.end(), 0);
        std::copy_n("EXEN", 4, bytes.begin());
        reset();
        pos = 0;
        const Bytes config = vm.state.eeprom;
        write(config[5], 8);
        write(config[7], 8);
        write(u16(vm.program.game, 4), 16);
        for (Byte c : config.subspan(0x1e, 4)) write(c, 8);
        write(0, 20); // no SIM
        write(1, 8);  // English
        write(u16(config, 0x164), 16);
        write(0, 20);
        write(0x60, 8);
        write(0, 11);
    }

    void receive(const Words &source) {
        require(source.size() >= receivedBytes, "Short ExEn SMS input");
        // The argument may be the destination array itself.
        std::copy_backward(source.begin(), source.begin() + receivedBytes,
                           bytes.begin() + 4 + receivedBytes);
        std::fill_n(bytes.begin(), 4, 0);
        std::fill(bytes.begin() + 4 + receivedBytes, bytes.end(), 0);
        pos = 0;
        reset();
    }
};
} // namespace

Result VM::sms(Word index, Args args) {
    static constexpr Byte arity[] = {1, 1, 2, 2, 2, 3, 1, 1, 1, 1, 2, 1};
    require(index >= 89 && index <= 100 && args.size() == arity[index - 89],
            "Invalid ExEn SMS arguments");
    const Word ref = args[0];
    const Word type = slot(ref, smsClass, typeSlot);
    if (index == 89) return {};
    if (index == 100) return price(*this, type);
    Message m(*this, ref);
    switch (index) {
    case 90:
        m.create(*this);
        return {};
    case 91:
        m.receive(Message::byteArray(*this, args[1]));
        return {};
    case 92:
        if (m.pos <= writeLimit) {
            m.reset();
            m.start = m.pos;
            m.tag = Byte(args[1]);
            m.write(m.tag, 8);
            m.write(0, 11);
        }
        return {};
    case 93:
        return m.read(args[1]);
    case 94:
        if (m.pos <= writeLimit) m.write(args[1], std::min(args[2], 8u));
        return {};
    case 95: {
        if (m.start > writeLimit || m.pos < m.start + blockHeader || m.pos > receivedBytes * 8)
            return 0;
        const Word end = m.pos, size = end - m.start - blockHeader;
        m.pos = m.start + 8;
        m.write(size, 11);
        m.pos = end;
        return size;
    }
    case 96: {
        const Word size = m.read(11);
        m.pos = std::min(readLimit, m.pos + size);
        m.reset();
        return {};
    }
    case 97:
        if (m.pos >= readLimit) return none;
        m.start = m.pos;
        m.tag = m.read(8);
        return m.tag;
    case 98:
        m.length = m.read(11);
        return m.length;
    case 99:
        if (args[1] <= readLimit - m.pos) {
            m.pos += args[1];
            m.used += args[1];
        }
        return {};
    default:
        throw Error("Unknown ExEn SMS native");
    }
}
} // namespace exn
