// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.util.Properties;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class PmbActivity extends HandheldActivity {
    private PmbSession session;
    private boolean stopped;
    private int w, h;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        ProgressBar spinner = new ProgressBar(this);
        spinner.setContentDescription("Starting phone firmware");
        FrameLayout loading = new FrameLayout(this);
        loading.addView(spinner, new FrameLayout.LayoutParams(-2,-2, Gravity.CENTER));
        setContentView(loading);
        String id = getIntent().getStringExtra("installed");
        try {
            PmbLibrary library = new PmbLibrary();
            File dir = library.packageDir(this, id);
            Properties info = library.info(dir);
            prepareSession(new File(Config.getConfigsDir(),"pmb887x-" + id));
            File saves = new File(StoragePaths.library(this),"pmb887x/data/" + id);
            new Thread(() -> {
                try {
                    PmbSession engine = new PmbSession(this, new File(dir, "original.bin"), info.getProperty("board"), saves);
                    runOnUiThread(() -> {
                        if (stopped || isFinishing() || isDestroyed()) { engine.close(); return; }
                        session = engine;
                        w = engine.display.width();
                        h = engine.display.height();
                        sessionStarted(info.getProperty("title"));
                    });
                    engine.waitForExit();
                } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                catch (IOException | RuntimeException e) {
                    runOnUiThread(() -> { if (!stopped && !isDestroyed()) fail(e.getMessage()); });
                }
            }, "Siemens firmware").start();
        } catch (IOException e) { fail(e.getMessage()); }
    }

    @Override protected void configureProfile(ProfileModel profile) { usePlatformControls("pmb887x"); }
    @Override protected boolean supportsFastForward() { return false; }
    @Override protected void setSpeed(int percent) {}
    @Override protected void pauseCore(boolean paused) { if (session != null) session.pause(paused); }
    @Override protected void stopCore() { stopped = true; if (session != null) session.close(); }
    @Override protected boolean frame(int[] pixels) { return session != null && session.display.frame(pixels,w,h); }
    @Override protected int width() { return w; }
    @Override protected int height() { return h; }
    @Override protected String error() { return session == null ? null : session.error; }
    @Override protected boolean exited() { return false; }

    private void key(int key, boolean down) {
        int sym;
        switch (key) {
            case KEY_UP: sym = 0xff52; break;
            case KEY_DOWN: sym = 0xff54; break;
            case KEY_LEFT: sym = 0xff51; break;
            case KEY_RIGHT: sym = 0xff53; break;
            case KEY_FIRE: sym = 0xff8d; break;
            case KEY_SOFT_LEFT: sym = 0xffbe; break;
            case KEY_SOFT_RIGHT: sym = 0xffbf; break;
            case KEY_SEND: sym = 0xffc0; break;
            case KEY_END: sym = 0xffc1; break;
            case KEY_CLEAR: sym = 0xff08; break;
            case '*': sym = 0xffaa; break;
            case '#': sym = 0xffaf; break;
            default: if (key < '0' || key > '9') return; sym = key;
        }
        if (session != null) session.key(sym, down);
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void repeat(int k) {}
            public void press(int k) { key(k,true); }
            public void release(int k) { key(k,false); }
        };
    }
}
