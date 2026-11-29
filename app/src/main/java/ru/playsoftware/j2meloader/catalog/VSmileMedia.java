// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class VSmileMedia {
    public static final int SHELF = 52;
    public static final int MAX_CART = 16 * 1024 * 1024;
    public static final int BIOS_SIZE = 2 * 1024 * 1024;
    private static Set<Long> known;

    private VSmileMedia() {}

    public static boolean image(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".bin") || n.endsWith(".u1") || n.endsWith(".u3") || n.endsWith(".vsmile");
    }

    public static String firmware(long size, long crc) {
        if (size != BIOS_SIZE) return null;
        if (crc == 0x387fbc24L || crc == 0x11f1b416L) return "v103";
        if (crc == 0x0cd0bdf5L) return "v102";
        if (crc == 0x205c5296L) return "v100";
        return null;
    }

    private static synchronized Set<Long> cartridges(Context c) throws IOException {
        if (known == null) {
            Set<Long> checksums = new HashSet<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("vsmile-cart-crcs.txt"), "US-ASCII"))) {
                for (String line; (line = r.readLine()) != null;) checksums.add(Long.parseLong(line, 16));
            }
            known = checksums;
        }
        return known;
    }

    public static boolean recognized(Context c, long size, long crc) throws IOException {
        return firmware(size, crc) != null || cartridges(c).contains(crc);
    }

    public static boolean archive(Context c, ZipFile zip) throws IOException {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry e = entries.nextElement();
            if (!e.isDirectory() && image(e.getName()) && recognized(c,e.getSize(),e.getCrc())) return true;
        }
        return false;
    }
}
