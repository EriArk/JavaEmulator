/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

import android.os.Bundle;
import ru.playsoftware.j2meloader.BuildConfig;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import ru.playsoftware.j2meloader.util.Gp32Preview;

public final class Gp32GameActivity extends HandheldActivity implements Gp32Preview.Source {
    private static final String SLOT = BuildConfig.GP32_PORTABLE ? "slot.gp32portable" : "slot.gp32st";
    private File saves;
    private boolean saving;
    private Gp32SaveLock saveLock;
    private ProfileModel display;
    private Gp32Preview artwork;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new Gp32Library().installed(this,id);
            if ("gp32".equals(getIntent().getStringExtra("artworkEngine")))
                artwork = new Gp32Preview(game.getParentFile(), artworkWarmupFrames());
            saves = new File(StoragePaths.library(this),"gp32/data/" + id);
            // Direct boot and raw images both have mutable media and a paired checkpoint.
            String name = game.getName();
            boolean lockSaves = BuildConfig.GP32_PORTABLE &&
                    (name.endsWith(".gxb") || name.endsWith(".fxe") || name.endsWith(".smc"));
            if (!lockSaves) Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"gp32-" + id));
            // prepareSession closes the previous activity and waits for its native stop.
            boolean started = false;
            try {
                if (lockSaves) {
                    saveLock = Gp32SaveLock.acquire(this);
                    Files.createDirectories(saves.toPath());
                }
                started = Gp32Core.start(game.getPath(),saves.getPath());
            } finally {
                if (!started) releaseSaveLock();
            }
            if (!started) {
                if (BuildConfig.GP32_PORTABLE) {
                    if (game.getName().endsWith(".smc"))
                        throw new IOException("Check the imported GP32 BIOS (.bin) and the raw SmartMedia image. Saved cards must have matching geometry.");
                    throw new IOException("This GP32 core accepts a BIOS or standalone raw GXB homebrew. Packaged games require the previous core.");
                }
                throw new IOException("Could not start GP32 content. Encrypted cards require a compatible GP32 BIOS (.bin).");
            }
            sessionStarted(getIntent().getStringExtra("title"));
            if (lockSaves && saveLock == null) return; // Session rejected and already stopped.
            if (BuildConfig.GP32_PORTABLE && !new File(saves, SLOT).isFile()
                    && new File(saves, "slot.gp32st").isFile())
                android.widget.Toast.makeText(this, "Your previous save state is preserved. Load it with the original GP32 core.",
                        android.widget.Toast.LENGTH_LONG).show();
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves, SLOT).isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = Gp32Core.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                String error = BuildConfig.GP32_PORTABLE && !save
                        ? "Could not load this state. Check the firmware and saved card version."
                        : "Could not " + (save ? "save" : "load") + " state";
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : error, android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "Gp32 save state").start();
    }
    @Override protected ControllerInput.Sink keys() { return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
        @Override protected void button(int id, boolean down) { Gp32Core.button(id, down); }
    }; }
    @Override protected void configureProfile(ProfileModel profile) {
        display = profile;
        ru.playsoftware.j2meloader.handheld.LibretroKeys.defaultMappings(profile);
    }
    @Override public int previewRotation() {
        return Math.floorMod(display.screenRotation + nativeDisplayRotation(), 360);
    }
    @Override protected void setSpeed(int percent) { Gp32Core.speed(percent); }
    @Override protected void pauseCore(boolean paused) { Gp32Core.pause(paused); }
    @Override protected void stopCore() {
        try { Gp32Core.stop(); }
        finally { releaseSaveLock(); }
    }
    private void releaseSaveLock() {
        if (saveLock == null) return;
        try { saveLock.close(); }
        catch (IOException e) { android.util.Log.w("Gp32GameActivity", "Could not close GP32 save lock", e); }
        finally { saveLock = null; }
    }
    // Own the generated PNG for GP32 so the generic raw writer cannot race it.
    @Override protected boolean artworkReady() { return false; }
    @Override protected boolean frame(int[] pixels) {
        if (!Gp32Core.frame(pixels)) return false;
        if (artwork != null) artwork.offer(pixels, previewRotation());
        return true;
    }
    @Override protected int width() { return 320; }
    @Override protected int height() { return 240; }
    @Override protected boolean exited() { return Gp32Core.exited(); }
}
