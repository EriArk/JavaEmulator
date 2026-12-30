/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.mre;

import android.content.res.AssetManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import io.github.eriark.abyssme.mre.bridge.BuildConfig;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class MreGameActivity extends HandheldActivity {
    private MreStartup startup;
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new MreLibrary().installed(this,id);
            File original = new File(StoragePaths.library(this),"mre/data/" + id);
            prepareSession(new File(Config.getConfigsDir(),"mre-" + id));
            AssetManager assets = BuildConfig.PORTABLE ? null : getApplicationContext().getAssets();
            startup = new MreStartup(new Handler(Looper.getMainLooper())::post, () -> MreCore.stop(), this::opened);
            startup.start(original, BuildConfig.PORTABLE, directory -> {
                if (!BuildConfig.PORTABLE) MreCore.assets(assets);
                return MreCore.start(game.getPath(), directory.getPath());
            });
        } catch (IOException | RuntimeException | LinkageError e) { stopCore(); fail(e.toString()); }
    }

    private void opened(File directory, boolean previousState, String error) {
        if (isFinishing() || isDestroyed()) { stopCore(); return; }
        if (error != null) { stopCore(); fail(error); return; }
        saves = directory;
        try {
            sessionStarted(getIntent().getStringExtra("title"));
            if (startup != null && previousState)
                android.widget.Toast.makeText(this, "Your previous state is preserved. Load it with the original MRE core.",
                        android.widget.Toast.LENGTH_LONG).show();
        } catch (RuntimeException | LinkageError e) { stopCore(); fail(e.toString()); }
    }

    // HandheldActivity closes a pending session without calling stopCore().
    // A replacement calls finish() on the previous activity before starting.
    @Override public void finish() {
        super.finish();
        if (saves == null) stopCore();
    }
    @Override public void recreate() {
        super.recreate();
        if (saves == null) stopCore();
    }
    @Override public void onDestroy() {
        super.onDestroy();
        stopCore();
    }
    @Override protected void stopCore() {
        if (startup == null) return;
        startup.detach();
        startup = null;
    }

    // An old view can still receive callbacks after another activity takes over.
    private boolean ready() { return startup != null && saves != null; }

    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves,"slot.mrestate").isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving || !ready()) return;
        saving = true;
        startup.checkpoint(() -> MreCore.checkpoint(saves.getPath(), save), ok -> {
            saving = false;
            if (isDestroyed() || isFinishing()) return;
            String error = BuildConfig.PORTABLE
                    ? "Could not " + (save ? "save" : "load") + " state. Retry after the game closes its files."
                    : "Could not " + (save ? "save" : "load") + " state";
            android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                    : error, android.widget.Toast.LENGTH_SHORT).show();
            if (ok && menu.isShowing()) menu.dismiss();
        });
    }
    @Override protected ControllerInput.Sink keys() { return new ControllerInput.Sink() {
        public void press(int key) { if (ready()) MreCore.key(key, true); }
        public void release(int key) { if (ready()) MreCore.key(key, false); }
        public void repeat(int key) {}
    }; }
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {
        ru.playsoftware.j2meloader.handheld.LibretroKeys.defaultMappings(profile);
    }
    private boolean penDown;
    private int penX, penY;
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x, float y, boolean down) {
        if (!ready()) return;
        if (down) { penX = (int)x; penY = (int)y; }
        MreCore.pen(down ? (penDown ? 3 : 1) : 2, penX, penY);
        penDown = down;
    }
    @Override protected void setSpeed(int percent) { if (ready()) MreCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { if (ready()) MreCore.pause(paused); }
    @Override protected boolean frame(int[] pixels) { return ready() && MreCore.frame(pixels); }
    @Override protected int width() { return 240; }
    @Override protected int height() { return 320; }
    @Override protected boolean exited() { return ready() && MreCore.exited(); }
}
