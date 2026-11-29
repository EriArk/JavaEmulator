// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Newton package directory (big endian), shared by the picker and importer. */
public final class NewtonPackage {
    private NewtonPackage() {}
    public static boolean signature(InputStream stream) throws IOException {
        byte[] bytes = new byte[8];
        try {
            new DataInputStream(stream).readFully(bytes);
        } catch (EOFException end) {
            return false;
        }
        String magic = new String(bytes, StandardCharsets.US_ASCII);
        return magic.equals("package0") || magic.equals("package1");
    }
    public static List<ZipEntry> games(ZipFile zip) throws IOException {
        List<ZipEntry> found = new ArrayList<>();
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (!entry.getName().toLowerCase(Locale.ROOT).endsWith(".pkg"))
                continue;
            try (InputStream in = zip.getInputStream(entry)) {
                if (signature(in))
                    found.add(entry);
            }
        }
        return found;
    }
    public static String title(File file) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r");
             InputStream stream = new FileInputStream(file)) {
            if (!signature(stream) || file.length() < 52)
                throw new IOException("Expected a Newton package");
            in.seek(24);
            int offset = in.readUnsignedShort(), len = in.readUnsignedShort();
            long size = Integer.toUnsignedLong(in.readInt());
            in.seek(44);
            long directory = Integer.toUnsignedLong(in.readInt());
            long strings = 52L + 32L * Integer.toUnsignedLong(in.readInt());
            if (size > in.length() || directory > size || strings + offset + len > directory
                || (len & 1) != 0)
                throw new IOException("Invalid Newton package directory");
            byte[] data = new byte[len];
            in.seek(strings + offset);
            in.readFully(data);
            return new String(data, StandardCharsets.UTF_16BE).split("[:\\x00]", 2)[0].trim();
        }
    }
}
