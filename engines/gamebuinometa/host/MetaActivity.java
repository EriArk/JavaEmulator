/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamebuinometa;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class MetaActivity extends HandheldActivity {
    @Override protected int artworkWarmupFrames() { return 20; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new MetaLibrary().installed(this,id);
            File saves = new File(StoragePaths.library(this),"gamebuinometa/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"gamebuinometa-" + id));
            if (!MetaCore.start(game.getPath(),saves.getPath())) throw new IOException("Could not start the Gamebuino META game.");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected ControllerInput.Sink keys() { return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
        @Override protected void button(int id, boolean down) { MetaCore.button(id, down); }
    }; }
    @Override protected void setSpeed(int percent) { MetaCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { MetaCore.pause(paused); }
    @Override protected void stopCore() { MetaCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return MetaCore.frame(pixels); }
    @Override protected int width() { return 160; }
    @Override protected int height() { return 128; }
    @Override protected boolean exited() { return MetaCore.exited(); }
}
