/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.picosystem;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class PicoActivity extends HandheldActivity {
    @Override protected int artworkWarmupFrames() { return 20; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new PicoLibrary().installed(this,id);
            byte[] boot = new byte[16384];
            try (DataInputStream in = new DataInputStream(ru.playsoftware.j2meloader.catalog.Rp2040Boot.open(this, PicoLibrary.boot(this), "guest.rom"))) {
                in.readFully(boot);
                if (in.read() != -1) throw new IOException("Expected a 16 KiB RP2040 boot ROM.");
            }
            File saves = new File(StoragePaths.library(this),"picosystem/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"picosystem-" + id));
            if (!PicoCore.start(game.getPath(),saves.getPath(),boot)) throw new IOException("Could not start the PicoSystem game.");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected ControllerInput.Sink keys() { return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
        @Override protected void button(int id, boolean down) { PicoCore.button(id, down); }
    }; }
    @Override protected void setSpeed(int percent) { PicoCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { PicoCore.pause(paused); }
    @Override protected void stopCore() { PicoCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return PicoCore.frame(pixels); }
    @Override protected int width() { return 240; }
    @Override protected int height() { return 240; }
    @Override protected boolean exited() { return PicoCore.exited(); }
}
