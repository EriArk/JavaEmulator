// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.flash;

import android.net.Uri;
import java.io.*;
import org.json.*;
import static javax.microedition.lcdui.Canvas.*;

public final class ExplorerActivity extends FlashGameActivity {
    private static final String TITLE = "/LF/Bulk/ProgramFiles/title/";
    @Override protected String engine() { return "explorer"; }
    @Override protected String displayName() { return "Leapster Explorer"; }
    @Override protected FlashLibrary library() { return new ExplorerLibrary(); }
    @Override protected void configureMovie(JSONObject config) throws JSONException {
        config.put("url", TITLE + Uri.encode(game.info.getProperty("entry"), "/"));
        config.put("bootstrap", "/explorer/boot.swf");
    }
    @Override protected InputStream openResource(String path) throws IOException {
        if ("/explorer/boot.swf".equals(path)) return getAssets().open("explorer/boot.swf");
        if (path != null && path.startsWith(TITLE)) {
            String member = game.info.getProperty("prefix") + path.substring(TITLE.length());
            InputStream in = game.open(member);
            if (path.toLowerCase(java.util.Locale.ROOT).endsWith(".swf"))
                try {
                    return ExplorerSymbols.open(in, Uri.encode(path, "/"), this::systemResource);
                } catch (IOException unsupported) {
                    // Let the underlying player handle other SWF encodings and larger movies directly.
                    return game.open(member);
                }
            return in;
        }
        if (path != null && path.startsWith("/LF/Base/")) {
            if (path.matches("/LF/Base/PetResources/AnimPackage[^/]*\\.swf")) {
                File file = ExplorerLibrary.system(this);
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
                    java.util.List<String> parts = new java.util.ArrayList<>();
                    zip.stream().map(java.util.zip.ZipEntry::getName)
                            .filter(n -> n.matches("LF/Base/PetResources/PartPackage[^/]*\\.swf"))
                            .sorted().forEach(n -> parts.add("/" + n));
                    return ExplorerSymbols.animation(systemResource(path), parts, this::systemResource);
                } catch (IOException unsupported) {
                    return systemResource(path);
                }
            }
            return systemResource(path);
        }
        throw new FileNotFoundException();
    }
    private InputStream systemResource(String path) throws IOException {
        File file = ExplorerLibrary.system(this);
        return new FlashLibrary.Installed(file.getParentFile(),game.info,file.getName()).open(path.substring(1));
    }
    @Override protected void key(int key, boolean down) {
        char letter;
        switch (key) {
            case KEY_FIRE: letter='A'; break;
            case KEY_SOFT_RIGHT: letter='B'; break;
            case '*': letter='L'; break;
            case '#': letter='R'; break;
            case KEY_SOFT_LEFT: letter='H'; break;
            case '7': letter='M'; break;
            case '9': letter='P'; break;
            default: super.key(key,down); return;
        }
        evaluate("window.button && button('Key" + letter + "','" + Character.toLowerCase(letter) + "'," + down + ")");
    }
}
