// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bb10;

import android.content.Context;
import java.io.*;
import java.util.Properties;
import java.util.zip.ZipFile;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class Bb10Library extends ManagedGameLibrary {
    public Bb10Library() { super("bb10", Bb10GameActivity.class); }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            WebWorksBar game = WebWorksBar.read(zip);
            info.setProperty("title", game.title);
            info.setProperty("version", game.version);
        }
        return SourceIdentity.sha256(file);
    }
    @Override protected void extractInstalledArt(File file, File directory) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            GameArtwork.extractArchive(file, directory, WebWorksBar.read(zip).icon, true);
        }
    }
    @Override protected String filename(Properties info) { return "game.bar"; }
    @Override protected int platformId(Properties info) { return 81; }
    @Override protected String platformName(Properties info) { return "BlackBerry 10"; }
    @Override protected int firstCardId() { return -469000000; }
    @Override protected String variant(Properties info) { return "WebWorks " + info.getProperty("version", ""); }
}
