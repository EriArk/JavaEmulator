// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Consume the regular files selected by MotoEzxLibrary and MotoMagxLibrary.
 * Keep the launch directory and optional EZX memory card in one virtual tree.
 * A launcher is never interpreted as a shell command. */
final class MotoProgram {
    private final Map<String, ZipFile> files = new TreeMap<>();
    private long remaining = 256L << 20;

    private void collect(ZipFile zip, boolean companion) throws IOException {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry item = entries.nextElement();
            if (item.isDirectory()) continue;
            String name = item.getName();
            if ((companion && !name.startsWith("games/data/")) ||
                    name.getBytes(StandardCharsets.UTF_8).length > 1024 ||
                    name.indexOf('\\') != -1 || name.chars().anyMatch(c -> c < 32 || c == 127))
                throw new IOException("Invalid Motorola file name");
            for (String part : name.split("/", -1))
                if (part.isEmpty() || part.equals(".") || part.equals(".."))
                    throw new IOException("Invalid Motorola directory");
            if (files.size() >= 2048 || item.getSize() < 0 || item.getSize() > remaining)
                throw new IOException("Motorola game exceeds standalone storage capacity");
            remaining -= item.getSize();
            if (files.put(name, zip) != null) throw new IOException("Duplicate Motorola game file");
        }
    }

    private static void word(DataOutputStream out, int value) throws IOException {
        out.writeInt(Integer.reverseBytes(value));
    }

    private static void copy(ZipFile zip, String name, DataOutputStream out, byte[] buffer) throws IOException {
        ZipEntry item = zip.getEntry(name);
        byte[] path = name.getBytes(StandardCharsets.UTF_8);
        word(out, path.length);
        word(out, (int)item.getSize());
        out.write(path);
        CRC32 crc = new CRC32();
        long left = item.getSize();
        try (InputStream in = zip.getInputStream(item)) {
            while (left > 0) {
                int n = in.read(buffer, 0, (int)Math.min(buffer.length, left));
                if (n <= 0) throw new IOException("Truncated Motorola file");
                out.write(buffer, 0, n);
                crc.update(buffer, 0, n);
                left -= n;
            }
            if (in.read() != -1 || crc.getValue() != item.getCrc())
                throw new IOException("Damaged Motorola file");
        }
    }

    private void write(File payload, Properties info, DataOutputStream out) throws IOException {
        String machine = info.getProperty("machine", "");
        boolean ezx = "motoezx".equals(machine);
        if (!ezx && !"motomagx".equals(machine)) throw new IOException("Unknown Motorola model");
        File card = new File(payload.getParentFile(), "carddata.zip");
        String entry = info.getProperty("entry", "");
        try (ZipFile game = new ZipFile(payload);
             ZipFile data = ezx && card.exists() ? new ZipFile(card) : null) {
            collect(game, false);
            if (files.remove(entry) != game) throw new IOException("Missing Motorola program");
            ZipEntry elf = game.getEntry(entry);
            if (elf.getSize() < 52 || elf.getSize() > (16 << 20)) throw new IOException("Invalid ARM program size");
            byte[] h = new byte[52];
            try (DataInputStream in = new DataInputStream(game.getInputStream(elf))) {
                in.readFully(h);
            }
            if (h[0] != 127 || h[1] != 'E' || h[2] != 'L' || h[3] != 'F' || h[4] != 1 || h[5] != 1 ||
                    h[6] != 1 || h[16] != 2 || h[17] != 0 || h[18] != 40 || h[19] != 0 ||
                    (ezx ? h[39] != 0 : h[39] != 4 && h[39] != 5))
                throw new IOException("ARM program does not match this Motorola model");
            if (data != null) collect(data, true);
            if (files.containsKey(entry) || files.size() >= 2048)
                throw new IOException("Conflicting Motorola card data or too many files");
            word(out, 0x31544f4d); // MOT1
            word(out, ezx ? 87 : 88);
            word(out, files.size() + 1);
            byte[] buffer = new byte[32768];
            copy(game, entry, out, buffer);
            for (Map.Entry<String, ZipFile> item : files.entrySet()) copy(item.getValue(), item.getKey(), out, buffer);
        }
    }

    static File create(File payload, Properties info, File cache) throws IOException {
        File file = File.createTempFile("motorola-", ".mot", cache);
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
                new MotoProgram().write(payload, info, out);
            }
            return file;
        } catch (IOException | RuntimeException failure) {
            Files.deleteIfExists(file.toPath());
            throw failure;
        }
    }
}
