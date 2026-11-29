/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.Properties;
import java.util.zip.ZipFile;
import ru.playsoftware.j2meloader.catalog.RZoneCartridge;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;
import ru.playsoftware.j2meloader.input.PlatformControls;

public final class RZoneLibrary extends ManagedGameLibrary {
    public RZoneLibrary() { super("rzone", RZoneActivity.class); }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        RZoneCartridge cartridge;
        try (ZipFile zip = new ZipFile(file)) {
            cartridge = RZoneCartridge.identify(zip);
        }
        if (cartridge == null) throw new IOException("Choose an R-Zone cartridge ZIP with its program and LCD artwork.");
        info.setProperty("title", cartridge.title);
        info.setProperty("machine", cartridge.machine);
        return cartridge.regions.normalize(file);
    }

    File installed(Context context, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid R-Zone game ID");
        File dir = new File(root(context), id);
        RZoneCartridge cartridge = RZoneCartridge.named(load(dir).getProperty("machine"));
        if (cartridge == null) throw new IOException("Unknown R-Zone cartridge");
        File game = new File(dir, cartridge.machine + ".zip");
        if (!game.isFile()) throw new IOException("Import the R-Zone cartridge again.");
        return game;
    }

    static void mappings(ProfileModel profile) { LibretroKeys.defaultMappings(profile, PlatformControls.DELETE, '#'); }
    @Override protected void configureProfile(ProfileModel profile) { mappings(profile); }
    @Override protected String filename(Properties info) {
        RZoneCartridge cartridge = RZoneCartridge.named(info.getProperty("machine"));
        return cartridge == null ? "unknown.zip" : cartridge.machine + ".zip";
    }
    @Override protected String variant(Properties info) { return "HeadGear"; }
    @Override protected int firstCardId() { return -970000000; }
    @Override protected int platformId(Properties info) { return 42; }
    @Override protected String platformName(Properties info) { return "Tiger R-Zone"; }
}
