/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.thumby;

import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.nio.file.Files;
import android.util.Base64;
import android.webkit.JsPromptResult;
import java.util.zip.*;
import org.json.*;
import ru.playsoftware.j2meloader.catalog.ThumbyPackage;
import ru.playsoftware.j2meloader.handheld.BoardRuntime;
import ru.playsoftware.j2meloader.handheld.PackagedWebActivity;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import static javax.microedition.lcdui.Canvas.*;

public final class ThumbyGameActivity extends PackagedWebActivity {
    private ZipFile zip;
    private final List<ZipEntry> files = new ArrayList<>();
    private byte[] manifest;
    private BoardRuntime.Flash disk;
    private volatile boolean hasFrame, finished;
    @Override protected boolean exited() { return finished; }
    @Override protected boolean artworkReady() { return hasFrame; }
    @Override protected boolean gamePrompt(String message, String value, JsPromptResult result) {
        switch (message) {
            case "thumby-frame": hasFrame = true; break;
            case "thumby-exit": finished = true; break;
            case "thumby-write":
                int split = value.indexOf(':');
                if (split < 1 || split > 3 || value.length() > 5470) { result.confirm(""); return true; }
                try {
                    disk.save(value.substring(0, split), Base64.decode(value.substring(split + 1), Base64.DEFAULT));
                    result.confirm("ok");
                } catch (IOException | IllegalArgumentException invalid) {
                    result.confirm("");
                }
                return true;
            default: return false;
        }
        result.confirm("");
        return true;
    }
    @Override protected String engine() { return "thumby"; }
    @Override protected String platformTitle() { return "Thumby"; }
    @Override protected int[][] sizes() { return new int[][]{{72,40}}; }
    @Override protected boolean usesStylus() { return false; }
    @Override protected void more(GameMenuDialog menu) {}
    @Override protected String openGame(String id) throws IOException, JSONException {
        zip = new ZipFile(new File(StoragePaths.library(this), "thumby/packages/" + id + "/game.zip"));
        ThumbyPackage game = ThumbyPackage.read(zip);
        files.addAll(game.files.values());
        disk = new BoardRuntime.Flash(new File(StoragePaths.library(this), "thumby/data/" + id + "/flash-v1"), 352);
        manifest = new JSONObject().put("title", game.title).put("main", game.main)
                .put("sectors", new JSONArray(disk.indexes())).put("files", new JSONArray(game.files.keySet())).toString().getBytes(StandardCharsets.UTF_8);
        return "/index.html";
    }
    @Override protected InputStream openResource(String path) throws IOException {
        if (path.equals("/" + ThumbyFirmware.BOOT))
            return ru.playsoftware.j2meloader.catalog.Rp2040Boot.open(this,
                    new File(ThumbyFirmware.directory(this), ThumbyFirmware.BOOT), "thumby.rom");
        if (path.equals("/" + ThumbyFirmware.FLASH)) {
            try {
                return Files.newInputStream(ThumbyFirmware.directory(this).toPath().resolve(ThumbyFirmware.FLASH));
            } catch (java.nio.file.NoSuchFileException missing) {
                return getAssets().open("thumby/firmware/micropython.uf2");
            }
        }
        if (path.equals("/game.json")) return new ByteArrayInputStream(manifest);
        if (path.startsWith("/disk/")) return disk.open(path.substring(6));
        if (path.matches("/file/[0-9]{1,6}")) {
            int index = Integer.parseInt(path.substring(6));
            if (index >= files.size()) throw new FileNotFoundException();
            return zip.getInputStream(files.get(index));
        }
        if (!path.matches("/[a-zA-Z0-9_./-]+") || path.contains("..")) throw new FileNotFoundException();
        return getAssets().open("thumby" + path);
    }
    @Override protected void key(int code, boolean down) {
        int pin;
        switch (code) {
            case KEY_UP: pin = 4; break;
            case KEY_DOWN: pin = 6; break;
            case KEY_LEFT: pin = 3; break;
            case KEY_RIGHT: pin = 5; break;
            case KEY_FIRE: pin = 27; break;
            case KEY_SOFT_RIGHT: pin = 24; break;
            default: return;
        }
        evaluate("window.thumbyKey?.(" + pin + "," + down + ")");
    }
    @Override protected void closeGame() {
        if (zip != null) try { zip.close(); } catch (IOException ignored) {}
    }
}
