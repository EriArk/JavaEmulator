// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.*;
import java.nio.charset.Charset;

public final class MythroadPackage {
    private MythroadPackage() {}

    public static boolean matches(byte[] header, long size) {
        if (header.length < 16 || header[0] != 'M' || header[1] != 'R' || header[2] != 'P' || header[3] != 'G')
            return false;
        ByteBuffer data = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        long end = Integer.toUnsignedLong(data.getInt(4)) + 8;
        long declared = Integer.toUnsignedLong(data.getInt(8));
        long start = Integer.toUnsignedLong(data.getInt(12));
        return start >= 208 && start <= end && end <= declared && (size < 0 || declared <= size);
    }

    public static ByteBuffer header(File game) throws IOException {
        byte[] bytes = new byte[209];
        try (DataInputStream in = new DataInputStream(new FileInputStream(game))) { in.readFully(bytes); }
        if (!matches(bytes, game.length())) throw new IOException("Invalid Mythroad game header");
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    public static String title(ByteBuffer header) {
        int end = 28;
        while (end < 52 && header.get(end) != 0) end++;
        return new String(header.array(), 28, end - 28, Charset.forName("GBK")).trim();
    }
}
