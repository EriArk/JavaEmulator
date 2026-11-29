/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** A machine with fixed-size ROM regions and an SVG segment mask. */
public final class LcdMachineSet {
    public static final LcdMachineSet TIGER_BATMAN = new LcdMachineSet("Tiger LCD",
            new String[]{"n81.program", "n81.melody", "tbatmana.svg"}, new int[]{4096, 256, 2 * 1024 * 1024});
    private final String label;
    private final String[] names;
    private final int[] sizes;
    LcdMachineSet(String label, String[] names, int[] sizes) {
        this.label = label;
        this.names = names;
        this.sizes = sizes;
    }
    private static String basename(ZipEntry e) {
        String name = e.getName().replace('\\', '/');
        return name.substring(name.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
    }
    boolean recognizes(ZipFile zip) {
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            String name = basename(it.nextElement());
            if (Arrays.asList(names).contains(name)) return true;
        }
        return false;
    }

    public String normalize(File source) throws IOException {
        ZipEntry[] regions = new ZipEntry[names.length];
        Path packed = Files.createTempFile(source.getParentFile().toPath(), "lcd-", ".zip");
        try {
            try (ZipFile zip = new ZipFile(source);
                 ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(packed))) {
                for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
                    ZipEntry entry = it.nextElement();
                    int index = Arrays.asList(names).indexOf(basename(entry));
                    if (index < 0) continue;
                    if (regions[index] != null) throw new IOException("Duplicate " + label + " region: " + names[index]);
                    regions[index] = entry;
                }
                for (int i = 0; i < regions.length; i++) {
                    ZipEntry entry = regions[i];
                    if (entry == null) throw new IOException("Missing " + label + " file: " + names[i]);
                    long size = entry.getSize();
                    if (size < 1 || size > sizes[i] || (i < names.length - 1 && size != sizes[i]))
                        throw new IOException("Unexpected size for " + names[i]);
                    // Stored entries give a stable package identity independent of the original packing.
                    ZipEntry target = new ZipEntry(names[i]);
                    target.setMethod(ZipEntry.STORED);
                    target.setTime(0);
                    target.setSize(size);
                    target.setCrc(entry.getCrc());
                    out.putNextEntry(target);
                    try (InputStream in = zip.getInputStream(entry)) {
                        byte[] buffer = new byte[8192];
                        long total = 0;
                        for (int n; (n = in.read(buffer)) != -1;) {
                            total += n;
                            if (total > size) throw new IOException("Damaged " + label + " file: " + names[i]);
                            out.write(buffer, 0, n);
                        }
                    }
                    out.closeEntry();
                }
            }
            Files.move(packed, source.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return SourceIdentity.sha256(source);
        } finally {
            Files.deleteIfExists(packed);
        }
    }
}
