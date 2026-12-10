// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import java.io.*;
import android.util.AtomicFile;
import android.util.Base64;
import android.webkit.JsPromptResult;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONArray;
import io.github.eriark.abyssme.storage.StoragePaths;
import static javax.microedition.lcdui.Canvas.*;

public abstract class BoardWebActivity extends PackagedWebActivity {
    private File image, silicon, sectors;
    protected final boolean boardRunning() { return image != null; }

    protected final String startBoard(File game, File rom) throws IOException {
        image = game;
        silicon = rom;
        sectors = new File(StoragePaths.library(this), engine() + "/data/" + game.getParentFile().getName() + "/flash");
        if (rom != null && !rom.isFile())
            throw new IOException("Install the 64 KiB ESP8266 silicon ROM under ESPboy → Install system files.");
        try (InputStream ignored = boardResource("/core.wasm")) {
            return "/board.html";
        } catch (FileNotFoundException e) {
            throw new IOException("Native board runtime is unavailable in this build", e);
        }
    }

    protected final InputStream boardResource(String path) throws IOException {
        switch (path) {
            case "/board.html": case "/screen.js": case "/worker.js":
                return getAssets().open("boards/common" + path);
            case "/core.js": case "/core.wasm":
                return getAssets().open("boards/" + (silicon == null ? "pico" : "esp") + path);
            case "/sectors.json":
                JSONArray list = new JSONArray();
                String[] files = sectors.list();
                if (files != null) for (String file : files) {
                    if (file.matches("[0-9]{1,4}") && validSector(Integer.parseInt(file))) list.put(Integer.parseInt(file));
                }
                return new ByteArrayInputStream(list.toString().getBytes(StandardCharsets.US_ASCII));
            case "/game.bin": return new FileInputStream(image);
            case "/system.bin": return silicon == null ? new ByteArrayInputStream(new byte[0]) : new FileInputStream(silicon);
            default:
                if (path.matches("/sector/[0-9]{1,4}")) {
                    int index = Integer.parseInt(path.substring(8));
                    if (validSector(index)) return new AtomicFile(new File(sectors, Integer.toString(index))).openRead();
                }
                throw new FileNotFoundException(path);
        }
    }

    private boolean validSector(int index) {
        return index >= 0 && index < (silicon == null ? 4096 : 1024);
    }

    @Override protected boolean gamePrompt(String name, String value, JsPromptResult result) {
        if (!boardRunning() || !"board-sector".equals(name)) return super.gamePrompt(name, value, result);
        try {
            int split = value.indexOf(':');
            if (split < 1 || split > 4 || value.length() > 5470) throw new IOException("Invalid flash sector");
            int index = Integer.parseInt(value.substring(0, split));
            if (!validSector(index)) throw new IOException("Flash sector outside board");
            AtomicFile sector = new AtomicFile(new File(sectors, Integer.toString(index)));
            if (value.length() == split + 1) sector.delete();
            else {
                byte[] block = Base64.decode(value.substring(split + 1), Base64.NO_WRAP);
                if (block.length != 4096) throw new IOException("Incomplete flash sector");
                Files.createDirectories(sectors.toPath());
                FileOutputStream out = sector.startWrite();
                try { out.write(block); sector.finishWrite(out); }
                catch (IOException e) { sector.failWrite(out); throw e; }
            }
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
