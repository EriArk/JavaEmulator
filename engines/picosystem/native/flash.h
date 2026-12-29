// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "uf2.h"
#include <cerrno>
#include <cstdio>
#include <map>
#include <string>

namespace picosystem {
// The file belongs to the game card, independent of the selected interpreter.
// Keep the existing sequence of little-endian page numbers and 4 KiB sectors.
class FlashPages {
    static constexpr size_t size = 16u << 20;
    using Page = std::array<uint8_t, 4096>;
    using Changes = std::map<uint32_t, Page>;
    uint8_t *flash = nullptr;
    std::vector<uint8_t> original;
    Changes saved;
    std::string path;

public:
    bool open(const char *game, const char *dir, uint8_t *data) {
        flash = data;
        std::memset(flash, 0xff, size);
        if (!loadFirmware(game, flash)) return false;
        original.assign(flash, flash + size);
        path = std::string(dir) + "/flash.pages";
        std::ifstream input(path, std::ios::binary);
        if (!input) return errno == ENOENT;
        while (input.peek() != EOF) {
            uint8_t bytes[4];
            if (!input.read(reinterpret_cast<char *>(bytes), sizeof(bytes))) return false;
            const uint32_t index = read32(bytes);
            if (index >= size / sizeof(Page) || saved.count(index)) return false;
            auto &page = saved[index];
            if (!input.read(reinterpret_cast<char *>(page.data()), page.size())) return false;
            std::memcpy(flash + index * page.size(), page.data(), page.size());
        }
        return !input.bad();
    }

    bool flush() {
        Changes changes;
        for (size_t pos = 0; pos < size; pos += sizeof(Page)) {
            if (std::memcmp(flash + pos, original.data() + pos, sizeof(Page)))
                std::memcpy(changes[pos / sizeof(Page)].data(), flash + pos, sizeof(Page));
        }
        if (changes == saved) return true;
        const auto tmp = path + ".tmp";
        std::ofstream out(tmp, std::ios::binary | std::ios::trunc);
        for (const auto &entry : changes) {
            const auto index = entry.first;
            for (unsigned shift = 0; shift < 32; shift += 8)
                out.put(static_cast<char>(index >> shift));
            out.write(reinterpret_cast<const char *>(entry.second.data()), entry.second.size());
        }
        out.close();
        if (!out || std::rename(tmp.c_str(), path.c_str()) != 0) return false;
        saved.swap(changes);
        return true;
    }
};
}
