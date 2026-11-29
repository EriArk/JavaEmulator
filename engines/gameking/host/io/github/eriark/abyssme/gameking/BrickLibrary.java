/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import java.io.*;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.BrickSet;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class BrickLibrary extends ManagedGameLibrary {
    public BrickLibrary() { super("brick", BrickGameActivity.class); }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        String id = BrickSet.normalize(file);
        info.setProperty("title", "Brick Game 96 in 1");
        return id;
    }
    File installed(Context context, String id) throws IOException {
        if (id == null || !id.matches("[0-9a-f]{64}")) throw new IOException("Invalid Brick Game package");
        File rom = new File(new File(root(context), id), BrickSet.MACHINE + ".zip");
        if (!rom.isFile()) throw new IOException("Import the E-23 Plus Mark II ZIP first.");
        return rom;
    }
    @Override protected void configureProfile(ProfileModel profile) { LibretroKeys.defaultMappings(profile); }
    @Override protected String filename(Properties info) { return BrickSet.MACHINE + ".zip"; }
    @Override protected String variant(Properties info) { return "E-23 Plus Mark II"; }
    @Override protected int firstCardId() { return -1040000000; }
    @Override protected int platformId(Properties info) { return 38; }
    @Override protected String platformName(Properties info) { return "Brick Game"; }
}
