/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.util.Locale;
import java.util.zip.*;

/** Both hardware regions are user content. Normalize their paths and order for MAME and deduplication. */
public final class BallSet {
    public static final String MACHINE = "gnw_ball";
    public static final String ARCHIVE = MACHINE + ".zip";
    private static final String PROGRAM = "ac-01", SCREEN = MACHINE + ".svg";
    private byte[] program, screen;

    public static boolean region(String path) {
        String name = basename(path);
        return PROGRAM.equals(name) || SCREEN.equals(name);
    }

    private static String basename(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return path.substring(slash + 1).toLowerCase(Locale.ROOT);
    }

    public void read(String path, InputStream in) throws IOException {
        boolean cpu = PROGRAM.equals(basename(path));
        if ((cpu ? program : screen) != null) throw new IOException("Duplicate Ball region: " + basename(path));
        int limit = cpu ? 1856 : 2 * 1024 * 1024;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) != -1;) {
            if (n > limit - out.size()) throw new IOException("Oversized Ball region: " + basename(path));
            out.write(buffer, 0, n);
        }
        if (out.size() == 0 || cpu && out.size() != 1856) throw new IOException("Invalid Ball region: " + basename(path));
        if (cpu) program = out.toByteArray();
        else screen = out.toByteArray();
    }

    public InputStream archive() throws IOException {
        if (program == null || screen == null) throw new IOException("Missing Ball file: " + (program == null ? PROGRAM : SCREEN));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            write(zip, PROGRAM, program);
            write(zip, SCREEN, screen);
        }
        return new ByteArrayInputStream(out.toByteArray());
    }

    private static void write(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0);
        entry.setMethod(ZipEntry.STORED);
        CRC32 crc = new CRC32();
        crc.update(bytes);
        entry.setSize(bytes.length);
        entry.setCrc(crc.getValue());
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }
}
