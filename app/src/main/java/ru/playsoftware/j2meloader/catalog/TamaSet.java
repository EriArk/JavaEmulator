/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class TamaSet {
    private TamaSet() {}
    public static int generation(String path, long crc) {
        if (crc==0x5c864cb1L) return 1;
        if (crc==0x9f97539eL) return 2;
        String name=path.replace('\\','/').toLowerCase(Locale.ROOT);
        switch (name.substring(name.lastIndexOf('/')+1)) {
            case "tama.b": case "tama.bin": return 1;
            case "tamag2.b": case "tamag2.bin": return 2;
            default: return 0;
        }
    }
    public static ZipEntry program(ZipFile zip, int generation) {
        for (Enumeration<? extends ZipEntry> it=zip.entries(); it.hasMoreElements();) {
            ZipEntry entry=it.nextElement();
            int model=generation(entry.getName(),entry.getCrc());
            if (model!=0 && entry.getSize()==12288 && (generation==0 || generation==model)) return entry;
        }
        return null;
    }
}
