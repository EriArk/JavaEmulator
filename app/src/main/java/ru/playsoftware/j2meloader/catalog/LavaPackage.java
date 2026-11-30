// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.Locale;

public final class LavaPackage {
    private LavaPackage() {}
    public static boolean extension(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".lav") || lower.endsWith(".pac");
    }

    public static boolean playable(InputStream stream, String name) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        try {
            if (name.toLowerCase(Locale.ROOT).endsWith(".lav"))
                return in.readInt() == 0x4c415612 && skip(in, 12) && in.read() >= 0;
            if (in.readInt() != 0x50414320 || !skip(in, 12)) return false;
            int count = Short.toUnsignedInt(Short.reverseBytes(in.readShort()));
            byte[] filename = new byte[60];
            boolean program = false;
            for (int i = 0; i < count; i++) {
                long size = Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
                in.readFully(filename);
                if (size == 0) continue;
                int end = 0;
                while (end < filename.length && filename[end] != 0) end++;
                if (end == 0 || end == filename.length) return false;
                String entry = new String(filename, 0, end, Charset.forName("GBK"));
                if (!program && entry.toLowerCase(Locale.ROOT).endsWith(".lav")) {
                    if (size <= 16 || in.readInt() != 0x4c415612) return false;
                    size -= 4;
                    program = true;
                }
                if (!skip(in, size)) return false;
            }
            return program;
        } catch (EOFException truncated) { return false; }
    }

    private static boolean skip(InputStream in, long count) throws IOException {
        // FileInputStream.skip can seek beyond EOF. Read the final byte to validate the extent.
        if (count == 0) return true;
        while (count > 1) {
            long skipped = in.skip(count - 1);
            if (skipped == 0) {
                if (in.read() < 0) return false;
                skipped = 1;
            }
            count -= skipped;
        }
        return in.read() >= 0;
    }
}
