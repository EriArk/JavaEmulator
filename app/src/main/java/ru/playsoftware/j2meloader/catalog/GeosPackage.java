// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.Charset;
import java.util.*;
import java.util.zip.*;

public final class GeosPackage {
    private GeosPackage() {}
    public static String title(InputStream in) throws IOException {
        byte[] h = new byte[0x138];
        try {
            new DataInputStream(in).readFully(h);
        } catch (EOFException shortFile) {
            return null;
        }
        if ((h[0] & 255) != 0xc7 || h[1] != 'E' || (h[2] & 255) != 0xc1 || h[3] != 'S' || h[0x134] != 'a'
            || h[0x135] != 'p' || h[0x136] != 'p')
            return null;
        int end = 4;
        while (end < 40 && h[end] != 0)
            end++;
        String title = new String(h, 4, end - 4, Charset.forName("IBM437")).trim();
        return title.isEmpty() ? null : title;
    }
    public static boolean inZip(ZipFile zip) throws IOException {
        for (ZipEntry e : Collections.list(zip.entries())) {
            if (!e.getName().toLowerCase(Locale.ROOT).endsWith(".geo"))
                continue;
            try (InputStream in = zip.getInputStream(e)) {
                if (title(in) != null)
                    return true;
            }
        }
        return false;
    }
}
