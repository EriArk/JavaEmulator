// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>

namespace exn {
namespace {

// The file formats use 32-bit sizes. Keep all bit positions representable
// even with a 32-bit size_t, independently of the caller's output limit.
constexpr size_t maxInput = 32 * 1024 * 1024;
constexpr size_t maxOutput = 16 * 1024 * 1024;
constexpr size_t maxPixels = 4 * 1024 * 1024;

Word big32(Bytes data, size_t offset) {
    const Bytes b = part(data, offset, 4);
    return Word(b[0]) << 24 | Word(b[1]) << 16 | Word(b[2]) << 8 | b[3];
}

struct Reader {
    Bytes bytes;
    size_t pos = 0;

    Word take(unsigned count) {
        require(count <= bytes.size() * 8 - pos, "Truncated ExEn bit stream");
        Word result = 0;
        while (count) {
            const unsigned available = 8 - (pos & 7);
            const unsigned n = std::min(available, count);
            const Word bits = bytes[pos / 8] >> (available - n);
            result = (result << n) | (bits & ((1u << n) - 1));
            pos += n;
            count -= n;
        }
        return result;
    }

    Word literal(unsigned width) {
        // Wide direct reads in the dictionary codec lose the second
        // window. Header fields and chunked dictionary entries do not.
        const unsigned window = 32 - (pos & 7);
        if (width <= window) return take(width);
        const Word top = take(window);
        take(width - window);
        return top << 2;
    }
};

// Fields are emitted once into a zeroed buffer. Extra high bits of the
// first fragment deliberately carry into earlier bits of the same byte
// for short runs of ones in codec 4.
void emit(Buffer &output, size_t pos, unsigned count, Word value) {
    require(pos <= output.size() * 8 && count <= output.size() * 8 - pos,
            "ExEn field outside output");
    while (count) {
        const unsigned available = 8 - (pos & 7);
        const unsigned n = std::min(available, count);
        count -= n;
        output[pos / 8] |= Byte((value >> count) << (available - n));
        pos += n;
    }
}

void copyTail(Reader &input, Buffer &out, size_t pos) {
    const unsigned bits = unsigned(out.size() * 8 - pos);
    emit(out, pos, bits, input.take(bits));
}

void cacheStream(Reader &input, Buffer &out) {
    const unsigned entries = input.take(5);
    const unsigned width = input.take(5);
    require(entries && width, "Invalid ExEn symbol cache");
    std::array<std::uint16_t, 32> cache{};
    size_t pos = 0;
    for (; pos + width <= out.size() * 8; pos += width) {
        unsigned slot = entries - 1;
        Word value;
        if (input.take(1)) {
            slot = input.take(5);
            require(slot < entries, "Invalid ExEn cache index");
            value = cache[slot];
        } else {
            value = input.take(width);
        }
        for (unsigned i = slot; i; --i) cache[i] = cache[i - 1];
        cache[0] = std::uint16_t(value);
        emit(out, pos, width, value);
    }
    copyTail(input, out, pos);
}

void repeats(Reader &input, Buffer &out, size_t pos, unsigned width) {
    require(width, "Zero ExEn repeat width");
    Word value = 0;
    for (; pos + width <= out.size() * 8; pos += width) {
        if (input.take(1)) value = input.take(width);
        emit(out, pos, width, value);
    }
    copyTail(input, out, pos);
}

void dictionaryStream(Reader &input, Buffer &out, size_t rowBits, size_t rows, unsigned unit) {
    const unsigned group = input.take(4);
    require(unit && group, "Invalid ExEn dictionary width");
    std::array<std::uint16_t, 10> table{};
    for (auto &entry : table) entry = std::uint16_t(input.take(unit * group));

    // Scatter each decoded symbol across its output rows in one pass.
    // A lone row at the end of a paired stream uses byte repeats instead.
    const size_t pairedTail = group == 2 ? rows % 2 : 0;
    const size_t stop = rows - pairedTail;
    for (size_t row = 0; row < stop; row += group) {
        const size_t count = std::min<size_t>(group, stop - row);
        for (size_t x = 0; x < rowBits; x += unit) {
            const unsigned bits = std::min<size_t>(unit, rowBits - x);
            Word symbol;
            if (bits < unit) {
                symbol = input.literal(bits * group);
            } else {
                const unsigned code = input.take(2);
                if (code == 3) symbol = input.literal(unit * group);
                else symbol = table[code == 2 ? 2 + input.take(3) : code];
            }
            for (unsigned i = 0; i < count; ++i) {
                const unsigned shift = (bits * (group - 1 - i)) & 31;
                const Word part = (symbol >> shift) & ((1u << bits) - 1);
                emit(out, (row + i) * rowBits + x, bits, part);
            }
        }
    }
    if (pairedTail) repeats(input, out, stop * rowBits, 8);
}

void bitRuns(Reader &input, Buffer &out, unsigned width) {
    require(width >= 2, "Invalid ExEn run width");
    const unsigned flag = 1u << (width - 1);
    const size_t end = out.size() * 8;
    size_t pos = 0;
    while (pos < end) {
        const unsigned run = input.take(width) & 255;
        unsigned count = std::min<size_t>(run & (flag - 1), end - pos);
        const Word fill = (run & flag) ? 255 : 0;
        while (count) {
            const unsigned n = std::min(8u, count);
            emit(out, pos, n, fill);
            count -= n;
            pos += n;
        }
    }
}

size_t matches(Bytes packed, Buffer &out) {
    size_t offset = 13;
    size_t pos = 0;
    while (pos < out.size()) {
        const Word control = big32(packed, offset);
        offset += 4;
        const unsigned bits = 14 - (control & 3);
        for (Word mask = 1u << 31; mask > 2 && pos < out.size(); mask >>= 1) {
            if (!(control & mask)) {
                require(offset < packed.size(), "Missing ExEn literal");
                out[pos++] = packed[offset++];
                continue;
            }
            const Bytes pair = part(packed, offset, 2);
            offset += 2;
            const Word value = Word(pair[0]) << 8 | pair[1];
            const size_t distance = (value & ((1u << bits) - 1)) + 1;
            require(distance <= pos, "Invalid ExEn match distance");
            const size_t length = std::min<size_t>(3 + (value >> bits), out.size() - pos);
            // Matches may overlap their own output.
            for (size_t i = 0; i < length; ++i) out[pos + i] = out[pos + i - distance];
            pos += length;
        }
    }
    return offset;
}

bool png(Bytes data) {
    constexpr std::array<Byte, 8> magic{137, 'P', 'N', 'G', 13, 10, 26, 10};
    return data.size() >= magic.size() && std::equal(magic.begin(), magic.end(), data.begin());
}

void checkDimensions(Word width, Word height) {
    require(width && height && width <= maxPixels / height, "Invalid ExEn image dimensions");
}

Word pngDepth(Bytes bytes) {
    require(big32(bytes, 8) == 13 && big32(bytes, 12) == 0x49484452, "Missing ExEn IHDR");
    const Bytes info = part(bytes, 16, 13);
    checkDimensions(big32(info, 0), big32(info, 4));
    const Word depth = info[8];
    require((depth == 1 || depth == 2 || depth == 4 || depth == 8) &&
            info[9] == 3 && info[10] == 1 && !info[11] && !info[12],
            "Unsupported ExEn PNG format");
    return depth;
}

Byte rgb332(Word color) {
    return Byte((color & 0xe0) | ((color >> 11) & 0x1c) | ((color >> 22) & 3));
}

void readPixels(Image &image, Bytes data, Word depth, bool indexed) {
    const size_t pitch = depth == 4 ? (image.width + 1) / 2 : image.width;
    const size_t expected = pitch * image.height;
    const Buffer raw = unpack(data, expected);
    require(raw.size() == expected, "Incorrect ExEn image size");
    image.pixels.reserve(image.width * image.height);
    for (size_t row = 0; row < raw.size(); row += pitch) {
        for (size_t x = 0; x < image.width; ++x) {
            const Byte index = depth == 4 ? (raw[row + x / 2] >> (x % 2 ? 0 : 4)) & 15
                                          : raw[row + x];
            require(index < image.palette.size(), "ExEn pixel outside palette");
            image.pixels.push_back(indexed ? index : rgb332(image.palette[index]));
        }
    }
    if (!indexed) {
        if (image.transparent != none) image.transparent = rgb332(image.palette[image.transparent]);
        image.palette.clear();
        image.alpha = false;
    }
}

void readChunks(Image &image, Bytes chunks, Word depth, bool indexed) {
    bool haveAlpha = false;
    while (!chunks.empty()) {
        const Word length = big32(chunks, 0);
        const Word type = big32(chunks, 4);
        const Bytes data = part(chunks, 8, length);
        chunks = chunks.subspan(8 + length);
        switch (type) {
        case 0x504c5445: // PLTE
            require(image.palette.empty() && length && length % 3 == 0 && length / 3 <= (1u << depth),
                    "Invalid ExEn palette");
            for (size_t i = 0; i < length; i += 3) {
                image.palette.push_back(0xff000000 | data[i] | Word(data[i + 1]) << 8 |
                                        Word(data[i + 2]) << 16);
            }
            break;
        case 0x74524e53: { // tRNS
            require(!haveAlpha && length && length <= image.palette.size(), "Invalid ExEn transparency");
            haveAlpha = true;
            unsigned keys = 0;
            for (Word i = 0; i < length; ++i) {
                image.palette[i] = (image.palette[i] & 0xffffff) | Word(data[i]) << 24;
                if (!data[i]) {
                    image.transparent = i;
                    ++keys;
                }
            }
            // A single key can skip pixels by index alone. Preserve
            // per-entry alpha for multiple keys or a partial-only table.
            image.alpha = keys > 1 || (!keys && std::any_of(data.begin(), data.end(),
                                                           [](Byte a) { return a != 255; }));
            break;
        }
        case 0x49444154: // IDAT
            require(!image.palette.empty(), "Missing ExEn palette");
            readPixels(image, data, depth, indexed);
            return;
        case 0x49484452:
            throw Error("Duplicate ExEn IHDR");
        }
    }
    throw Error("Missing ExEn IDAT");
}

} // namespace

Buffer unpack(Bytes packed, size_t limit, size_t *used) {
    require(packed.size() >= 9 && packed.size() <= maxInput, "Invalid ExEn stream size");
    Reader input{packed};
    const unsigned codec = input.take(4);
    require(codec >= 1 && codec <= 5, "Unknown ExEn codec");
    const size_t pitch = (std::uint64_t(input.take(32)) + 7) / 8;
    const size_t rows = input.take(32);
    limit = std::min(limit, maxOutput);
    if (codec == 5) {
        const size_t size = u32(packed, 9) & 0xffffff;
        require(size && size <= limit, "Invalid ExEn match output size");
        Buffer out(size);
        const size_t consumed = matches(packed, out);
        if (used) *used = consumed;
        return out;
    }
    require(rows && pitch && pitch <= limit / rows, "Invalid ExEn stream dimensions");
    Buffer out(pitch * rows);
    switch (codec) {
    case 1: cacheStream(input, out); break;
    case 2: repeats(input, out, 0, input.take(4)); break;
    case 3: dictionaryStream(input, out, pitch * 8, rows, input.take(4)); break;
    case 4: bitRuns(input, out, input.take(4)); break;
    }
    if (used) *used = (input.pos + 7) / 8;
    return out;
}

Word bitmapDepth(Bytes bytes, bool indexed) {
    if (!png(bytes)) return 4;
    return pngDepth(bytes) == 4 && indexed ? 4 : 8;
}

Image decode(Bytes bytes, Word width, Word height, bool indexed) {
    checkDimensions(width, height);
    require(bytes.size() <= maxInput, "Oversize ExEn image");
    Image image;
    image.width = width;
    image.height = height;
    if (png(bytes)) {
        const Word depth = pngDepth(bytes);
        require(big32(bytes, 16) == width && big32(bytes, 20) == height,
                "ExEn image dimensions disagree");
        image.depth = indexed && depth == 4 ? 4 : 8;
        readChunks(image, bytes.subspan(29), depth, indexed);
    } else {
        const size_t pitch = (width + 7) / 8;
        require(pitch * height <= bytes.size(), "Truncated ExEn bitmap");
        image.depth = 4;
        if (indexed) image.palette = {0xff000000, 0xffffffff};
        image.pixels.reserve(width * height);
        for (size_t row = 0; row < pitch * height; row += pitch) {
            for (size_t x = 0; x < width; ++x) {
                const bool white = bytes[row + x / 8] & (0x80 >> (x & 7));
                image.pixels.push_back(white ? (indexed ? 1 : 15) : 0);
            }
        }
    }
    return image;
}

size_t icon(Bytes game, Word *out, size_t capacity) {
    if (!out || capacity < 3) return 0;
    const auto resources = directory(game);
    size_t budget = maxOutput;
    // Prefer a dedicated icon, then a regular image over long sprite
    // strips. Keep strips as a last resort for games with no other art.
    for (unsigned pass = 0; pass < 3; ++pass) {
        for (const Resource &resource : resources) {
            if ((resource.tag == 0xff) != (pass == 0)) continue;
            const Bytes data = part(game, resource.start, resource.end - resource.start);
            try {
                const bool bare = png(data);
                if (!bare && (data.size() < 14 || u16(data, 4) < 8 || !png(data.subspan(6)))) continue;
                const Bytes bytes = bare ? data : part(data, 6, u16(data, 4));
                const Word w = bare ? big32(bytes, 16) : u16(data, 0);
                const Word h = bare ? big32(bytes, 20) : u16(data, 2);
                checkDimensions(w, h);
                const bool strip = std::max(w, h) > 4 * std::min(w, h);
                if (pass && strip != (pass == 2)) continue;
                if (w * h > capacity - 2 || w * h > budget) continue;
                budget -= w * h;
                const Image image = decode(bytes, w, h, true);
                out[0] = w;
                out[1] = h;
                for (size_t i = 0; i < image.pixels.size(); ++i) {
                    const Word color = image.palette[image.pixels[i]];
                    out[i + 2] = (color & 0xff00ff00) | (color & 255) << 16 | (color >> 16 & 255);
                }
                return image.pixels.size() + 2;
            } catch (const Error &) {
                // A malformed optional image need not hide later candidates.
            }
        }
    }
    return 0;
}

} // namespace exn
