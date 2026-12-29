// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <cstdint>
#include <string>

namespace samd {
class Card {
public:
    // Files remain in the existing per-game save directory. Guest paths are
    // never used as host paths. The guest only sees a sector-addressed card.
    bool open(const std::string &assets, const std::string &path);
    bool flush();
    void close();
    void deselect();
    uint8_t transfer(uint8_t data);
private:
    using byte = uint8_t;
    int fd = -1;
    uint32_t blocks{}, lba{};
    bool dirty{}, failed{}, idle{}, multiRead{}, multiWrite{}, writing{};
    byte cmd[6]{}, sector[514]{}, reply[520]{};
    unsigned received{}, sent{}, count{}, offset{};
    void respond(byte x) { reply[count++] = x; }
    void command();
    void readBlock();
};
bool replaceFile(const std::string &path, const void *src, size_t size);
} // namespace samd
