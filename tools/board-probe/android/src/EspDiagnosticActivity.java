// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.webkit.JsPromptResult;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** Worker-only fixtures. EspboyActivity separately exercises the real system image check. */
public final class EspDiagnosticActivity extends BoardWebActivity {
    private boolean invalid, frame;
    int writes;

    @Override protected String engine() { return "esp_probe"; }
    @Override protected String platformTitle() { return "ESPboy diagnostic"; }
    @Override protected int[][] sizes() { return new int[][]{{128, 128}}; }
    @Override protected boolean artworkReady() { return frame; }
    @Override protected void more(GameMenuDialog menu) {}

    @Override protected String openGame(String id) throws IOException {
        BoardRuntime.requireModule(getAssets()::open, true);
        invalid = getIntent().getBooleanExtra("invalid", false);
        return "/board.html";
    }

    @Override protected InputStream openResource(String path) throws IOException {
        switch (path) {
            case "/board.html": case "/screen.js": case "/worker.js":
                return boardResource(path);
            case "/core.js": case "/core.wasm":
                return getAssets().open(BoardRuntime.directory(true) + path);
            case "/sectors.json":
                return new ByteArrayInputStream(new byte[]{'[', ']'});
            case "/game.bin":
                return invalid ? new ByteArrayInputStream(new byte[32]) : getAssets().open("probe/display.bin");
            case "/system.bin":
                return invalid ? new ByteArrayInputStream(new byte[65536]) : getAssets().open("probe/reset.elf");
            default: throw new FileNotFoundException(path);
        }
    }

    @Override protected boolean gamePrompt(String message, String value, JsPromptResult result) {
        if ("board-sector".equals(message)) writes++;
        if (!"esp-frame".equals(message)) return super.gamePrompt(message, value, result);
        frame = true;
        result.confirm("");
        return true;
    }
}
