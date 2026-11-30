// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.mythroad;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import ru.playsoftware.j2meloader.catalog.MythroadPackage;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class MythroadActivity extends HandheldActivity {
    private int width = 240, height = 320;
    private boolean pen;
    private int penX, penY;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new MythroadLibrary().installed(this, id);
            ByteBuffer header = MythroadPackage.header(game);
            int w = Short.toUnsignedInt(header.getShort(204));
            int h = Short.toUnsignedInt(header.getShort(206));
            if (w > 0 && h > 0 && w <= 4096 && h <= 4096) { width = w; height = h; }
            prepareSession(new File(Config.getConfigsDir(), "mythroad-" + id));
            File work = new File(StoragePaths.library(this), "mythroad/data/" + id);
            Path system = new File(work, "mythroad/system").toPath();
            Files.createDirectories(system);
            MythroadLibrary.prepareCompanions(game, system.getParent());
            MythroadLibrary.preparePlugins(this, game, system.getParent());
            for (String font : new String[]{"gb16.uc2", "gb12.uc2"}) {
                Path target = system.resolve(font);
                if (Files.isRegularFile(target)) continue;
                Path temp = Files.createTempFile(system, "font-", ".tmp");
                try (InputStream input = getAssets().open("mythroad/" + font)) {
                    Files.copy(input, temp, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(temp); }
            }
            if (!MythroadCore.start(game.getPath(), work.getPath(), width, height))
                throw new IOException(MythroadCore.error());
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError failure) { fail(failure.toString()); }
    }
    @Override protected int artworkWarmupFrames() { return 2; }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected boolean exited() { return MythroadCore.exited(); }
    @Override protected String error() { return MythroadCore.exited() ? MythroadCore.error() : null; }
    @Override protected boolean frame(int[] pixels) { return MythroadCore.frame(pixels); }
    @Override protected void stopCore() { MythroadCore.stop(); }
    @Override protected void pauseCore(boolean paused) { MythroadCore.pause(paused); }
    @Override protected boolean supportsFastForward() { return false; }
    @Override protected void setSpeed(int percent) {}
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x, float y, boolean down) {
        if (down) {
            int nx = (int)x, ny = (int)y;
            if (!pen || nx != penX || ny != penY) MythroadCore.event(pen ? 12 : 2, nx, ny);
            penX = nx; penY = ny;
        } else if (pen) MythroadCore.event(3, penX, penY);
        pen = down;
    }

    private static void key(int id, boolean down) {
        int guest;
        if (id >= '0' && id <= '9') guest = id - '0';
        else switch (id) {
            case '*': guest = 10; break;
            case '#': guest = 11; break;
            case -1: guest = 12; break;
            case -2: guest = 13; break;
            case -3: guest = 14; break;
            case -4: guest = 15; break;
            case -5: guest = 20; break;
            case -6: guest = 17; break;
            case -7: guest = 18; break;
            default: return;
        }
        MythroadCore.event(down ? 0 : 1, guest, 0);
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int id) { key(id, true); }
            public void release(int id) { key(id, false); }
            public void repeat(int id) {}
        };
    }
}
