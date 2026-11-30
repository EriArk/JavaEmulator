// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Recognizes a Wave application at the archive root or inside a distributor's folder. */
public final class BadaPackage {
    private BadaPackage() {}
    public static String root(ZipFile zip) {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            String path = entries.nextElement().getName();
            String manifest = "Info/application.xml";
            if (!path.equals(manifest) && !path.endsWith("/" + manifest)) continue;
            String prefix = path.substring(0, path.length() - manifest.length());
            if (zip.getEntry(prefix + "Info/manifest.xml") != null && zip.stream().anyMatch(e ->
                    e.getName().startsWith(prefix + "Data/") && e.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".s3e")))
                return prefix;
        }
        return null;
    }
    private static native boolean hasBadaManifest(String source);
    private static native void convertRar(String source, String target) throws IOException;

    public static void unpack(File source, File output) throws IOException {
        System.loadLibrary("abyssbadarar");
        convertRar(source.getPath(), output.getPath());
    }
    static boolean recognizesRar(Context context, Uri uri) throws IOException {
        System.loadLibrary("abyssbadarar");
        if ("file".equals(uri.getScheme())) return hasBadaManifest(uri.getPath());
        File tmp = File.createTempFile("bada-", ".rar", context.getCacheDir());
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open archive");
            Files.copy(in, tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return hasBadaManifest(tmp.getPath());
        } finally { Files.deleteIfExists(tmp.toPath()); }
    }
}
