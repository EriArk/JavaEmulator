// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class SpmpPackage {
    private SpmpPackage() {}

    public static boolean matches(byte[] header, long length) {
        return header.length >= 128 && (length < 0 || length > 128)
                && "NGame1.0".equals(new String(header, 0, 8, StandardCharsets.US_ASCII));
    }

    public static String title(InputStream input, long length) throws IOException {
        byte[] header = new byte[128];
        try { new DataInputStream(input).readFully(header); }
        catch (EOFException e) { return null; }
        if (!matches(header, length)) return null;
        int start = 0x2c, end = start;
        while (end < start + 24 && header[end] >= 32 && header[end] <= 126) end++;
        String name = new String(header, start, end - start, StandardCharsets.US_ASCII).trim();
        return name.equalsIgnoreCase("JustAGame!") ? "" : name;
    }
}
