// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import ru.playsoftware.j2meloader.catalog.*;

public final class VSmileLibrary extends CartridgeFirmwareLibrary {
    public VSmileLibrary() { super("vsmile", VSmileActivity.class, "V.Smile", new byte[]{'V','S','M'}); }

    static File biosRoot(Context c) { return new File(StoragePaths.library(c), "vsmile/system/vsmile"); }

    static String bios(Context c) throws IOException {
        for (String rev : new String[]{"v103","v102","v100"})
            if (new File(biosRoot(c), "vsmile_" + rev + ".bin").isFile()) return rev;
        throw new IOException("Install V.Smile system files from the platform library.");
    }

    @Override protected boolean isImage(String name) { return VSmileMedia.image(name); }

    @Override protected boolean installBios(Context context, Path image, int size, long crc) throws IOException {
        String revision = VSmileMedia.firmware(size, crc);
        if (revision == null) return false;
        if (crc == 0x11f1b416L) {
            byte[] bytes = Files.readAllBytes(image);
            for (int i = 0; i < bytes.length; i += 2) {
                byte first = bytes[i];
                bytes[i] = bytes[i+1];
                bytes[i+1] = first;
            }
            Files.write(image, bytes);
        }
        GameKingLibrary.copyFirmware(image.toFile(), new File(biosRoot(context), "vsmile_" + revision + ".bin"));
        return true;
    }
    @Override protected int platformId(Properties p) { return VSmileMedia.SHELF; }
    @Override protected int firstCardId() { return -850000000; }
    @Override protected String platformName(Properties p) { return "V.Smile Pocket"; }

    @Override protected String missingSystemFile(Context c, String id, String format) {
        try { bios(c); return null; }
        catch (IOException missing) { return c.getString(ru.playsoftware.j2meloader.R.string.platform_files_vsmile); }
    }
}
