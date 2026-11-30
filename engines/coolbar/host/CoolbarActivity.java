/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.coolbar;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class CoolbarActivity extends HandheldActivity {
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new CoolbarLibrary().installed(this,id);
            saves = new File(StoragePaths.library(this),"coolbar/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"coolbar-" + id));
            if (!CoolbarCore.start(game.getPath(),saves.getPath())) throw new IOException("CoolbarEmu could not load this package");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves,"slot.cbestate").isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    @Override protected boolean canSaveOnExit() { return true; }
    @Override protected void saveAndExit() { checkpoint(null, true); }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = CoolbarCore.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : "Could not " + (save ? "save" : "load") + " state", android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu == null) finish();
                else if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "Coolbar save state").start();
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int code) { setKey(code, true); }
            public void release(int code) { setKey(code, false); }
            public void repeat(int code) {}
        };
    }
    private void setKey(int code, boolean down) {
        if (code >= '0' && code <= '9') {
            CoolbarCore.digit(code - '0', down);
            return;
        }
        int button;
        switch (code) {
            case -1: button = 4; break;
            case -2: button = 5; break;
            case -3: button = 6; break;
            case -4: button = 7; break;
            case -5: button = 8; break;
            case -6: button = 9; break;
            case -7: button = 1; break;
            case '*': button = 12; break;
            case '#': button = 13; break;
            default: return;
        }
        CoolbarCore.button(button, down);
    }
    private int geometry = (240 << 16) | 400;
    @Override protected int framebufferGeometry() { return geometry = CoolbarCore.geometry(); }
    @Override protected int artworkWarmupFrames() { return 2; }
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x, float y, boolean down) {
        CoolbarCore.pointer(Math.round(x * 65534 / Math.max(1, width() - 1)) - 32767,
                Math.round(y * 65534 / Math.max(1, height() - 1)) - 32767, down);
    }
    @Override protected void setSpeed(int percent) { CoolbarCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { CoolbarCore.pause(paused); }
    @Override protected void stopCore() { CoolbarCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return CoolbarCore.frame(pixels); }
    @Override protected int width() { return geometry >>> 16; }
    @Override protected int height() { return geometry & 65535; }
    @Override protected boolean exited() { return CoolbarCore.exited(); }
}
