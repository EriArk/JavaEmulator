/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.thumby;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import ru.playsoftware.j2meloader.catalog.Rp2040SystemImage;
import java.nio.file.*;

/** Recognize the RP2040 boot ROM and flashable UF2 records independently of the picker's filename. */
final class ThumbyFirmware {
    static final String BOOT = Rp2040SystemImage.BOOT;
    static final String FLASH = Rp2040SystemImage.FLASH;
    private static final int FLASH_SIZE = 2 * 1024 * 1024;

    static File directory(Context c) { return new File(StoragePaths.library(c), "thumby/system"); }

    static void install(Context c, Uri uri) throws IOException {
        Path dir = Files.createDirectories(directory(c).toPath());
        Path temp = Files.createTempFile(dir, ".firmware-", ".tmp");
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri);
                 OutputStream out = Files.newOutputStream(temp)) {
                if (in == null) throw new IOException("Cannot open Thumby system file");
                byte[] buffer = new byte[8192];
                long size = 0;
                for (int n; (n = in.read(buffer)) != -1;) {
                    size += n;
                    if (size > 2L * FLASH_SIZE) throw new IOException("Thumby system file is too large");
                    out.write(buffer, 0, n);
                }
            }
            Files.move(temp, dir.resolve(identify(temp)), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }

    static String identify(Path file) throws IOException {
        return Rp2040SystemImage.identify(file);
    }
}
