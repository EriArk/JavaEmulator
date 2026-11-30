/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.snowfish;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class SnowFishActivity extends HandheldActivity {
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new SnowFishLibrary().installed(this,id);
            saves = new File(StoragePaths.library(this),"snowfish/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"snowfish-" + id));
            if (!SnowFishCore.start(game.getPath(),saves.getPath())) throw new IOException("SnowFishEmu could not load this package");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves,"slot.sfastate").isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = SnowFishCore.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : "Could not " + (save ? "save" : "load") + " state", android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "SnowFish save state").start();
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int key) { SnowFishCore.phoneKey(key, true); }
            public void release(int key) { SnowFishCore.phoneKey(key, false); }
            public void repeat(int key) {}
        };
    }
    @Override protected void setSpeed(int percent) { SnowFishCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { SnowFishCore.pause(paused); }
    @Override protected void stopCore() { SnowFishCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return SnowFishCore.frame(pixels); }
    @Override protected int width() { return 240; }
    @Override protected int height() { return 320; }
    @Override protected boolean exited() { return SnowFishCore.exited(); }
}
