// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.net.Uri;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.woesss.j2me.jar.Descriptor;

public final class EzplusPackages {
    public static final int SHELF = 51;
    private EzplusPackages() {}

    public static boolean isKjx(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".kjx");
    }

    public static void mark(File dir, Descriptor descriptor) throws IOException {
        String profile = descriptor.getAttrs().get("MicroEdition-Profile");
        boolean carrier = "KJX".equals(descriptor.getAttrs().get("AbyssME-Container"))
                || profile != null && profile.toUpperCase(Locale.ROOT).startsWith("KDDIP-");
        File marker = new File(dir, ".ezplus");
        if (carrier) marker.createNewFile();
        else Files.deleteIfExists(marker.toPath());
    }

    public static boolean installed(File dir, AppItem item) {
        if (new File(dir, ".ezplus").isFile()) return true;
        // Earlier versions already validated KJX packages but stored them in the Java ME library.
        String source = item.getSourceUri();
        return source != null && isKjx(Uri.parse(source).getLastPathSegment())
                && new File(dir, "converted.dex").isFile();
    }
}
