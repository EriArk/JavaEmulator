/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.spmp8000;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class SpmpActivity extends HandheldActivity {
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new SpmpLibrary().installed(this,id);
            saves = new File(StoragePaths.library(this),"spmp8000/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"spmp8000-" + id));
            if (!SpmpCore.start(game.getPath(),saves.getPath())) throw new IOException("Could not start the Letcool game");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves,"slot.spmpstate").isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    @Override protected boolean canSaveOnExit() { return true; }
    @Override protected void saveAndExit() { checkpoint(null, true); }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = SpmpCore.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : "Could not " + (save ? "save" : "load") + " state", android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu == null) finish();
                else if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "Spmp save state").start();
    }
    @Override protected ControllerInput.Sink keys() {
        return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
            @Override protected void button(int id, boolean down) { SpmpCore.button(id, down); }
        };
    }
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {
        ru.playsoftware.j2meloader.handheld.LibretroKeys.defaultMappings(profile);
    }
    @Override protected void setSpeed(int percent) { SpmpCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { SpmpCore.pause(paused); }
    @Override protected void stopCore() { SpmpCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return SpmpCore.frame(pixels); }
    private int geometry = (320 << 16) | 240;
    @Override protected int framebufferGeometry() { return geometry = SpmpCore.geometry(); }
    @Override protected int width() { return geometry >>> 16; }
    @Override protected int height() { return geometry & 65535; }
    @Override protected boolean exited() { return SpmpCore.exited(); }
}
