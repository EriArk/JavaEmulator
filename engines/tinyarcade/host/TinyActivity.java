/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.tinyarcade;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class TinyActivity extends HandheldActivity {
    @Override protected int artworkWarmupFrames() { return 20; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new TinyLibrary().installed(this,id);
            File saves = new File(StoragePaths.library(this),"tinyarcade/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"tinyarcade-" + id));
            if (!TinyCore.start(game.getPath(),saves.getPath())) throw new IOException("Could not start the Tiny Arcade game.");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected ControllerInput.Sink keys() { return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
        @Override protected void button(int id, boolean down) { TinyCore.button(id, down); }
    }; }
    @Override protected void setSpeed(int percent) { TinyCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { TinyCore.pause(paused); }
    @Override protected void stopCore() { TinyCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return TinyCore.frame(pixels); }
    @Override protected int width() { return 96; }
    @Override protected int height() { return 64; }
    @Override protected boolean exited() { return TinyCore.exited(); }
}
