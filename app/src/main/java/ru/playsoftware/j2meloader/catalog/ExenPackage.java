// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Header and resource directory shared by original ExEn V2 gamelets. */
public final class ExenPackage {
    public static final int MAX_BYTES = 16 << 20;
    private ExenPackage() {}

    public static String name(InputStream stream, long size) throws IOException {
        if (size > MAX_BYTES) return null;
        DataInputStream in = new DataInputStream(stream);
        try {
            if (in.readInt() != 0x4e455845) return null;
            byte[] header = new byte[48];
            in.readFully(header);
            int end = 16;
            while (end < header.length && header[end] != 0 && header[end] != '.') end++;
            if (end == 16 || end == header.length) return null;
            int count = Integer.reverseBytes(in.readInt());
            if (count < 0 || count > 65535) return null;
            long lower = 56L + 4L * (count + 1) + count;
            for (int i = 0; i <= count; i++) {
                long offset = Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
                if (offset < lower || offset > (size < 0 ? MAX_BYTES : size) - 8) return null;
                lower = offset;
            }
            // Some document providers have no length. Consume the resource flags
            // as well as the offsets before recognizing the file.
            in.readFully(new byte[count]);
            return new String(header, 16, end - 16, StandardCharsets.ISO_8859_1);
        } catch (EOFException truncated) { return null; }
    }
}
