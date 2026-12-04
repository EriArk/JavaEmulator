// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

/** Original Explorer application packages can be bzip2/tar or ZIP. */
public final class ExplorerMedia {
    private ExplorerMedia() {}
    private static final int MAX_ENTRIES = 16384;
    private static final long MAX_BYTES = 512L << 20;
    public static boolean safe(String name) {
        if (name.contains("\\") || name.indexOf(0) >= 0) return false;
        for (String part : name.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }
    private static Properties manifest(String name, InputStream in) throws IOException {
        if (!safe(name) || !(name.equals("meta.inf") || name.endsWith("/meta.inf"))) return null;
        Properties p = DidjPackage.metadata(in);
        if (!"LeapsterExplorer".equalsIgnoreCase(p.getProperty("Device")) ||
                !"Application".equalsIgnoreCase(p.getProperty("Type"))) return null;
        String entry = p.getProperty("AppSo", "");
        if (!safe(entry) || !entry.toLowerCase(Locale.ROOT).endsWith(".swf")) return null;
        p.setProperty("prefix", name.substring(0, name.length() - 8));
        return p;
    }
    public static Properties find(ZipFile zip) throws IOException {
        if (zip.size() > MAX_ENTRIES) return null;
        for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
            ZipEntry e = entries.nextElement();
            if (!e.getName().endsWith("meta.inf") || e.getSize() > 65536) continue;
            try (InputStream in = zip.getInputStream(e)) {
                Properties p = manifest(e.getName(), in);
                if (p != null && zip.getEntry(p.getProperty("prefix") + p.getProperty("AppSo")) != null) return p;
            }
        }
        return null;
    }
    public static boolean matches(InputStream input) throws IOException {
        BufferedInputStream in = new BufferedInputStream(input);
        in.mark(3);
        int first = in.read(), second = in.read();
        in.reset();
        if (first == 'B' && second == 'Z') return readTar(in, null);
        if (first == 'P' && second == 'K') try (ZipInputStream zip = new ZipInputStream(in)) {
            long bytes = 0;
            for (int i=0; i<MAX_ENTRIES; i++) {
                ZipEntry e = zip.getNextEntry();
                if (e == null) break;
                if (manifest(e.getName(), zip) != null) return true;
                byte[] buf = new byte[16384];
                for (int n; (n = zip.read(buf)) >= 0;) if ((bytes += n) > MAX_BYTES) return false;
            }
        }
        return false;
    }
    /** With an output, normalize the entire archive. With no output only identify the device. */
    public static boolean readTar(InputStream input, ZipOutputStream output) throws IOException {
        try (TarArchiveInputStream tar = new TarArchiveInputStream(new BZip2CompressorInputStream(input))) {
            long total = 0;
            int count = 0;
            byte[] buffer = new byte[32768];
            for (TarArchiveEntry e; (e = tar.getNextEntry()) != null;) {
                if (++count > MAX_ENTRIES) throw new IOException("Too many Explorer package files");
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (!e.isFile() || e.isSymbolicLink() || e.isLink() || !safe(name) ||
                        e.getSize() < 0 || e.getSize() > MAX_BYTES - total) throw new IOException("Invalid Explorer archive entry");
                total += e.getSize();
                if (output == null) {
                    if (manifest(name, tar) != null) return true;
                    continue;
                }
                output.putNextEntry(new ZipEntry(name));
                for (int n; (n = tar.read(buffer)) >= 0;) output.write(buffer, 0, n);
                output.closeEntry();
            }
            return false;
        }
    }
}
