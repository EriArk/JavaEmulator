// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zaurus;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class ZaurusActivity extends HandheldActivity {
    private NativeHandheldProcess machine;
    private boolean closing;
    private boolean leaving() { return closing || isFinishing() || isDestroyed(); }
    private boolean ready, saving, exitAfterSave;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        String id = getIntent().getStringExtra("installed");
        if (id == null || !id.matches("[0-9a-f]{64}")) { fail("Invalid cartridge identity"); return; }
        // Claim the session before starting any slow work. A later Play always wins.
        try { prepareSession(new File(Config.getConfigsDir(), "zaurus-" + id)); }
        catch (IOException ex) { fail(ex.getMessage()); return; }
        TextView status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setText("Preparing Sharp Zaurus…");
        setContentView(status);
        new Thread(() -> {
            try {
                File game = new ZaurusLibrary().installed(this,id);
                File system = ZaurusLibrary.system(this);
                File runner = new File(getApplicationInfo().nativeLibraryDir, "libzaurus_run.so");
                File drive = ZaurusDisk.open(system, game, runner, getCacheDir());
                runOnUiThread(() -> {
                    if (leaving()) return;
                    machine = new NativeHandheldProcess(new NativeHandheldProcess.Listener() {
                        public void legacy() {}
                        public void ready(int width,int height) {
                            if (leaving() || ready) return;
                            ready = true;
                            sessionStarted(getIntent().getStringExtra("title"));
                        }
                        public void saved(String error) {
                            if (leaving() || !saving) return;
                            saving = false;
                            if (error == null && exitAfterSave) { finish(); return; }
                            exitAfterSave = false;
                            Toast.makeText(ZaurusActivity.this,error == null ? "Zaurus session saved" : error,Toast.LENGTH_SHORT).show();
                        }
                        public void failed(String error) {
                            if (leaving()) return;
                            stopped();
                            fail(error);
                        }
                        public void finished() {
                            if (leaving()) return;
                            stopped();
                            finish();
                        }
                    });
                    status.setText("Starting Sharp Zaurus…");
                    machine.start(Arrays.asList(runner.getPath(), ZaurusDisk.nand(system).getPath(), drive.getPath()),
                            getCacheDir(), null, null, drive.getParentFile());
                });
            } catch (IOException | RuntimeException ex) {
                runOnUiThread(() -> { if (!leaving()) fail(ex.getMessage()); });
            }
        },"Zaurus disk").start();
    }
    private void stopped() {
        ready = saving = exitAfterSave = false;
        closing = true;
        if (machine != null) { machine.close(); machine = null; }
    }
    @Override protected int width() { return 640; }
    @Override protected int height() { return 480; }
    @Override protected boolean frame(int[] pixels) { return ready && machine.frame(pixels); }
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x,float y,boolean down) { command('T',down ? (int)x : -1, (int)y); }
    @Override protected boolean exited() { return false; }
    private void command(char type,int a,int b) { if (ready) machine.command(type,a,b); }
    @Override protected void pauseCore(boolean value) { command('P',value ? 1 : 0,0); }
    @Override protected void setSpeed(int percent) { command('V',percent,0); }
    @Override protected void configureProfile(ProfileModel profile) { LibretroKeys.defaultMappings(profile); }
    @Override protected ControllerInput.Sink keys() {
        return new LibretroKeys() {
            protected void button(int id,boolean down) {
                final int[] keys = {16,76,16,4,5,6,7,8,9,4};
                if (id >= 0 && id < keys.length) command('K',keys[id],down ? 1 : 0);
            }
        };
    }
    private void save(boolean exit) {
        if (!canSaveOnExit()) return;
        saving = true;
        exitAfterSave = exit;
        command('S', exit ? 1 : 0, 0);
    }
    @Override protected boolean canSaveOnExit() { return ready && !saving && !leaving(); }
    @Override protected void saveAndExit() { save(true); }
    @Override protected void more(GameMenuDialog menu) {
        menu.action("Save Zaurus session",android.R.drawable.ic_menu_save,() -> { menu.dismiss(); save(false); });
    }
    @Override protected void stopCore() {
        closing = true;
        if (ready) {
            // The runner saves and terminates on Q. Do not destroy it before Q is written.
            machine.command('Q', 0, 0);
            machine = null;
            ready = false;
        } else stopped();
    }
    @Override public void finish() {
        super.finish();
        if (!ready && isFinishing()) stopped();
    }
    @Override public void onDestroy() {
        if (!ready) stopped();
        super.onDestroy();
    }
}
