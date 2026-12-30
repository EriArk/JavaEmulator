/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.exen;

import android.os.Bundle;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class ExenActivity extends HandheldActivity {
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new ExenLibrary().installed(this,id);
            saves = new File(StoragePaths.library(this),"exen/data/" + id);
            Files.createDirectories(saves.toPath());
            File firmware = new File(StoragePaths.library(this), "exen/system/gensimu.exe");
            if (!firmware.isFile()) throw new IOException("Install gensimu.exe from the ExEn V2 simulator under System files.");
            prepareSession(new File(Config.getConfigsDir(),"exen-" + id));
            if (!ExenCore.start(game.getPath(),saves.getPath())) throw new IOException("Could not load the ExEn game or its system files");
            sessionStarted(getIntent().getStringExtra("title"));
            String notice = ExenCore.progressNotice(saves);
            if (notice != null)
                android.widget.Toast.makeText(this, notice, android.widget.Toast.LENGTH_LONG).show();
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("Handset screen size", android.R.drawable.ic_menu_crop, () -> {
            menu.page("Handset screen size");
            for (String size : new String[]{"132 × 176", "101 × 80", "112 × 112", "120 × 143", "128 × 128", "128 × 141", "128 × 160"}) {
                menu.action(size, 0, () -> {
                    String[] dimensions = size.split(" × ");
                    try {
                        android.util.AtomicFile file = new android.util.AtomicFile(new File(saves, "display.ini"));
                        FileOutputStream out = file.startWrite();
                        try {
                            String ini = "[Manuf.003]\nEXEN_DISPLAY_WIDTH=" + dimensions[0] +
                                    "\nEXEN_DISPLAY_HEIGHT=" + dimensions[1] + "\n";
                            out.write(ini.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                            file.finishWrite(out);
                        } catch (IOException e) { file.failWrite(out); throw e; }
                        menu.dismiss();
                        recreate();
                    } catch (IOException e) { fail(e.toString()); }
                });
            }
        });
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves, ExenCore.SLOT).isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    @Override protected boolean canSaveOnExit() { return true; }
    @Override protected void saveAndExit() { checkpoint(null, true); }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = ExenCore.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : "Could not " + (save ? "save" : "load") + " state", android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu == null) finish();
                else if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "Exen save state").start();
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int code) { setKey(code, true); }
            public void release(int code) { setKey(code, false); }
            public void repeat(int code) {}
        };
    }
    private void setKey(int code, boolean down) {
        int button;
        switch (code) {
            case '0': button = 14; break;
            case '1': button = 10; break;
            case '2': case -1: button = 4; break;
            case '3': button = 11; break;
            case '4': case -3: button = 6; break;
            case '5': button = 0; break;
            case -5: button = 3; break;
            case '6': case -4: button = 7; break;
            case '7': button = 12; break;
            case '8': case -2: button = 5; break;
            case '9': button = 13; break;
            case -6: button = 3; break;
            case -7: button = 2; break;
            case '*': button = 1; break;
            case '#': button = 9; break;
            default: return;
        }
        ExenCore.button(button, down);
    }
    private int geometry = (132 << 16) | 176;
    @Override protected int framebufferGeometry() { return geometry = ExenCore.geometry(); }
    @Override protected int artworkWarmupFrames() { return 2; }
    @Override protected void setSpeed(int percent) { ExenCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { ExenCore.pause(paused); }
    @Override protected void stopCore() { ExenCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return ExenCore.frame(pixels); }
    @Override protected int width() { return geometry >>> 16; }
    @Override protected int height() { return geometry & 65535; }
    @Override protected boolean exited() { return ExenCore.exited(); }
}
