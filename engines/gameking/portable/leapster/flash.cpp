// SPDX-License-Identifier: GPL-3.0-only
// Leapster 2 serial NOR and the optional CIP3 expansion. See NOTICE.txt.
#include "hardware.h"

namespace pocket::leap {
void Machine::spiWrite(Word old, Word pins) {
    Spi &bus = s.spi;
    if (pins & 16) {
        if (bus.command == 2) bus.enabled = 0;
        bus.rx = bus.command = bus.bits = 0;
        bus.count = 0;
        bus.tx = 255;
        return;
    }
    if ((old & 2048) || !(pins & 2048)) return;
    bus.rx = Byte((bus.rx << 1) | ((pins >> 6) & 1));
    bus.tx <<= 1;
    if (++bus.bits < 8) return;
    bus.bits = 0;
    Byte data = bus.rx;
    bus.tx = 255;
    Word index = bus.count++;
    if (!index) {
        bus.command = data;
        bus.addr = 0;
        if (data == 6 || data == 4) bus.enabled = data == 6;
    } else if (index <= 3) bus.addr = ((bus.addr << 8) | data) & 0x1ffff;
    switch (bus.command) {
    case 0x9f: case 0xab: {
        constexpr Byte id[]{0x9d, 0x7c, 0x7f};
        if (bus.command == 0x9f || index >= 3) bus.tx = id[index % 3];
        break;
    }
    case 5: bus.tx = bus.enabled << 1; break;
    case 3: case 11:
        if (index >= (bus.command == 3 ? 3u : 4u)) {
            bus.tx = s.system[bus.addr];
            bus.addr = (bus.addr + 1) & 0x1ffff;
        }
        break;
    case 2:
        if (bus.enabled && index > 3) {
            s.system[bus.addr] &= data;
            bus.addr = (bus.addr & ~255u) | ((bus.addr + 1) & 255);
            systemDirty = true;
        }
        break;
    case 0x20: case 0xd7: case 0xd8:
        if (bus.enabled && index == 3) {
            unsigned size = bus.command == 0xd8 ? 65536 : 4096;
            if (!transfer(size)) return;
            std::memset(s.system + (bus.addr & ~(size - 1)), 255, size);
            systemDirty = true;
            bus.enabled = 0;
        }
        break;
    }
}

Word Machine::nandRead() {
    Nand &n = s.nand;
    switch (n.command) {
    case 0x90: {
        constexpr Byte id[]{0x20, 0xf1, 0, 0x1d};
        return n.column < sizeof(id) ? id[n.column++] : 255;
    }
    case 0x70: return 0xc0 | n.failed;
    case 0x30: case 0xe0: return n.column < pageSize ? n.buffer[n.column++] : 255;
    default: return 255;
    }
}

void Machine::nandWrite(Word value) {
    Nand &n = s.nand;
    Byte data = Byte(value);
    if (!(value & 0x01000000)) {
        if (value & 0x02000000) {
            if (n.addressBytes >= 4) return;
            unsigned index = n.addressBytes++;
            if (n.command == 0x60) index += 2;
            if (index >= 4) return;
            Word &part = index < 2 ? n.column : n.row;
            if (index & 1) part |= Word(data) << 8;
            else part = data;
        } else if ((n.command == 0x80 || n.command == 0x85) && n.column < pageSize) {
            n.buffer[n.column++] = data;
            ++n.length;
        }
        return;
    }

    auto &store = *flash;
    Byte previous = n.command;
    n.command = data;
    switch (data) {
    case 0xff: n = {}; break;
    case 0x90: case 0x00: case 0x60: case 0x80: case 0x05: case 0x85:
        n.addressBytes = n.column = 0;
        if (data != 0x05 && data != 0x85) n.row = 0;
        if (data == 0x80 && transfer(pageSize)) {
            std::memset(n.buffer, 255, pageSize);
            n.length = 0;
        }
        break;
    case 0x10: case 0x30: {
        bool reading = data == 0x30;
        if (reading ? previous != 0 || n.addressBytes != 4 :
            !((previous == 0x80 && n.addressBytes == 4) || (previous == 0x85 && n.addressBytes == 2))) {
            n.failed = 1;
            break;
        }
        if (!transfer(pageSize)) return;
        n.failed = 0;
        auto *end = store.pages + store.count;
        auto *page = std::find_if(store.pages, end, [&](const Page &p) { return p.number == n.row; });
        if (reading) {
            if (page == end) std::memset(n.buffer, 255, pageSize);
            else std::memcpy(n.buffer, page->data, pageSize);
        } else if (n.length) {
            if (page == end) {
                if (store.count == pageLimit) { n.failed = 1; return; }
                page->number = n.row;
                std::memset(page->data, 255, pageSize);
                ++store.count;
            }
            for (unsigned i = 0; i < pageSize; ++i) page->data[i] &= n.buffer[i];
            nandDirty = true;
        }
        break;
    }
    case 0xd0:
        if (previous != 0x60 || n.addressBytes != 2) { n.failed = 1; break; }
        if (!transfer(pageSize * 64)) return;
        n.failed = 0;
        for (unsigned i = 0; i < store.count;) {
            if (store.pages[i].number / 64 != n.row / 64) { ++i; continue; }
            store.pages[i] = store.pages[--store.count];
            store.pages[store.count] = {};
            nandDirty = true;
        }
        break;
    }
}
} // namespace pocket::leap
