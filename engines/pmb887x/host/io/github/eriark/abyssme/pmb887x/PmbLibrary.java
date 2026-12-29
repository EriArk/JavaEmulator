// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.content.Context;
import java.io.*;
import java.util.*;
import io.github.eriark.abyssme.pmb887x.bridge.BuildConfig;
import ru.playsoftware.j2meloader.catalog.SiemensFlash;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.PlatformControls;

public final class PmbLibrary extends ManagedGameLibrary {
    public PmbLibrary() { super("pmb887x", PmbActivity.class); }
    @Override protected int platformId(Properties info) { return SiemensFlash.SHELF; }
    @Override protected String platformName(Properties info) { return "Siemens / BenQ-Siemens"; }
    @Override protected String variant(Properties info) { return info.getProperty("model"); }
    @Override protected String filename(Properties info) { return "original.bin"; }
    @Override protected int firstCardId() { return -861000000; }
    @Override protected void configureProfile(ProfileModel profile) {
        ru.playsoftware.j2meloader.config.SharedProfiles.bindControls(profile, PlatformControls.forEngine("pmb887x"));
    }

    static Properties profiles(Context c) throws IOException {
        if (!BuildConfig.PORTABLE) return null;
        Properties profiles = new Properties();
        try (InputStream in = c.getAssets().open("pmb887x/roms.properties")) { profiles.load(in); }
        return profiles;
    }

    @Override protected String inspect(Context c, File input, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) PmbImages.unpack(input, profiles(c));
        String model;
        try (InputStream in = new FileInputStream(input)) { model = SiemensFlash.model(in, input.length()); }
        if (model == null) throw new IOException("Choose a full Siemens or BenQ-Siemens flash dump");
        String board = PmbImages.board(model);
        try (InputStream ignored = c.getAssets().open("pmb887x/board/" + board + ".toml")) {
            info.setProperty("board", board);
        } catch (FileNotFoundException missing) {
            throw new IOException("No board definition for " + model);
        }
        info.setProperty("model", model);
        info.setProperty("title", model + " · " + name.replaceFirst("(?i)\\.(zip|bin)$", ""));
        return SourceIdentity.sha256(input);
    }

    @Override protected void mergePackage(File stage, File target) throws IOException {
        PmbImages.merge(stage, target);
    }

    File packageDir(Context c, String id) throws IOException { if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Choose an installed phone"); return new File(root(c), id); }
    Properties info(File dir) throws IOException { return load(dir); }
}
