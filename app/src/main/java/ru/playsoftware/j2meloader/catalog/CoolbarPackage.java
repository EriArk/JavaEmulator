// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.IOException;
import java.io.InputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** CBE resource directories can follow a large ARM program and private application headers. */
public final class CoolbarPackage {
    private CoolbarPackage() {}

    public static boolean matches(InputStream input, long size) throws IOException {
        return find(input, size, false) != null;
    }

    /** Named standalone icon sections occur before the larger game sprite directories. */
    public static byte[] icon(File game) throws IOException {
        long[] range;
        try (InputStream in = new FileInputStream(game)) { range = find(in, game.length(), true); }
        if (range == null || range[1] > 4 * 1024 * 1024) return null;
        try (RandomAccessFile in = new RandomAccessFile(game, "r")) {
            byte[] data = new byte[(int)range[1]];
            in.seek(range[0]);
            in.readFully(data);
            return data;
        }
    }

    private static long[] find(InputStream input, long size, boolean iconOnly) throws IOException {
        byte[] block = new byte[32768 + 136];
        int kept = 0, read;
        long blockOffset = 0;
        while ((read = input.read(block, kept, block.length - kept)) > 0) {
            int end = kept + read;
            for (int i = 0; i + 40 <= end; i++) {
                if (block[i] != -2 || word(block, i) != 0xfefefefe || word(block, i + 4) != 0xfefefefe) continue;
                int marker = word(block, i + 8);
                int a = word(block, i + 12), b = word(block, i + 16);
                if (marker == 8 && a > 0 && a <= 10000 && b == 1
                        && sectionFits(size, blockOffset + i + 24, block, i + 20)) {
                    if (!iconOnly || (a == 1 && iconName(block, i + 36, end))) {
                        return new long[]{blockOffset + i + 24 + Integer.toUnsignedLong(word(block, i + 20)),
                                Integer.toUnsignedLong(word(block, i + 24))};
                    }
                }
                if (iconOnly) continue;
                if (marker == 4 && a == 1 && word(block, i + 24) > 0 && word(block, i + 24) <= 10000
                        && sectionFits(size, blockOffset + i + 20, block, i + 16)) return new long[0];
                if (compact(block, i + 16, a) || compact(block, i + 20, b)) return new long[0];
            }
            kept = Math.min(136, end);
            blockOffset += end - kept;
            System.arraycopy(block, end - kept, block, 0, kept);
        }
        return null;
    }

    private static boolean iconName(byte[] bytes, int offset, int end) {
        int length = bytes[offset] & 255;
        if (length == 0 || length > 96 || offset + 1 + length > end) return false;
        String name = new String(bytes, offset + 1, length, StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
        return name.matches("[0-9]*icon\\.(gif|png)");
    }

    private static boolean sectionFits(long size, long base, byte[] bytes, int offset) {
        long dataOffset = Integer.toUnsignedLong(word(bytes, offset));
        long length = Integer.toUnsignedLong(word(bytes, offset + 4));
        return length > 0 && (size < 0 || base + dataOffset + length <= size);
    }

    private static boolean compact(byte[] bytes, int start, int count) {
        int nameLength = bytes[start] & 255;
        return count >= 2 && count <= 2000 && nameLength >= 2 && nameLength <= 96
                && (bytes[start + 1] & 255) >= 32 && bytes[start + 1] != -2;
    }

    private static int word(byte[] b, int i) {
        return (b[i] & 255) | ((b[i + 1] & 255) << 8) | ((b[i + 2] & 255) << 16) | (b[i + 3] << 24);
    }
}
