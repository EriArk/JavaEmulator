// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <iostream>

namespace {
using namespace exn;

template<class F> void rejects(F run) {
    try {
        run();
    } catch (const Error &) {
        return;
    }
    throw Error("Expected malformed input to fail");
}

// Synthetic streams are written field by field, independently of the reader.
struct Stream {
    Buffer data;
    unsigned pos = 0;

    Stream(Word codec, Word width, Word rows = 1) {
        put(codec, 4);
        put(width, 32);
        put(rows, 32);
    }

    void put(Word value, unsigned bits) {
        while (bits) {
            if (!(pos % 8)) data.push_back(0);
            data.back() |= Byte(((value >> --bits) & 1) << (7 - pos % 8));
            ++pos;
        }
    }
};

Buffer literals(Bytes raw) {
    Stream s(5, Word(raw.size() * 8));
    s.put(0, 4);
    s.put(Word(raw.size()), 8);
    s.put(0, 24);
    for (size_t i = 0; i < raw.size(); ++i) {
        if (i % 30 == 0) s.put(0, 32);
        s.put(raw[i], 8);
    }
    return s.data;
}

void expect(Buffer packed, const Buffer &expected) {
    for (size_t n = 0; n < packed.size(); ++n) {
        rejects([&] { unpack(Bytes(packed).first(n), expected.size()); });
    }
    rejects([&] { unpack(packed, expected.size() - 1); });
    const size_t size = packed.size();
    packed.push_back(0xfe);
    size_t used = 0;
    require(unpack(packed, expected.size() + 17, &used) == expected, "Incorrect unpacked bytes");
    require(used == size, "Incorrect packed byte count");
}

void cacheTests() {
    Stream s(1, 40);
    s.put(3, 5);
    s.put(8, 5);
    s.put(0x5a, 9);
    s.put(0x99, 9);
    s.put(33, 6); // hit slot 1 twice, moving each hit to the front
    s.put(33, 6);
    s.put(32, 6);
    expect(s.data, {0x5a, 0x99, 0x5a, 0x99, 0x99});

    Stream tail(1, 13);
    tail.put(31, 5);
    tail.put(12, 5);
    tail.put(0xf67, 13);
    tail.put(9, 4);
    expect(tail.data, {0xf6, 0x79});

    Stream wide(1, 48);
    wide.put(2, 5);
    wide.put(24, 5);
    wide.put(0xabcdef, 25);
    wide.put(32, 6); // cache stores the low 16 bits
    expect(wide.data, {0xab, 0xcd, 0xef, 0, 0xcd, 0xef});

    Stream bad(1, 8);
    bad.put(1, 5);
    bad.put(8, 5);
    bad.put(33, 6);
    rejects([&] { unpack(bad.data, 1); });
    Stream zero(1, 8);
    zero.put(1, 5);
    zero.put(0, 5);
    rejects([&] { unpack(zero.data, 1); });
}

void repeatTests() {
    Stream s(2, 32);
    s.put(9, 4);
    s.put(0, 1); // initially zero
    s.put(0x3ff, 10);
    s.put(0, 1);
    s.put(3, 5);
    expect(s.data, {0, 0x7f, 0xff, 0xe3});

    Stream bad(2, 8);
    bad.put(0, 4);
    rejects([&] { unpack(bad.data, 1); });
}

void dictionaryTests() {
    Stream s(3, 16, 3);
    s.put(4, 4);
    s.put(2, 4);
    for (unsigned i = 0; i < 10; ++i) s.put(0x90 + 17 * i, 8);
    s.put(0, 2);
    s.put(1, 2);
    s.put(0b10111, 5); // entry 9, value 0x29
    s.put(0b11, 2);
    s.put(0x8b, 8);
    s.put(0x1ab, 9); // final unpaired row
    s.put(0, 1);
    expect(s.data, {0x9a, 0x28, 0x01, 0x9b, 0xab, 0xab});

    Stream partial(3, 8, 2);
    partial.put(5, 4);
    partial.put(2, 4);
    for (unsigned i = 0; i < 10; ++i) partial.put(i, 10);
    partial.put(0b10000, 5); // entry 2
    partial.put(0b101011, 6); // remaining three bits per row
    expect(partial.data, {5, 19});

    Stream wide(3, 8, 4);
    wide.put(8, 4);
    wide.put(4, 4);
    for (unsigned i = 0; i < 10; ++i) wide.put(i, 32);
    wide.put(3, 2);
    wide.put(0x12345678, 32); // only 26 bits fit in the first read window
    expect(wide.data, {0x01, 0x23, 0x45, 0x64});

    Stream bad(3, 8);
    bad.put(8, 4);
    bad.put(0, 4);
    rejects([&] { unpack(bad.data, 1); });
}

void runTests() {
    Stream s(4, 16);
    s.put(5, 4);
    s.put(7, 5);
    s.put(19, 5);
    s.put(6, 5);
    // A short run of ones sets the preceding bits within its write window.
    expect(s.data, {0x3f, 0xc0});
    Stream whole(4, 16);
    whole.put(6, 4);
    whole.put(44, 6);
    whole.put(4, 6);
    expect(whole.data, {0xff, 0xf0});

    Stream bad(4, 8);
    bad.put(4, 4);
    bad.put(0, 32);
    rejects([&] { unpack(bad.data, 1); });
    Stream zero(4, 8);
    zero.put(0, 4);
    rejects([&] { unpack(zero.data, 1); });
}

void matchTests() {
    Buffer raw(32);
    for (unsigned i = 0; i < raw.size(); ++i) raw[i] = Byte(255 - i);
    expect(literals(raw), raw); // crosses a control word

    for (Word c = 0; c < 4; ++c) {
        Buffer match = literals(Buffer{'X', 'Y'});
        match[9] = 7;
        match[13] = 0x20;
        match[16] = Byte(c);
        const Word pair = (3u << (14 - c)) | 1;
        match.push_back(Byte(pair >> 8));
        match.push_back(Byte(pair));
        expect(match, {'X', 'Y', 'X', 'Y', 'X', 'Y', 'X'});
        match.back() = 2; // distance three with only two output bytes
        rejects([&] { unpack(match, 7); });
    }
    Buffer huge = literals(Buffer{0});
    huge[11] = 255;
    rejects([&] { unpack(huge, 32); });
}

void chunk(Buffer &dst, std::string_view type, const Buffer &data) {
    for (int shift = 24; shift >= 0; shift -= 8) dst.push_back(Byte(data.size() >> shift));
    for (char c : type) dst.push_back(Byte(c));
    dst.insert(dst.end(), data.begin(), data.end());
}

Buffer png(Byte depth, const Buffer &raw, const Buffer &alpha = {}) {
    Buffer b{137, 'P', 'N', 'G', 13, 10, 26, 10};
    chunk(b, "IHDR", {0,0,0,3, 0,0,0,2, depth,3,1,0,0});
    if (depth == 1) chunk(b, "PLTE", {0,0,0, 255,255,255});
    else chunk(b, "PLTE", {0x12,0x34,0x56, 255,0,0, 0,255,0, 0,0,255});
    if (!alpha.empty()) chunk(b, "tRNS", alpha);
    chunk(b, "IDAT", literals(raw));
    return b;
}

void imageTests() {
    const Buffer samples{0, 1, 2, 3, 2, 1};
    const Buffer packed{0x01, 0x2f, 0x32, 0x1e}; // odd width, nonzero padding
    auto bytes = png(4, packed, {255, 0});
    require(bitmapDepth(bytes, true) == 4 && bitmapDepth(bytes, false) == 8, "PNG depth");
    const Image indexed = decode(bytes, 3, 2, true);
    require(indexed.pixels == samples && indexed.depth == 4 && indexed.transparent == 1 &&
            !indexed.alpha && indexed.palette == Words{0xff563412, 0x000000ff, 0xff00ff00, 0xffff0000},
            "Indexed PNG");
    const Image folded = decode(bytes, 3, 2, false);
    require(folded.pixels == Buffer{5, 224, 28, 3, 28, 224} && folded.depth == 8 &&
            folded.palette.empty() && folded.transparent == 224 && !folded.alpha, "RGB332 PNG");

    const auto multi = png(8, samples, {0, 128, 0});
    const Image alpha = decode(multi, 3, 2, true);
    require(alpha.pixels == samples && alpha.depth == 8 && alpha.transparent == 2 &&
            alpha.alpha && alpha.palette[1] == 0x800000ff, "Palette alpha");
    require(decode(multi, 3, 2, false).transparent == 28, "Last transparent index");
    const Image small = decode(png(2, samples), 3, 2, true);
    require(small.depth == 8 && small.pixels == samples && small.transparent == none, "Two-bit PNG");
    const Buffer bits{0, 1, 0, 1, 1, 0};
    const Image one = decode(png(1, bits, {128}), 3, 2, true);
    require(one.depth == 8 && one.pixels == bits && one.alpha && one.transparent == none,
            "One-bit PNG with partial alpha");

    const Buffer raw{0x81, 0x80, 0x40, 0x7f};
    require(bitmapDepth(raw, true) == 4 && bitmapDepth(raw, false) == 4, "Bitmap depth");
    const Image mono = decode(raw, 9, 2, true);
    require(mono.depth == 4 && mono.palette == Words{0xff000000, 0xffffffff} &&
            mono.pixels == Buffer{1,0,0,0,0,0,0,1,1, 0,1,0,0,0,0,0,0,0}, "Bitmap alignment");
    const Image plain = decode(raw, 9, 2, false);
    require(plain.palette.empty() && plain.pixels[0] == 15 && plain.pixels[1] == 0, "Raw bitmap");

    for (size_t n = 8; n < bytes.size(); ++n)
        rejects([&] { decode(Bytes(bytes).first(n), 3, 2, true); });
    rejects([&] { decode(raw, 0, 1, false); });
    rejects([&] { decode(raw, none, none, true); });
    rejects([&] { decode(raw, 9, 3, true); });
    rejects([&] { decode(bytes, 2, 3, true); });
    rejects([&] { decode(png(4, {0x40, 0, 0, 0}), 3, 2, true); });
    rejects([&] { decode(png(4, {1}), 3, 2, true); });
    rejects([&] { decode(png(4, packed, {0,0,0,0,0}), 3, 2, true); });
    bytes[25] = 2;
    rejects([&] { bitmapDepth(bytes, true); });
    bytes[25] = 3;
    bytes[29] = 255;
    rejects([&] { decode(bytes, 3, 2, false); });
}

void little(Buffer &b, size_t pos, Word value) {
    for (unsigned i = 0; i < 4; ++i) b.at(pos + i) = Byte(value >> (8 * i));
}

Buffer game(const Buffer &first, const Buffer &preferred) {
    Buffer b(72);
    little(b, 0, 0x4558454e);
    little(b, 4, 128);
    b[20] = 'A';
    little(b, 52, 2);
    b[68] = 13;
    b[69] = 255;
    size_t pos = 56;
    for (const Buffer *image : {&first, &preferred}) {
        little(b, pos, Word(b.size()));
        pos += 4;
        for (Byte n : Buffer{3, 0, 2, 0, Byte(image->size()), 0}) b.push_back(n);
        b.insert(b.end(), image->begin(), image->end());
        while (b.size() % 4) b.push_back(0);
    }
    little(b, pos, Word(b.size()));
    b.insert(b.end(), {'4','C','V','P',8,0,0,0});
    return b;
}

void iconTests() {
    const Buffer first = png(8, {0, 1, 2, 2, 2, 2});
    const Buffer preferred = png(8, {1, 3, 2, 0, 0, 0}, {255, 0});
    const Buffer file = game(first, preferred);
    Words out(9, none);
    require(!icon(file, nullptr, 9) && !icon(file, out.data(), 7) && out == Words(9, none),
            "Short icon buffer");
    require(icon(file, out.data(), 8) == 8 && out[0] == 3 && out[1] == 2 &&
            out[2] == 0x00ff0000 && out[3] == 0xff0000ff && out[8] == none, "Preferred icon");
    Buffer truncated = preferred;
    truncated.pop_back();
    require(icon(game(first, truncated), out.data(), 8) == 8 && out[2] == 0xff123456,
            "Fallback icon");
    require(!icon(game({}, {}), out.data(), 8), "Missing icon");
}
} // namespace

int main() {
    try {
        cacheTests();
        repeatTests();
        dictionaryTests();
        runTests();
        matchTests();
        imageTests();
        iconTests();
        rejects([] { unpack({}, 1); });
        rejects([] { unpack(Stream(0, 8).data, 1); });
        rejects([] { unpack(Stream(2, none, none).data, SIZE_MAX); });
        std::cout << "ExEn packed streams, images and icons passed\n";
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    }
}
