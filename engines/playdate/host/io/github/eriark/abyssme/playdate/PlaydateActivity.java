/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.file.Files;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class PlaydateActivity extends HandheldActivity {
    private static final String COMPANION="com.cranklab.emulator";
    private static final String SIGNER="f858b4e91c3bf8ed20e378e8e22b00ba078708a50334f0193d4515ed1fa3a81b";
    private final Object input=new Object();
    private final short[] audioBuffer=new short[8192];
    private AudioTrack output;
    private Thread worker;
    private volatile boolean running, paused=true;
    private volatile int speed=100;
    private int mask,presses,lastFrame;
    private final Crank crank = new Crank();
    private final android.util.SparseArray<RotaryGesture> sticks = new android.util.SparseArray<>();
    private final TouchDeck.Dial dial = new TouchDeck.Dial() {
        public float angle() { synchronized (input) { return crank.angle; } }
        public void turn(float degrees) { synchronized (input) { crank.turn(degrees); } }
    };
    @Override protected TouchDeck.Dial crankDial() { return dial; }
    @Override protected void resetStick() { sticks.clear(); }
    @Override protected void controllerMotion(ControllerInput pad, android.view.MotionEvent event, ProfileModel settings) {
        if (settings.playdateCrankStick == 2) { super.controllerMotion(pad,event,settings); return; }
        ControllerMotion.update(pad,event,settings.playdateCrankStick == 1,(id,x,y) -> {
            RotaryGesture gesture = sticks.get(id);
            if (gesture == null) { gesture = new RotaryGesture(); sticks.put(id,gesture); }
            dial.turn(gesture.sample(x,y));
        });
    }
    private volatile long published;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            ApplicationInfo companion=getPackageManager().getApplicationInfo(COMPANION,0);
            File core=new File(companion.nativeLibraryDir,"libcrank-core.so");
            byte[] certificate=new byte[32];
            for (int i=0;i<certificate.length;i++)
                certificate[i]=(byte)Integer.parseInt(SIGNER.substring(i*2,i*2+2),16);
            if (!getPackageManager().hasSigningCertificate(COMPANION,certificate,PackageManager.CERT_INPUT_SHA256))
                throw new IOException("Install the companion signed by the CrankLab release publisher.");
            String error=PlaydateCore.open(core.getAbsolutePath());
            if (error!=null) throw new IOException(error);
            String id=getIntent().getStringExtra("installed");
            File game=new PlaydateLibrary().unpack(this,id);
            File data=new File(StoragePaths.library(this),"playdate/data/"+id);
            Files.createDirectories(data.toPath());
            prepareSession(new File(Config.getConfigsDir(),"playdate-"+id));
            if (!PlaydateCore.start(game.getPath(),data.getPath())) throw new IOException("The Playdate runtime could not open this game.");
            running=true;
            worker=new Thread(this::clock,"Playdate clock");
            worker.start();
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (PackageManager.NameNotFoundException e) { fail("Install the CrankLab v0.3.0-beta.1 ARM64 companion to play."); }
        catch (IOException | RuntimeException | LinkageError e) { if (running) stopCore(); fail(e.toString()); }
    }
    @Override protected void configureProfile(ProfileModel p) { PlaydateLibrary.defaults(p); }
    @Override protected ControllerInput.Sink keys() {
        return new LibretroKeys() {
            @Override protected void button(int id,boolean down) {
                synchronized (input) {
                    int bit;
                    switch (id) {
                        case 4: bit=4;break;
                        case 5: bit=8;break;
                        case 6: bit=1;break;
                        case 7: bit=2;break;
                        case 0: bit=16;break;
                        case 8: bit=32;break;
                        case 10: case 11:
                            crank.shoulder(id == 11, down, System.nanoTime());
                            return;
                        case 3:
                            if (!down && !paused) new Handler(Looper.getMainLooper()).post(PlaydateActivity.this::gameMenu);
                            return;
                        case 2:
                            if (down) crank.toggleDock(System.nanoTime());
                            return;
                        default: return;
                    }
                    if (down) { mask|=bit; presses|=bit; } else mask&=~bit;
                }
            }
        };
    }
    private float lastY=Float.NaN;
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x,float y,boolean held) {
        synchronized(input) {
            if (held && !Float.isNaN(lastY) && y!=lastY) crank.turn((lastY-y)*1.5f);
            lastY=held ? y : Float.NaN;
        }
    }
    @Override protected void more(GameMenuDialog parent) {
        parent.action("Playdate system menu",0,()->{ parent.dismiss(); gameMenu(); });
    }
    private void gameMenu() {
        if (!running || isFinishing() || isDestroyed()) return;
        PlaydateCore.menuOpen(true);
        GameMenuDialog menu=new GameMenuDialog(this,getTitle().toString());
        menu.setOnDismissListener(d->PlaydateCore.menuOpen(false));
        menu.show();
        menu.page("Playdate system menu");
        try {
            org.json.JSONArray items=new org.json.JSONObject(PlaydateCore.menu()).optJSONArray("items");
            if (items==null || items.length()==0) menu.message("This game has no menu items.");
            else for (int i=0;i<items.length();i++) {
                org.json.JSONObject item=items.getJSONObject(i);
                int id=item.getInt("id"),kind=item.getInt("kind"),value=item.optInt("value");
                String title=item.getString("title");
                menu.action(title,kind==1 && value!=0 ? android.R.drawable.checkbox_on_background : 0,()->{
                    org.json.JSONArray choices=item.optJSONArray("options");
                    if (kind==2 && choices!=null) {
                        menu.page(title);
                        for (int j=0;j<choices.length();j++) {
                            int selection=j+1;
                            menu.action(choices.optString(j),selection==value ? android.R.drawable.checkbox_on_background : 0,
                                ()->{PlaydateCore.select(id,selection);menu.dismiss();});
                        }
                    } else { PlaydateCore.select(id,kind==1 && value==0 ? 1 : 0); menu.dismiss(); }
                });
            }
        } catch (org.json.JSONException bad) { menu.message("Game menu unavailable."); }
        menu.action("Resume",android.R.drawable.ic_media_play,menu::dismiss);
    }
    private void clock() {
        try {
            int min=AudioTrack.getMinBufferSize(44100,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            output=new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(32768,min)).build();
            long deadline=System.nanoTime();
            while (running) {
                if (paused || PlaydateCore.status()!=2) {
                    if (output.getPlayState()==AudioTrack.PLAYSTATE_PLAYING) { output.pause(); output.flush(); }
                    Thread.sleep(8); deadline=System.nanoTime(); continue;
                }
                if (output.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING) output.play();
                float rate=PlaydateCore.rate(); if (!(rate>=1 && rate<=100)) rate=30;
                synchronized (input) {
                    float delta=crank.consume(System.nanoTime());
                    PlaydateCore.buttons(mask|presses);
                    PlaydateCore.turn(delta,crank.docked); presses=0;
                }
                PlaydateCore.step();
                int count=PlaydateCore.audio(audioBuffer);
                if (count>0) output.write(audioBuffer,0,count,AudioTrack.WRITE_NON_BLOCKING);
                deadline+=(long)(100_000_000_000d/(rate*speed));
                long wait=deadline-System.nanoTime();
                if (wait>0) java.util.concurrent.TimeUnit.NANOSECONDS.sleep(wait);
                else if (wait < -100_000_000L) deadline=System.nanoTime();
            }
        } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        catch (RuntimeException e) { runOnUiThread(()->fail(e.toString())); }
        finally { if (output!=null) output.release(); }
    }
    @Override protected void pauseCore(boolean value) {
        if (!running) return;
        paused=value;
        if (value) synchronized(input) { mask=presses=0; lastY=Float.NaN; crank.pause(); }
        PlaydateCore.pause(value);
    }
    @Override protected void stopCore() {
        running=false;
        if (worker!=null) {
            worker.interrupt();
            try { worker.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        PlaydateCore.stop();
    }
    @Override protected int width() { return 400; }
    @Override protected int height() { return 240; }
    @Override protected boolean exited() { return running && PlaydateCore.status()==0; }
    @Override protected String error() { return running && PlaydateCore.status()==3 ? PlaydateCore.error() : null; }
    @Override protected void setSpeed(int value) { speed=Math.max(1,value); }
    @Override protected boolean frame(int[] pixels) {
        int serial=PlaydateCore.frame(pixels);
        if (serial==0 || serial==lastFrame) return false;
        lastFrame=serial; published=Integer.toUnsignedLong(serial); return true;
    }
    @Override protected long presentedFrames() { return published; }
}
