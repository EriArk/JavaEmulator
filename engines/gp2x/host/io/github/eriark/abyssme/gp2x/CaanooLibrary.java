// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import ru.playsoftware.j2meloader.applist.GameArtwork;

public final class CaanooLibrary extends Gp2xLibrary {
    public CaanooLibrary() { super("caanoo"); }
    @Override protected int platformId(Properties info) { return 58; }
    @Override protected String platformName(Properties info) { return "Caanoo"; }
    @Override protected String variant(Properties info) { return "Caanoo"; }
    @Override protected int firstCardId() { return -857000000; }

    @Override protected String inspect(Context context, File input, String name, Properties info) throws IOException {
        String id = super.inspect(context, input, name, info);
        if (!"true".equals(info.getProperty("archive"))) return id;
        readManifest(input,info,false);
        if (ru.playsoftware.j2meloader.BuildConfig.GP2X_PORTABLE)
            Gp2xProgram.validate(input,info,"caanoo");
        return id;
    }

    static void readManifest(File input, Properties info, boolean matchEntry) throws IOException {
        try (ZipFile zip = new ZipFile(input, StandardCharsets.ISO_8859_1)) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (!entry.getName().toLowerCase(Locale.ROOT).endsWith(".ini") || entry.getSize() > 65536) continue;
                Properties fields = new Properties();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        zip.getInputStream(entry), StandardCharsets.UTF_8))) {
                    boolean inInfo = false;
                    String line;
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.startsWith("[")) { inInfo = line.equalsIgnoreCase("[info]"); continue; }
                        int eq = line.indexOf('=');
                        if (!inInfo || eq < 1) continue;
                        String value = line.substring(eq + 1).trim();
                        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\""))
                            value = value.substring(1, value.length()-1);
                        fields.setProperty(line.substring(0, eq).trim().toLowerCase(Locale.ROOT), value);
                    }
                }
                String launcher = resolve(zip, entry, fields.getProperty("path", ""));
                if (launcher == null || (matchEntry && !launcher.equals(info.getProperty("entry")))) continue;
                info.setProperty("entry", launcher);
                String title = fields.getProperty("name", "").trim();
                if (!title.isEmpty() && !title.equalsIgnoreCase(info.getProperty("title")))
                    info.setProperty("title", title);
                String icon = resolve(zip, entry, fields.getProperty("icon", ""));
                if (icon != null) {
                    try { GameArtwork.extractArchive(input, input.getParentFile(), icon, false); }
                    catch (IOException | IllegalArgumentException e) { android.util.Log.d("GamePark", "Optional icon unavailable", e); }
                }
                break;
            }
        }
    }

    private static String resolve(ZipFile zip, ZipEntry manifest, String path) {
        while (path.startsWith("/")) path = path.substring(1);
        if (path.isEmpty()) return null;
        String directory = manifest.getName().substring(0, manifest.getName().lastIndexOf('/') + 1);
        ZipEntry target = zip.getEntry(directory + path);
        if (target == null) target = zip.getEntry(path);
        return target == null || target.isDirectory() ? null : target.getName();
    }
}
