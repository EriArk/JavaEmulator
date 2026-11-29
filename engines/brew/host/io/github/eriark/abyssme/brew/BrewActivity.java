// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import android.os.Bundle;
import android.widget.Toast;
import java.io.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.*;
import static javax.microedition.lcdui.Canvas.*;

public class BrewActivity extends HandheldActivity {
    protected boolean console() { return false; }
    private BrewSpeaker speaker;
    private int width, height;
    private android.content.SharedPreferences compatibility;
    private static final String BACKGROUND = "bitmap_background";
    private static final String[] BACKGROUNDS = {"Automatic", "Black", "Mask color"};
    private boolean stopped, touching;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String id = getIntent().getStringExtra("installed");
        try {
            if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Missing BREW game");
            String engine = console() ? "zeebo" : "brew";
            BrewLibrary library = console() ? new ZeeboLibrary() : new BrewLibrary();
            prepareSession(new File(Config.getConfigsDir(), engine + "-" + id));
            File saves = new File(StoragePaths.library(this), engine + "/data/" + id);
            compatibility = getSharedPreferences(engine + "-" + id, MODE_PRIVATE);
            int size = BrewCore.open(library.module(this, id).getPath(), saves.getPath(), compatibility.getInt(BACKGROUND, 0), console());
            width = size >>> 16;
            height = size & 65535;
            speaker = new BrewSpeaker();
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail("Could not start game: " + e.getMessage()); }
    }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected boolean supportsFastForward() { return false; }
    @Override protected void setSpeed(int percent) {}
    @Override protected void pauseCore(boolean paused) { if (paused) touching = false; BrewCore.pause(paused); speaker.pause(paused); }
    @Override protected void stopCore() { speaker.close(); BrewCore.close(); }
    @Override protected boolean frame(int[] pixels) {
        int result = BrewCore.frame(pixels);
        stopped = result < 0;
        return result > 0;
    }
    @Override protected boolean exited() { return stopped; }
    @Override protected String error() { return BrewCore.error(); }
    @Override protected boolean usesStylus() { return !console(); }
    @Override protected void stylus(float x, float y, boolean down) {
        if (down || touching) BrewCore.pen(!down ? 2 : touching ? 1 : 0,
                Math.min(width-1, Math.max(0,(int)x)), Math.min(height-1, Math.max(0,(int)y)));
        touching = down;
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int key) { send(key,true); }
            public void release(int key) { send(key,false); }
            public void repeat(int key) {}
        };
    }
    protected void send(int key, boolean down) {
        int index;
        switch (key) {
            case '*': index=10; break;
            case '#': index=11; break;
            case KEY_UP: index=12; break;
            case KEY_DOWN: index=13; break;
            case KEY_LEFT: index=14; break;
            case KEY_RIGHT: index=15; break;
            case KEY_FIRE: index=16; break;
            case KEY_SOFT_LEFT: index=17; break;
            case KEY_SOFT_RIGHT: index=18; break;
            case KEY_CLEAR: index=19; break;
            default: if (key < '0' || key > '9') return; index=key-'0';
        }
        BrewCore.key(index, down);
    }
    @Override protected void more(GameMenuDialog menu) {
        menu.page(console() ? "Zeebo" : "BREW");
        menu.action("Save state", 0, () -> checkpoint(menu, false));
        menu.action("Load state", 0, () -> checkpoint(menu, true));
        if (console()) return;
        menu.action("Bitmap background · " + BACKGROUNDS[compatibility.getInt(BACKGROUND, 0)], 0, () -> {
            menu.page("Bitmap background");
            for (int i = 0; i < BACKGROUNDS.length; i++) {
                final int mode = i;
                menu.action(BACKGROUNDS[i], 0, () -> {
                    compatibility.edit().putInt(BACKGROUND, mode).apply();
                    menu.dismiss();
                    Toast.makeText(this, "Applies next time you open this game", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }
    private void checkpoint(GameMenuDialog menu, boolean load) {
        String error = BrewCore.checkpoint(load);
        if (error == null) menu.dismiss();
        Toast.makeText(this, error == null ? (load ? "State loaded" : "State saved") : error, Toast.LENGTH_LONG).show();
    }
}
