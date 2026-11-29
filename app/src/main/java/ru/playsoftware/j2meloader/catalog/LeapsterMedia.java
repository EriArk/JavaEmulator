// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class LeapsterMedia {
    public static final int SHELF = 53;
    public static final int BIOS_SIZE = 2 * 1024 * 1024;
    private static Set<Long> known;

    private LeapsterMedia() {}

    public static boolean image(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".bin") || n.endsWith(".leapster");
    }

    public static String firmware(long size, long crc) {
        if (size == BIOS_SIZE && crc == 0xaf05e5a0L) return "155-10072-a.bin";
        if (size == 8 * 1024 * 1024) {
            if (crc == 0x57bde604L) return "152-12659_m9.bin";
            if (crc == 0xfa94d9a7L) return "152-12206_0.6.bin";
            if (crc == 0x4d223022L) return "152-12076_b5.bin";
            if (crc == 0x9639b3aeL) return "152-11265_2.1.bin";
            if (crc == 0xb466e14dL) return "leapster2_1004.bin";
            if (crc == 0xa69ed8caL) return "leapster2_1006.bin";
            if (crc == 0xb43345e7L) return "leapster2_1008.bin";
        }
        return null;
    }

    private static synchronized Set<Long> cartridges(Context c) throws IOException {
        if (known == null) {
            Set<Long> checksums = new HashSet<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("leapster-cart-crcs.txt"), "US-ASCII"))) {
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
