// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.*;
import java.util.BitSet;

/** The optional PicoSystem provider accepts RP2040 flash blocks, including sparse files. */
public final class PicoSystemUf2 {
    private PicoSystemUf2() {}
    public static void check(InputStream in, long size, boolean complete) throws IOException {
        byte[] block = new byte[512];
        ByteBuffer words = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN);
        DataInputStream source = new DataInputStream(in);
        BitSet seen = new BitSet();
        int total = 0;
        boolean boot = false;
        for (int i = 0; i == 0 || i < total; i++) {
            source.readFully(block);
            int count = words.getInt(24), index = words.getInt(20), flags = words.getInt(8);
            if (words.getInt(0) != 0x0a324655 || words.getInt(4) != 0x9e5d5157 ||
                    words.getInt(508) != 0x0ab16f30 || count <= 0 || count > 0x1000000 ||
                    (size >= 0 && size != 512L * count) || (i > 0 && count != total) ||
                    index < 0 || index >= count || seen.get(index)) throw new IOException("Invalid UF2 block");
            seen.set(index);
            total = count;
            if ((flags & 1) == 0) {
                int n = words.getInt(16), addr = words.getInt(12);
                if ((flags & 0x1000) != 0 || ((flags & 0x2000) != 0 && words.getInt(28) != 0xe48bff56) ||
                        n <= 0 || n > 476 || addr < 0x10000000 || addr > 0x11000000 - n)
                    throw new IOException("Choose an RP2040 flash UF2 for PicoSystem");
                if (addr == 0x10000000) boot = true;
                if (!complete) return;
            }
        }
        if (!boot || source.read() != -1) throw new IOException("Incomplete RP2040 flash image");
    }
    static boolean matches(InputStream in, long size) throws IOException {
        if (in == null) return false;
        try { check(in, size, false); return true; }
        catch (IOException invalid) { return false; }
    }
}
