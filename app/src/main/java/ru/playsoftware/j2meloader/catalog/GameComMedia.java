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

    // Inspect the central directory first. In a streaming ZIP the size of a
    // deflated member may still be unknown when getNextEntry returns it.
    static boolean recognizes(ZipFile zip) throws IOException {
        for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
            ZipEntry e = entries.nextElement();
            if (e.isDirectory()) continue;
            String name = basename(e.getName()).toLowerCase(Locale.ROOT);
            if (firmware(name, e.getSize()) != null || name.endsWith(".tgc")) return true;
            if (name.endsWith(".bin") && cartridgeSize(e.getSize())) {
                try (InputStream in = zip.getInputStream(e)) {
                    if (cartridge(in, e.getSize())) return true;
                }
            } else if (name.endsWith(".zip")) {
                try (ZipInputStream nested = new ZipInputStream(zip.getInputStream(e))) {
                    if (probe(nested, false)) return true;
                } catch (ZipException | EOFException | IllegalArgumentException invalid) {
                    // A nested file belonging to another platform need not be a readable ZIP.
                }
            }
        }
        return false;
    }

    // Some collections have complete games but a truncated trailing metadata
    // member and no central directory. The installer checks each member's CRC.
    static boolean recognizesPartial(File file) throws IOException {
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            return probe(z, true);
        } catch (ZipException | EOFException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean probe(ZipInputStream z, boolean outer) throws IOException {
        int metadataLeft = 65536;
        for (ZipEntry e; (e = z.getNextEntry()) != null;) {
            if (e.isDirectory()) continue;
            String name = basename(e.getName()).toLowerCase(Locale.ROOT);
            if (name.endsWith(".tgc")) return true;
            if (firmware(name, -1) != null) {
                long length = e.getSize();
                if (length < 0) length = boundedSize(z, 262144);
                return length >= 0 && firmware(name, length) != null;
            }
            if (name.endsWith(".bin")) return cartridge(z,e.getSize());
            if (outer && name.endsWith(".zip")) return probe(new ZipInputStream(z),false);
            int size = boundedSize(z, metadataLeft);
            if (size < 0) break;
            metadataLeft -= size;
        }
        return false;
    }

    private static int boundedSize(InputStream stream, int limit) throws IOException {
        int size = 0;
        byte[] buffer = new byte[4096];
        while (size <= limit) {
            int n = stream.read(buffer, 0, Math.min(buffer.length, limit - size + 1));
            if (n < 0) return size;
            size += n;
        }
        return -1;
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
