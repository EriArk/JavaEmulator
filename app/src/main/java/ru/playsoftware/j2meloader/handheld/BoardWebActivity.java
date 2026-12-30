// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import java.io.*;
import android.util.Base64;
import android.webkit.JsPromptResult;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import io.github.eriark.abyssme.storage.StoragePaths;
import static javax.microedition.lcdui.Canvas.*;

public abstract class BoardWebActivity extends PackagedWebActivity {
    private File image, silicon;
    private BoardRuntime.Flash sectors;
    protected final boolean boardRunning() { return image != null; }

    protected final String startBoard(File game, File rom) throws IOException {
        BoardRuntime.requireRuntime(getAssets()::open, rom);
        File directory = new File(StoragePaths.library(this), engine() + "/data/" + game.getParentFile().getName() + "/flash");
        sectors = new BoardRuntime.Flash(directory, rom == null ? 4096 : 1024);
        image = game;
        silicon = rom;
        return "/board.html";
    }

    protected final InputStream boardResource(String path) throws IOException {
        switch (path) {
            case "/board.html": case "/screen.js": case "/worker.js":
                return getAssets().open("boards/common" + path);
            case "/core.js": case "/core.wasm":
                return getAssets().open(BoardRuntime.directory(silicon != null) + path);
            case "/sectors.json":
                JSONArray list = new JSONArray();
                for (String name : sectors.indexes()) list.put(Integer.parseInt(name));
                return new ByteArrayInputStream(list.toString().getBytes(StandardCharsets.US_ASCII));
            case "/game.bin": return new FileInputStream(image);
            case "/system.bin": return silicon == null ? new ByteArrayInputStream(new byte[0]) : new FileInputStream(silicon);
            default:
                if (path.startsWith("/sector/")) return sectors.open(path.substring(8));
                throw new FileNotFoundException(path);
        }
    }

    @Override protected boolean gamePrompt(String name, String value, JsPromptResult result) {
        if (!boardRunning() || !"board-sector".equals(name)) return super.gamePrompt(name, value, result);
        try {
            int split = value.indexOf(':');
            if (split < 1 || split > 4 || value.length() > 5470) throw new IOException("Invalid flash sector");
            byte[] block = value.length() == split + 1 ? null : Base64.decode(value.substring(split + 1), Base64.NO_WRAP);
            sectors.save(value.substring(0, split), block);
            result.confirm("ok");
        } catch (IOException | IllegalArgumentException e) { result.confirm(""); }
        return true;
    }

    protected final void boardKey(int code, boolean down) {
        int mask;
        switch (code) {
            case KEY_LEFT: mask = 1; break;
            case KEY_UP: mask = 2; break;
            case KEY_DOWN: mask = 4; break;
            case KEY_RIGHT: mask = 8; break;
            case KEY_FIRE: mask = 16; break;
            case KEY_SOFT_RIGHT: mask = 32; break;
            case '*': case '7': mask = 64; break;
            case '#': mask = 128; break;
            case '9': mask = silicon == null ? 256 : 128; break;
            default: return;
        }
        evaluate("window.boardKey?.(" + mask + "," + down + ")");
    }
}
