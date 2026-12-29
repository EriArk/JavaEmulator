// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.nio.charset.StandardCharsets;

/** A bounded little-endian view. All positions are relative to the current stream. */
final class Bytes {
    private final byte[] data;
    private final int start;
    final int size;
    private int cursor;

    Bytes(byte[] data) { this(data, 0, data.length); }

    private Bytes(byte[] data, int start, int size) {
        this.data = data;
        this.start = start;
        this.size = size;
    }

    static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    private int offset(int position, int length) {
        require(position >= 0 && length >= 0 && length <= size - position, "Truncated game data");
        return start + position;
    }

    Bytes slice(int position, int length) {
        return new Bytes(data, offset(position, length), length);
    }

    Bytes from(int position) { return slice(position, size - position); }
    int position() { return cursor; }
    void seek(int position) { offset(position, 0); cursor = position; }
    void skip(int length) { offset(cursor, length); cursor += length; }
    int u8() { return data[offset(cursor++, 1)] & 255; }
    int u16() { return u8() | u8() << 8; }
    int i32() { return u16() | u16() << 16; }
    long i64() { return (i32() & 0xffffffffL) | (long) i32() << 32; }
    int index(int width) { return width == 2 ? u16() : i32(); }

    int compressed() {
        int b = u8();
        if (b < 0x80) return b;
        if (b < 0xc0) return ((b & 63) << 8) | u8();
        require(b < 0xe0, "Bad CLI index");
        return (b & 31) << 24 | u8() << 16 | u8() << 8 | u8();
    }

    String utf8(int length) {
        String s = new String(data, offset(cursor, length), length, StandardCharsets.UTF_8);
        cursor += length;
        return s;
    }

    String utf16(int length) {
        return new String(data, offset(cursor, length), length, StandardCharsets.UTF_16LE);
    }

    String zeroTerminated(int limit) {
        int end = cursor;
        while (end < size && end - cursor <= limit && data[start + end] != 0) end++;
        require(end < size && end - cursor <= limit, "Invalid CLI name");
        String value = utf8(end - cursor);
        skip(1);
        return value;
    }
}
