/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamewatch;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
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
            startSimulator(game, saves);
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    private void startSimulator(File game, File saves) throws IOException {
        // The core copies the MGW during start(). Feed it the raw cabinet archive so that
        // reading compressed media and reporting a damaged stream use the same decoder as import.
        try (BufferedInputStream source = new BufferedInputStream(new FileInputStream(game))) {
            source.mark(3);
            boolean packed = source.read() == 'B' && source.read() == 'Z' && source.read() == 'h';
            source.reset();
            if (packed) {
                File cabinet = File.createTempFile("cabinet-", ".mgw", getCacheDir());
                try {
                    try (InputStream in = new BZip2CompressorInputStream(source);
                         OutputStream out = new BufferedOutputStream(new FileOutputStream(cabinet))) {
                        byte[] buffer = new byte[32768];
                        long total = 0;
                        int count;
                        while ((count = in.read(buffer)) != -1) {
                            total += count;
                            if (total > 128L * 1024 * 1024) throw new IOException("MGW archive is too large.");
                            out.write(buffer, 0, count);
                        }
                    }
                    if (WatchCore.start(cabinet.getPath(), saves.getPath())) return;
                } finally {
                    Files.deleteIfExists(cabinet.toPath());
                }
            } else if (WatchCore.start(game.getPath(), saves.getPath())) return;
        }
        throw new IOException("The simulator could not load this cabinet. Re-import the original MGW to repair the installed copy.");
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
