// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

public final class ZodiacMedia {
    private ZodiacMedia() {}
    private static final class Resource {
        String title;
        long offset, length;
    }

    private static Resource find(InputStream stream, String... types) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        byte[] header = new byte[78];
        try {
            in.readFully(header);
        } catch (EOFException e) {
            return null;
        }
        if ((header[33] & 1) == 0 || !"appl".equals(new String(header, 60, 4, StandardCharsets.US_ASCII)))
            return null;
        int count = (header[76] & 255) * 256 + (header[77] & 255);
        Resource result = null;
        long directory = 78L + 10L * count, previous = directory;
        for (int i = 0; i < count; i++) {
            byte[] tag = new byte[4];
            in.readFully(tag);
            String type = new String(tag, StandardCharsets.US_ASCII);
            int id = in.readUnsignedShort();
            long offset = Integer.toUnsignedLong(in.readInt());
            if (offset < previous)
                return null;
            previous = offset;
            if (result != null && result.length == -1)
                result.length = offset - result.offset;
            if (result == null && Arrays.asList(types).contains(type)
                && id == (type.equals("ROMZ") ? 2 : 1)) {
                result = new Resource();
                result.title = new String(header, 0, 32, StandardCharsets.ISO_8859_1).split("\u0000", 2)[0];
                result.offset = offset;
                result.length = -1;
            }
        }
        if (result != null)
            result.offset -= directory;
        return result;
    }
    public static String title(InputStream in) throws IOException {
        Resource r = find(in, "ARMC", "ARMZ");
        return r == null ? null : r.title;
    }
    public static List<ZipEntry> games(ZipFile zip) throws IOException {
        List<ZipEntry> games = new ArrayList<>();
        Enumeration<? extends ZipEntry> it = zip.entries();
        while (it.hasMoreElements()) {
            ZipEntry entry = it.nextElement();
            if (!entry.getName().toLowerCase(Locale.ROOT).endsWith(".prc"))
                continue;
            try (InputStream in = zip.getInputStream(entry)) {
                if (title(in) != null)
                    games.add(entry);
            }
        }
        return games;
    }
    public static boolean firmware(InputStream source, OutputStream target) throws IOException {
        BufferedInputStream in = new BufferedInputStream(source);
        in.mark(32);
        byte[] header = new byte[24];
        try {
            new DataInputStream(in).readFully(header);
        } catch (EOFException e) {
            return false;
        }
        in.reset();
        InputStream rom = in;
        if (!palmCard(header)) {
            Resource resource = find(in, "ROMZ");
            if (resource == null || resource.length == 0)
                return false;
            DataInputStream data = new DataInputStream(in);
            for (long left = resource.offset; left > 0;) {
                long n = data.skip(left);
                if (n == 0) {
                    data.readByte();
                    n = 1;
                }
                left -= n;
            }
            rom = new GZIPInputStream(in);
            new DataInputStream(rom).readFully(header);
            if (!palmCard(header))
                return false;
        } else
            new DataInputStream(rom).readFully(header);
        target.write(header);
        byte[] buffer = new byte[65536];
        int size = header.length, n;
        while ((n = rom.read(buffer)) != -1) {
            size += n;
            if (size > 8 * 1024 * 1024 - 0x1000)
                throw new IOException("ROM exceeds Zodiac address space");
            target.write(buffer, 0, n);
        }
        return size >= 0x10000;
    }
    private static boolean palmCard(byte[] b) {
        return b[8] == (byte) 0xef && b[9] == (byte) 0xbe && b[10] == (byte) 0xed && b[11] == (byte) 0xfe
            && "PalmCard".equals(new String(b, 16, 8, StandardCharsets.US_ASCII));
    }
}
