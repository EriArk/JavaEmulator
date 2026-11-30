// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.snowfish;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SnowFishPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import ru.playsoftware.j2meloader.config.ProfileModel;

public final class SnowFishLibrary extends CartridgeLibrary {
    public SnowFishLibrary() { super("snowfish", SnowFishActivity.class); }
    @Override protected String platformName(Properties p) { return "SnowFish / STEP"; }
    @Override protected int platformId(Properties p) { return 70; }
    @Override protected int firstCardId() { return -870000000; }
    @Override protected String variant(Properties p) { return "SnowFish"; }
    @Override protected String filename(Properties p) { return "game." + p.getProperty("format", "app"); }
    @Override protected void configureProfile(ProfileModel profile) { /* Use the shared phone keypad mappings. */ }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".app"); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!cartridge(name)) throw new IOException("Choose a SnowFish APP or game ZIP");
        try (InputStream in = new FileInputStream(file)) { SnowFishPackage.validate(in, file.length()); }
    }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) return super.inspect(c, file, name, info);
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry main = null;
            ZipEntry lastApp = null;
            int files = 0, apps = 0;
            for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
                ZipEntry entry = it.nextElement();
                if (entry.isDirectory()) continue;
                files++;
                if (!cartridge(entry.getName())) continue;
                apps++;
                lastApp = entry;
                String base = new File(entry.getName()).getName().toLowerCase(Locale.ROOT);
                if (!base.contains("res") && !base.contains(".pak")) {
                    if (main != null) throw new IOException("Choose a ZIP containing one SnowFish game");
                    main = entry;
                }
            }
            if (apps == 0 || (apps > 1 && main == null)) throw new IOException("No unique SnowFish application in ZIP");
            if (main == null) main = lastApp;
            if (files > 1) {
                try (InputStream in = zip.getInputStream(main)) { SnowFishPackage.validate(in, main.getSize()); }
                info.setProperty("format", "zip");
                return SourceIdentity.sha256(file);
            }
        }
        return super.inspect(c, file, name, info);
    }
}
