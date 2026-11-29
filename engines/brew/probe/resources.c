// SPDX-License-Identifier: GPL-3.0-only
#include "resources.h"

// Classic MIF and BAR use the same resource groups and offset table.
Image resource(Image archive, unsigned type, unsigned id) {
    Image empty = {0};
    if (archive.size < 32 || le16(archive.bytes) != 0x11) return empty;
    const uint8_t *data = archive.bytes;
    uint32_t groups = le32(data + 8), bytes = le32(data + 12);
    uint32_t offsets = le32(data + 16), count = le32(data + 20);
    if (groups > archive.size || bytes > archive.size - groups || bytes % 8 ||
        offsets > archive.size || ((uint64_t)count + 1) * 4 > archive.size - offsets) return empty;
    for (uint32_t i = 0; i < bytes; i += 8) {
        const uint8_t *entry = data + groups + i;
        uint32_t first = le16(entry + 2), last = first + le16(entry + 4);
        if (type != le16(entry) || id < first || id > last) continue;
        uint32_t index = le16(entry + 6) + id - first;
        if (index >= count) return empty;
        uint32_t start = le32(data + offsets + index * 4);
        uint32_t end = le32(data + offsets + (index + 1) * 4);
        if (end > archive.size || start > end) return empty;
        return (Image){archive.bytes + start, end - start};
    }
    return empty;
}
