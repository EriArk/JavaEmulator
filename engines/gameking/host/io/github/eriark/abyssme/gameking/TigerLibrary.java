/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import java.io.*;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.LcdMachineSet;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class TigerLibrary extends ManagedGameLibrary {
    public TigerLibrary() { super("tigerlcd", TigerActivity.class); }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        String id = LcdMachineSet.TIGER_BATMAN.normalize(file);
        info.setProperty("title", "Batman: The Animated Series");
        return id;
    }
    static File artworkDir(Context context) {
        return new File(io.github.eriark.abyssme.storage.StoragePaths.library(context), "tigerlcd/system/artwork");
    }

    @Override public void installSystemFile(Context context, android.net.Uri uri, String model) throws IOException {
        File dir = artworkDir(context);
        java.nio.file.Files.createDirectories(dir.toPath());
        File temp = File.createTempFile("art-", ".zip", dir);
        try {
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Could not open the artwork ZIP.");
                java.nio.file.Files.copy(in, temp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(temp)) {
                if (zip.getEntry("default.lay") == null || zip.getEntry("bg.jpg") == null)
                    throw new IOException("Choose the Batman artwork ZIP containing default.lay and bg.jpg.");
            }
            java.nio.file.Files.move(temp.toPath(), new File(dir, "tbatmana.zip").toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            temp.delete();
        }
    }

    File installed(Context context, String id) throws IOException {
        if (id == null || !id.matches("[0-9a-f]{64}")) throw new IOException("Invalid Tiger LCD package");
        File rom = new File(new File(root(context), id), "tbatmana.zip");
        if (!rom.isFile()) throw new IOException("Import the Batman: The Animated Series ROM ZIP first.");
        return rom;
    }
    @Override protected void configureProfile(ProfileModel profile) { LibretroKeys.defaultMappings(profile); }
    @Override protected String filename(Properties info) { return "tbatmana.zip"; }
    @Override protected String variant(Properties info) { return "Tiger 72-505"; }
    @Override protected int firstCardId() { return -980000000; }
    @Override protected int platformId(Properties info) { return 41; }
    @Override protected String platformName(Properties info) { return "Tiger LCD"; }
}
