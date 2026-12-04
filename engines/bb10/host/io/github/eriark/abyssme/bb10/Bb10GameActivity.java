// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bb10;

import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.handheld.PackagedWebActivity;

public final class Bb10GameActivity extends PackagedWebActivity {
    private ZipFile zip;
    private boolean landscape;
    @Override protected String engine() { return "bb10"; }
    @Override protected String platformTitle() { return "BlackBerry 10"; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected int[][] sizes() {
        return landscape ? new int[][]{{1280,768},{768,1280},{720,720}} : new int[][]{{768,1280},{1280,768},{720,720}};
    }
    @Override protected String openGame(String id) throws IOException {
        zip = new ZipFile(new File(StoragePaths.library(this), "bb10/packages/" + id + "/game.bar"));
        WebWorksBar game = WebWorksBar.read(zip);
        landscape = "landscape".equalsIgnoreCase(game.orientation);
        return game.start;
    }
    @Override protected String originSuffix() { return ".bb10.invalid"; }
    @Override protected InputStream openResource(String path) throws IOException {
        ZipEntry entry = zip.getEntry("native" + path);
        if (entry == null || entry.isDirectory()) throw new FileNotFoundException(path);
        return zip.getInputStream(entry);
    }
    @Override protected void closeGame() {
        if (zip != null) try { zip.close(); } catch (IOException ignored) {}
    }
}
