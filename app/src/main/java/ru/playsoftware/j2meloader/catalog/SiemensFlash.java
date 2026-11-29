// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class SiemensFlash {
    public static final int SHELF = 61;
    private SiemensFlash() {}

    // Prefer the firmware identity over the bootcore family name (e.g. BC65).
    private static final int[] VENDOR = {0x8fc80, 0x220, 0x880, 0xc80};

    public static String model(InputStream stream, long size) throws IOException {
        if (size > 0 && (size < (8L << 20) || size > (256L << 20))) return null;
        byte[] head = new byte[VENDOR[0] + 16];
        DataInputStream in = new DataInputStream(stream);
        try { in.readFully(head); } catch (EOFException shortFile) { return null; }
        for (int offset : VENDOR) {
            String vendor = field(head, offset);
            if (!"SIEMENS".equals(vendor) && !"BENQ-SIEMENS".equals(vendor)) continue;
            String model = field(head, offset - 16);
            if (model.matches("[A-Za-z][A-Za-z0-9-]{1,14}")) return model.toUpperCase(Locale.ROOT);
        }
        return null;
    }

    private static String field(byte[] bytes, int at) {
        int end = at;
        while (end < at + 16 && bytes[end] != 0) end++;
        for (int n = end; n < at + 16; n++) if (bytes[n] != 0) return "";
        return new String(bytes, at, end - at, StandardCharsets.US_ASCII);
    }
}
