// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.handheld.PackagedWebActivity;

public final class SailfishWebActivity extends PackagedWebActivity {
    private ZipFile assets;
    @Override protected String engine() { return "sailfish"; }
    @Override protected String platformTitle() { return "Sailfish OS"; }
    @Override protected String originSuffix() { return ".sailfish.invalid"; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected int[][] sizes() { return new int[][]{{540,960},{480,800},{960,540}}; }
    @Override protected String openGame(String id) throws IOException {
        SailfishLibrary library = new SailfishLibrary();
        File dir = library.installed(this,id);
        if (!"web".equals(library.metadata(dir).getProperty("runtime"))) {
            throw new IOException("This game needs the native Sailfish guest.");
        }
        assets = new ZipFile(new File(dir,"web.zip"));
        return "/" + library.metadata(dir).getProperty("entry");
    }
    @Override protected InputStream openResource(String path) throws IOException {
        ZipEntry e = assets.getEntry(path.substring(1));
        if (e == null || e.isDirectory()) throw new FileNotFoundException();
        return assets.getInputStream(e);
    }
    @Override protected void closeGame() {
        if (assets != null) try { assets.close(); } catch (IOException ignored) {}
    }
}
