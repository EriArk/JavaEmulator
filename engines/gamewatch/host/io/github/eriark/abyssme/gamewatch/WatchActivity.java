/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamewatch;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class WatchActivity extends HandheldActivity {

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new WatchLibrary().installed(this,id);
            File saves = new File(StoragePaths.library(this),"gamewatch/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"gamewatch-" + id));
            if (!WatchCore.start(game.getPath(),saves.getPath())) throw new IOException("Could not start the Game & Watch simulator.");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected ControllerInput.Sink keys() { return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
        @Override protected void button(int id, boolean down) { WatchCore.button(id, down); }
    }; }
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {
        WatchLibrary.defaultMappings(profile);
    }
    @Override protected void setSpeed(int percent) { WatchCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { WatchCore.pause(paused); }
    @Override protected void stopCore() { WatchCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return WatchCore.frame(pixels); }
    @Override protected int width() { return WatchCore.width(); }
    @Override protected int height() { return WatchCore.height(); }
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x,float y,boolean down) { WatchCore.pointer((int)x,(int)y,down); }
    @Override protected boolean exited() { return WatchCore.exited(); }
}
