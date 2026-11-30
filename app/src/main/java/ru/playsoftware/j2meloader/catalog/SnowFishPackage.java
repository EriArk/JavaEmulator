// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.*;

public final class SnowFishPackage {
    private SnowFishPackage() {}

    public static boolean matches(byte[] h, long size) {
        if (h.length < 36 || (h[0] != 'S' && h[0] != 'T') || h[1] != 'F' || h[2] != 'A' || h[3] != 25) return false;
        ByteBuffer w = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        int version = w.getInt(4), offset = w.getInt(16);
        long code = Integer.toUnsignedLong(w.getInt(20)), reloc = Integer.toUnsignedLong(w.getInt(28));
        return (version == 0 || version == 1) && w.getInt(8) == 0 && w.getInt(12) == 0
                && offset == (h[0] == 'S' ? 32 : 36) && code > 0 && (size < 0 || offset + code + 4 * reloc <= size);
    }

    public static void validate(InputStream source, long size) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(source));
        byte[] h = new byte[36];
        in.readFully(h);
        if (!matches(h, size)) throw new IOException("Invalid SnowFish application header");
        ByteBuffer w = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        long code = Integer.toUnsignedLong(w.getInt(20)), relocations = Integer.toUnsignedLong(w.getInt(28));
        if (relocations == 0) return;
        long skip = w.getInt(16) + code - h.length;
        if (skip < 0) throw new IOException("Invalid SnowFish code segment");
        while (skip > 0) {
            long n = in.skip(skip);
            if (n == 0) { in.readByte(); n = 1; }
            skip -= n;
        }
        for (long i = 0; i < relocations; i++) {
            long position = Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
            if (position + 4 > code) throw new IOException("Invalid SnowFish relocation");
        }
    }
}
