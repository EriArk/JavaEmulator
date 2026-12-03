// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zaurus;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import ru.playsoftware.j2meloader.catalog.ZaurusMedia;
import ru.playsoftware.j2meloader.catalog.ZaurusDiskBackup;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class ZaurusActivity extends HandheldActivity {
    private NativeHandheldProcess machine;
    private volatile boolean closing;
    private boolean ready, saving, exitAfterSave;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        String id = getIntent().getStringExtra("installed");
        TextView status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setText("Preparing Sharp Zaurus…");
        setContentView(status);
        new Thread(() -> {
            try {
                File game = new ZaurusLibrary().installed(this,id);
                File folder = new File(game.getParentFile(),"machine");
                Files.createDirectories(folder.toPath());
                File system = ZaurusLibrary.system(this);
                File nand = new File(system,"nand.bin"), archive = new File(system,"hdd1.tar");
                if (!nand.isFile() || !archive.isFile()) throw new IOException("Add the SL-C3000 NAND and complete HDD1 archive in the Sharp Zaurus library.");
                File runner = new File(getApplicationInfo().nativeLibraryDir,"libzaurus_run.so");
                File drive = new File(folder,"microdrive.img");
                if (!drive.isFile()) createDisk(runner,archive,game,drive);
                runOnUiThread(() -> {
                    if (closing || isFinishing()) return;
                    try { prepareSession(new File(Config.getConfigsDir(),"zaurus-" + id)); }
                    catch (IOException ex) { fail(ex.getMessage()); return; }
                    machine = new NativeHandheldProcess(new NativeHandheldProcess.Listener() {
                        public void legacy() {}
                        public void ready(int width,int height) {
                            if (closing) return;
                            ready = true;
                            sessionStarted(getIntent().getStringExtra("title"));
                        }
                        public void saved(String error) {
                            saving = false;
                            if (closing) return;
                            if (error == null && exitAfterSave) { finish(); return; }
                            exitAfterSave = false;
                            Toast.makeText(ZaurusActivity.this,error == null ? "Zaurus session saved" : error,Toast.LENGTH_SHORT).show();
                        }
                        public void failed(String error) { if (!closing) fail(error); }
                        public void finished() { if (machine != null) machine.close(); }
                    });
                    status.setText("Starting Sharp Zaurus…");
                    machine.start(Arrays.asList(runner.getPath(),nand.getPath(),drive.getPath()),getCacheDir(),null,null,folder);
                });
            } catch (IOException | RuntimeException ex) {
                runOnUiThread(() -> { if (!closing) fail(ex.getMessage()); });
            }
        },"Zaurus disk").start();
    }
    private void createDisk(File runner,File firmware,File game,File drive) throws IOException {
        File archive = File.createTempFile("zaurus-",".tgz",getCacheDir());
        File temp = File.createTempFile(".disk-",".img",drive.getParentFile());
        try {
            File backup = new File(drive.getParentFile(),ZaurusDiskBackup.PORTABLE);
            if (backup.isFile()) {
                ZaurusDiskBackup.decode(backup,temp);
                Files.move(temp.toPath(),drive.toPath(),StandardCopyOption.ATOMIC_MOVE);
                Files.deleteIfExists(backup.toPath());
                return;
            }
            List<String> args = ZaurusMedia.arguments(ZaurusMedia.launcher(new FileInputStream(game),null));
            ZaurusMedia.prepare(firmware,game,args,archive);
            Process build = new ProcessBuilder(runner.getPath(),"--prepare",archive.getPath(),temp.getPath()).redirectErrorStream(true).start();
            String reason = "";
            try (BufferedReader in = new BufferedReader(new InputStreamReader(build.getInputStream()))) {
                for (String line; (line=in.readLine()) != null;) reason=line;
                if (build.waitFor()!=0) throw new IOException("Could not prepare Zaurus disk. " + reason);
            } catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IOException(ex); }
            finally { build.destroy(); }
            Files.move(temp.toPath(),drive.toPath(),StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(archive.toPath()); Files.deleteIfExists(temp.toPath()); }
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
        if (!ready || saving) return;
        saving = true;
        exitAfterSave = exit;
        command('S',0,0);
    }
    @Override protected boolean canSaveOnExit() { return ready; }
    @Override protected void saveAndExit() { save(true); }
    @Override protected void more(GameMenuDialog menu) {
        menu.action("Save Zaurus session",android.R.drawable.ic_menu_save,() -> { menu.dismiss(); save(false); });
    }
    @Override protected void stopCore() {
        if (ready) machine.command('Q',0,0);
        else if (machine != null) machine.close();
        ready = false;
    }
    @Override public void onDestroy() {
        closing = true;
        if (!ready && machine != null) machine.close();
        super.onDestroy();
    }
}
