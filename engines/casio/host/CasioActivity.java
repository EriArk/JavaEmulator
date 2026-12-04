/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.casio;

import android.os.Bundle;
import static javax.microedition.lcdui.Canvas.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class CasioActivity extends HandheldActivity {
    private boolean color;
    @Override protected int artworkWarmupFrames() { return 20; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            color = "prizm".equals(getIntent().getStringExtra("artworkEngine"));
            CasioLibrary library = color ? new CasioLibrary.Prizm() : new CasioLibrary();
            File game = library.installed(this,id);
            File saves = new File(StoragePaths.library(this),library.storageName + "/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),library.storageName + "-" + id));
            if (!CasioCore.start(game.getPath(),saves.getPath(),color)) throw new IOException("Could not start the calculator add-in.");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected ControllerInput.Sink keys() { return new ControllerInput.Sink() {
        private final android.util.SparseIntArray holds = new android.util.SparseIntArray();
        public void press(int key) {
            int n = holds.get(key);
            if (n == 0) send(key, true);
            holds.put(key, n + 1);
        }
        public void release(int key) {
            int n = holds.get(key);
            if (n == 1) send(key, false);
            if (n > 0) holds.put(key, n - 1);
        }
        public void repeat(int key) {}
        private void send(int key, boolean down) {
            String name = keyName(key);
            if (name != null) CasioCore.button(name, down);
        }
    }; }
    private static String keyName(int key) {
        switch (key) {
            case KEY_UP: return "UP";
            case KEY_DOWN: return "DOWN";
            case KEY_LEFT: return "LEFT";
            case KEY_RIGHT: return "RIGHT";
            case KEY_FIRE: return "EXE";
            case KEY_SOFT_RIGHT: return "EXIT";
            case KEY_SOFT_LEFT: return "MENU";
            case KEY_CLEAR: return "SHIFT";
            case '*': return "ALPHA";
            case '#': return "OPTN";
            default:
                if (key >= 'a' && key <= 'f') return "F" + (1 + key - 'a');
                if (key >= '0' && key <= '9') return String.valueOf((char)key);
                return null;
        }
    }
    @Override protected void setSpeed(int percent) { CasioCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { CasioCore.pause(paused); }
    @Override protected void stopCore() { CasioCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return CasioCore.frame(pixels); }
    @Override protected int width() { return color ? 396 : 128; }
    @Override protected int height() { return color ? 224 : 64; }
    @Override protected boolean exited() { return CasioCore.exited(); }
}
