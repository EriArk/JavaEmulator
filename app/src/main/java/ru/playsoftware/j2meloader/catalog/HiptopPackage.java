// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class HiptopPackage {
    private HiptopPackage() {}
    private static boolean bundle(InputStream stream) throws IOException {
        return stream.read() == 'B' && stream.read() == 'N' && stream.read() == 'D' && stream.read() == 'L';
    }
    public static boolean simulator(InputStream stream) throws IOException {
        try (ZipInputStream jar = new ZipInputStream(new BufferedInputStream(stream))) {
            for (ZipEntry e; (e=jar.getNextEntry()) != null;)
                if ("application.dat".equals(e.getName())) return bundle(jar);
        }
        return false;
    }
    public static boolean simulator(ZipFile jar) throws IOException {
        ZipEntry app = jar.getEntry("application.dat");
        if(app == null) return false;
        try(InputStream in=jar.getInputStream(app)) { return bundle(in); }
    }
    public static ZipEntry wrapped(ZipFile zip) throws IOException {
        ZipEntry result=null;
        for(ZipEntry entry : Collections.list(zip.entries())) {
            String path=entry.getName().toLowerCase(Locale.ROOT);
            if(entry.isDirectory() || path.startsWith("__macosx/") || !(path.endsWith(".bndl") || path.endsWith(".jar"))) continue;
            try(InputStream in=zip.getInputStream(entry)) {
                if(!(path.endsWith(".bndl") ? bundle(in) : simulator(in))) continue;
            }
            if(result != null) return null;
            result=entry;
        }
        return result;
    }
}
