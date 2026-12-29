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
        requireRuntime(getAssets()::open, rom);
        sectors = new File(StoragePaths.library(this), engine() + "/data/" + game.getParentFile().getName() + "/flash");
        image = game;
        silicon = rom;
        return "/board.html";
    }

    interface AssetSource {
        InputStream open(String path) throws IOException;
    }

    private static String coreDirectory(File rom) {
        return rom == null ? "boards/pico" : "boards/esp";
    }

    static void requireRuntime(AssetSource assets, File rom) throws IOException {
        String dir = coreDirectory(rom);
        try {
            for (String path : new String[]{"webgames/session.js", "boards/common/board.html",
                    "boards/common/screen.js", "boards/common/worker.js", dir + "/core.js"}) {
                try (InputStream in = assets.open(path)) {
                    if (in.read() < 0) throw new EOFException(path);
                }
            }
            try (DataInputStream in = new DataInputStream(assets.open(dir + "/core.wasm"))) {
                if (in.readInt() != 0x0061736d || in.readInt() != 0x01000000 || in.read() < 0)
                    throw new IOException("Invalid WebAssembly header");
            }
        } catch (IOException e) {
            String board = rom != null ? "ESPboy" : "Thumby Color";
            throw new IOException("This APK is missing a working " + board + " firmware runtime. "
                    + "Install a build with native board support. You can keep your games and saves.", e);
        }
        // The worker uses an empty system image to identify Thumby Color.
        if (rom != null && (!rom.isFile() || rom.length() != 65536 || !rom.canRead()))
            throw new IOException("Install the 64 KiB ESP8266 silicon ROM under ESPboy → Install system files.");
    }

    protected final InputStream boardResource(String path) throws IOException {
        switch (path) {
            case "/board.html": case "/screen.js": case "/worker.js":
                return getAssets().open("boards/common" + path);
            case "/core.js": case "/core.wasm":
                return getAssets().open(coreDirectory(silicon) + path);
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
