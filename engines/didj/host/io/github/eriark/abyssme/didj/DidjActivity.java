// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import android.util.Log;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class DidjActivity extends HandheldActivity {
    private NativeHandheldProcess machine;
    private Path runtime;
    private boolean ready, closing;
    private boolean leaving() { return closing || isFinishing() || isDestroyed(); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        String id=getIntent().getStringExtra("installed");
        // Claim the session before the worker can be overtaken by a newer game.
        if (id==null || !id.matches("[0-9a-f]{64}")) { fail("Invalid cartridge identity"); return; }
        try { prepareSession(new File(Config.getConfigsDir(),"didj-"+id)); }
        catch (IOException ex) { fail(ex.getMessage()); return; }
        TextView status=new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setText("Preparing LeapFrog Didj…");
        setContentView(status);
        new Thread(()->{
            try {
                File game=new DidjLibrary().installed(this,id);
                File folder=game.getParentFile();
                File userdata=new File(folder,"userdata");
                // Stock partitions have empty download directories even on a new handheld.
                // Lightning enumerates them when opening a profile, before any downloads exist.
                for (String name:new String[]{"MDL","CYO","GameIcons"})
                    Files.createDirectories(userdata.toPath().resolve("Didj/Data").resolve(name));
                Path tree=DidjLibrary.runtime(this);
                runOnUiThread(()->{
                    runtime=tree;
                    if (leaving()) { cleanup(); return; }
                    machine=new NativeHandheldProcess(new NativeHandheldProcess.Listener() {
                        public void ready(int w,int h) {
                            if (leaving() || ready) return;
                            ready=true;
                            sessionStarted(getIntent().getStringExtra("title"));
                        }
                        public void legacy() {}
                        public void saved(String error) {}
                        public void failed(String error) {
                            if (leaving()) return;
                            stopCore();
                            fail(error);
                        }
                        public void finished() { if (!leaving()) finish(); }
                    },true);
                    File runner=new File(getApplicationInfo().nativeLibraryDir,"libdidj_run.so");
                    machine.start(Arrays.asList(runner.toString(),new File(folder,"cart").toString(),"--root",tree.toString(),
                            "--userdata",userdata.toString()),getCacheDir(),null,null,folder);
                });
            } catch (IOException | RuntimeException ex) { runOnUiThread(()->{ if (!leaving()) fail(ex.getMessage()); }); }
        },"Didj system").start();
    }
    @Override protected int width() { return 320; }
    @Override protected int height() { return 240; }
    @Override protected boolean frame(int[] pixels) { return ready && machine.frame(pixels); }
    @Override protected boolean exited() { return false; }
    private void send(char type,int a,int b) { if (ready) machine.command(type,a,b); }
    @Override protected void pauseCore(boolean paused) { send('P',paused?1:0,0); }
    @Override protected void setSpeed(int percent) { send('V',percent,0); }
    @Override protected void configureProfile(ProfileModel p) { LibretroKeys.defaultMappings(p); }
    @Override protected ControllerInput.Sink keys() { return new LibretroKeys() {
        private final int[] buttons={5,11,8,10,0,1,3,2,4,9,6,7};
        protected void button(int id,boolean down) { if (id>=0 && id<buttons.length) send('K',buttons[id],down?1:0); }
    }; }
    private void cleanup() {
        if (runtime==null) return;
        try { DidjFiles.remove(runtime); runtime=null; }
        catch (IOException ex) { Log.w("Didj","Session cleanup",ex); }
    }
    @Override protected void stopCore() {
        closing=true;
        ready=false;
        if (machine!=null) { machine.close(); machine=null; }
        cleanup();
    }
    @Override public void finish() {
        super.finish();
        // The shared host only owns a running core after the first ready packet.
        if (!ready && isFinishing()) stopCore();
    }
    @Override public void onDestroy() {
        if (!ready) stopCore();
        super.onDestroy();
    }
}
