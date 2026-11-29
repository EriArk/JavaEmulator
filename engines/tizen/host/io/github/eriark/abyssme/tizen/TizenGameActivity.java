/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.tizen;

import android.webkit.JsPromptResult;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.json.*;
import ru.playsoftware.j2meloader.catalog.TizenWidget;
import ru.playsoftware.j2meloader.handheld.PackagedWebActivity;
import static javax.microedition.lcdui.Canvas.KEY_SOFT_LEFT;
import static javax.microedition.lcdui.Canvas.KEY_SOFT_RIGHT;

public final class TizenGameActivity extends PackagedWebActivity {
    private ZipFile zip;
    private TizenWidget widget;
    private String manifestScript;
    private int[][] screens;
    @Override protected String engine() { return "tizen"; }
    @Override protected String platformTitle() { return "Tizen Mobile"; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected String originSuffix() { return ".tizen.invalid"; }
    @Override protected int[][] sizes() { return screens; }
    @Override protected String openGame(String id) throws IOException, JSONException {
        zip = new ZipFile(new File(StoragePaths.library(this),"tizen/packages/" + id + "/game.wgt"));
        widget = TizenWidget.read(zip);
        if (widget == null) throw new IOException("Missing Tizen widget manifest");
        screens = widget.orientation.startsWith("landscape") ? new int[][]{{800,480},{480,320},{1280,720},{480,800}}
                : new int[][]{{480,800},{320,480},{720,1280},{800,480}};
        if (widget.width >= 1 && widget.height >= 1 && widget.width <= 2048 && widget.height <= 2048) {
            boolean found = false;
            for (int[] preset : screens) if (preset[0] == widget.width && preset[1] == widget.height) found = true;
            if (!found) {
                screens = java.util.Arrays.copyOf(screens, screens.length + 1);
                screens[screens.length - 1] = new int[]{widget.width, widget.height};
            }
        }
        JSONObject info = new JSONObject().put("id",widget.appId).put("packageId",widget.packageId)
                .put("name",widget.title).put("version",widget.version);
        manifestScript = "window.abyssTizenInfo=" + info + ";";
        return widget.entryPoint(zip);
    }
    @Override protected String extraScript() {
        return "<script src=\"/.abyss/widget.js\"></script><script src=\"/.abyss/tizen.js\"></script>";
    }
    @Override protected String extraPolicy() {
        return "; connect-src 'self'; base-uri 'self'" + (widget.policy.isEmpty() ? "" : ", " + widget.policy);
    }
    @Override protected InputStream openResource(String path) throws IOException {
        if (path.equals("/.abyss/widget.js")) return new ByteArrayInputStream(manifestScript.getBytes(StandardCharsets.UTF_8));
        if (path.equals("/.abyss/tizen.js")) return getAssets().open("tizen/mobile.js");
        if (path.endsWith("/")) path += "index.html";
        ZipEntry entry = zip.getEntry(path.substring(1));
        if (entry == null || entry.isDirectory()) throw new FileNotFoundException();
        return zip.getInputStream(entry);
    }
    @Override protected boolean gamePrompt(String message, String value, JsPromptResult result) {
        if ("abyss-tizen-hide".equals(message)) {
            result.confirm(""); moveTaskToBack(true); return true;
        }
        if (!"abyss-tizen-exit".equals(message)) return false;
        result.confirm(""); finish(); return true;
    }
    @Override protected void key(int key, boolean down) {
        if (key == KEY_SOFT_RIGHT || key == KEY_SOFT_LEFT) {
            if (!down) evaluate(key == KEY_SOFT_RIGHT ? "window.abyssTizenKey?.('back')" : "window.abyssTizenKey?.('menu')");
        } else super.key(key,down);
    }
    @Override protected void closeGame() {
        if (zip != null) try { zip.close(); } catch (IOException ignored) {}
    }
}
