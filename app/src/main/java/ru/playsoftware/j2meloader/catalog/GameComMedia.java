/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Game.com cartridge headers and ZIP collections, including individual cartridge ZIPs inside collections. */
public final class GameComMedia {
    public static final int SHELF = 43;
    private static final byte[] SIGNATURE = "TigerDMGC".getBytes(StandardCharsets.US_ASCII);
    public static boolean cartridgeSize(long bytes) {
        return bytes == 32768 || bytes == 262144 || bytes == 524288 || bytes == 1048576 ||
                bytes == 1835008 || bytes == 2097152;
    }
    public static String firmware(String name, long size) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.equals("internal.bin") && (size == 4096 || size < 0)) return n;
        if (n.equals("external.bin") && (size == 262144 || size < 0)) return n;
        return null;
    }
    public static boolean cartridge(InputStream in, long size) throws IOException {
        if (size >= 0 && !cartridgeSize(size)) return false;
        DataInputStream data = new DataInputStream(in);
        byte[] header = new byte[5 + SIGNATURE.length];
        try {
            data.readFully(header);
            if (signature(header)) return true;
            if (size <= 262144 && size >= 0) return false;
            if (header[0] != 0 && header[0] != -1) return false;
            int remaining = 0x40000 - header.length;
            while (remaining > 0) {
                int n = data.skipBytes(remaining);
                if (n == 0) { data.readByte(); n = 1; }
                remaining -= n;
            }
            data.readFully(header);
            return signature(header);
        } catch (EOFException shortImage) { return false; }
    }
    private static boolean signature(byte[] header) {
        for (int i = 0; i < SIGNATURE.length; i++) if (header[i + 5] != SIGNATURE[i]) return false;
        return true;
    }

    public static boolean recognizes(File file) throws IOException {
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            return probe(z, true);
        } catch (ZipException | EOFException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean probe(ZipInputStream z, boolean outer) throws IOException {
        for (ZipEntry e; (e = z.getNextEntry()) != null;) {
            if (e.isDirectory()) continue;
            String name = basename(e.getName()).toLowerCase(Locale.ROOT);
            if (firmware(name,e.getSize()) != null || name.endsWith(".tgc")) return true;
            if (name.endsWith(".bin") && cartridge(z,e.getSize())) return true;
            if (outer && name.endsWith(".zip")) return probe(new ZipInputStream(z),false);
            if (!name.endsWith(".xml") || e.getSize() < 0 || e.getSize() > 65536) break;
        }
        return false;
    }

    public static String basename(String path) {
        String name = path.replace('\\', '/');
        return name.substring(name.lastIndexOf('/') + 1);
    }

    public interface EntryReader { void read(String name, ZipInputStream in) throws IOException; }

    public static void readArchives(File file, EntryReader reader) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            readEntries(zip, reader, true);
        }
    }

    private static boolean readEntries(ZipInputStream zip, EntryReader reader, boolean outer) throws IOException {
        boolean found = false;
        for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
            if (entry.isDirectory()) continue;
            String name = basename(entry.getName());
            String lower = name.toLowerCase(Locale.ROOT);
            if (outer && lower.endsWith(".zip")) {
                found |= readEntries(new ZipInputStream(zip), reader, false);
            } else if (lower.endsWith(".bin") || lower.endsWith(".tgc")) {
                reader.read(name, zip);
                found = true;
            } else {
                // Some exported collections end partway through an unrelated metadata file.
                // Complete cartridge or firmware members still have individually verified CRCs.
                try { zip.closeEntry(); }
                catch (EOFException | ZipException trailingMetadata) {
                    if (outer && found && lower.endsWith("_meta.sqlite")) return true;
                    throw trailingMetadata;
                }
                continue;
            }
            zip.closeEntry();
        }
        return found;
    }
}
