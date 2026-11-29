// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import ru.playsoftware.j2meloader.catalog.*;

public final class LeapsterLibrary extends CartridgeFirmwareLibrary {
    public LeapsterLibrary() { super("leapster", LeapsterActivity.class, "Leapster", new byte[]{'L','E','A','P'}); }

    enum Console {
        ORIGINAL("Leapster", "leapster", 512, new String[][] {
                {"uni15","155-10072-a.bin"}, {"us21","152-11265_2.1.bin"}, {"uk21","leapster2_1004.bin"},
                {"ger21","leapster2_1006.bin"}, {"sp10","leapster2_1008.bin"}}),
        SECOND("Leapster 2", "leapster2", 128 * 1024, new String[][] {
                {"2xcip3_m9","152-12659_m9.bin"}, {"2x_06","152-12206_0.6.bin"}, {"connb5","152-12076_b5.bin"}});

        final String label, driver;
        final int storageSize;
        final String[][] revisions;

        Console(String label, String driver, int storageSize, String[][] revisions) {
            this.label = label;
            this.driver = driver;
            this.storageSize = storageSize;
            this.revisions = revisions;
        }

        File biosDirectory(Context context) { return new File(systemRoot(context), driver); }

        int installedRevision(Context context) {
            for (int i = 0; i < revisions.length; i++) {
                if (new File(biosDirectory(context), revisions[i][1]).isFile()) return i;
            }
            return -1;
        }
    }

    static File systemRoot(Context c) { return new File(StoragePaths.library(c), "leapster/system"); }

    @Override protected boolean isImage(String name) { return LeapsterMedia.image(name); }

    @Override protected boolean foreignFirmware(int size, long crc) {
        // The TV and L-MAX consoles use different BIOS images.
        if (size == 2 * 1024 * 1024 && crc == 0x194cc724L) return true;
        return size == 8 * 1024 * 1024 && (crc == 0xe1140475L || crc == 0x80bb4e58L);
    }

    @Override protected boolean installBios(Context context, Path image, int size, long crc) throws IOException {
        String revision = LeapsterMedia.firmware(size, crc);
        if (revision == null) return false;
        for (Console model : Console.values()) {
            for (String[] entry : model.revisions) {
                if (revision.equals(entry[1])) {
                    GameKingLibrary.copyFirmware(image.toFile(), new File(model.biosDirectory(context), revision));
                    return true;
                }
            }
        }
        return false;
    }
    @Override protected int platformId(Properties p) { return LeapsterMedia.SHELF; }
    @Override protected int firstCardId() { return -860000000; }
    @Override protected String platformName(Properties p) { return "Leapster"; }
}
