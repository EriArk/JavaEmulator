// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.coolbar;

import android.content.Context;
import java.io.*;
import java.util.Locale;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.CoolbarPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import ru.playsoftware.j2meloader.handheld.NativeGameArchive;

public final class CoolbarLibrary extends CartridgeLibrary {
    public CoolbarLibrary() { super("coolbar", CoolbarActivity.class); }
    @Override protected String platformName(Properties info) { return "Coolbar / CBE"; }
    @Override protected int platformId(Properties info) { return 72; }
    @Override protected int firstCardId() { return -890000000; }
    @Override protected String variant(Properties info) { return "CBE"; }
    @Override protected void configureProfile(ProfileModel profile) { /* Shared phone keypad. */ }
    @Override protected boolean cartridge(String path) { return path.toLowerCase(Locale.ROOT).endsWith(".cbe"); }
    @Override protected String packageArtMarker() { return "coolbar-icon-v1"; }
    @Override protected void extractInstalledArt(File game, File directory) throws IOException {
        File target = new File(directory, "icon.png");
        if (target.exists()) return;
        byte[] icon = CoolbarPackage.icon(game);
        if (icon != null) CoolbarIcon.write(icon, target);
    }
    @Override protected String filename(Properties info) {
        String entry = info.getProperty("entry");
        if (entry == null) return "game.cbe";
        try { return "content/" + NativeGameArchive.relative(entry); }
        catch (IOException e) { throw new IllegalArgumentException("Invalid installed game path", e); }
    }
    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        String bundle = null;
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            bundle = SourceIdentity.sha256(file);
            name = new File(NativeGameArchive.unpack(file, info, this::cartridge, false)).getName();
            info.setProperty("title", name.substring(0, name.length() - 4));
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            if (!cartridge(name) || !CoolbarPackage.matches(in, file.length())) throw new IOException("No CBE resource directory found");
        }
        return info.containsKey("entry") ? bundle : SourceIdentity.sha256(file);
    }
}
