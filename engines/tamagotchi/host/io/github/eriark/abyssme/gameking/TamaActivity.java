/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.app.NotificationManager;
import android.media.*;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.util.Arrays;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class TamaActivity extends HandheldActivity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final byte[] matrix=new byte[512];
    private final short[] samples=new short[320];
    private TamaPet pet;
    private String id,title;
    private AudioTrack audio;
    private boolean playing,updated,catchingUp;
    private int buttons,latched,speed=100;
    private long lastSave;
    private final Runnable tick=this::tick;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            id=getIntent().getStringExtra("installed"); title=getIntent().getStringExtra("title");
            TamaPet.dir(this,id);
            prepareSession(new File(Config.getConfigsDir(),"tamagotchi-"+id));
            getSystemService(NotificationManager.class).cancel(id,1);
            sessionStarted(title);
        } catch (IOException e) { fail(e.getMessage()); }
    }
    @Override protected ControllerInput.Sink keys() {
        return new LibretroKeys() {
            @Override protected void button(int id,boolean down) {
                int bit=id==9 ? 1 : id==8 ? 2 : id==0 ? 4 : 0;
                if (down) { buttons|=bit; latched|=bit; } else buttons&=~bit;
            }
        };
    }
    @Override protected void setSpeed(int percent) { speed=percent; }
    @Override protected void pauseCore(boolean pause) {
        if (playing==!pause) return;
        playing=!pause; handler.removeCallbacks(tick);
        if (playing) handler.post(tick);
        else { buttons=latched=0; closePet(); }
    }
    private void tick() {
        if (!playing) return;
        try {
            if (pet==null) {
                pet=TamaPet.acquire(this,id);
                if (pet==null) { handler.postDelayed(tick,100); return; }
                if (pet.behind()>60_000) Toast.makeText(this,"Catching up with your pet…",Toast.LENGTH_SHORT).show();
                catchingUp=pet.behind()>150;
                lastSave=SystemClock.elapsedRealtime();
            }
            long lag=pet.behind();
            if (catchingUp && lag>40) {
                pet.advance(Math.min(lag,30_000),100,0,null);
                updated=true;
            } else {
                catchingUp=false;
                if (lag>0) {
                    long span=Math.min(lag,80);
                    pet.advance(span,speed,buttons|latched,samples);
                    latched=0; output(); updated=true;
                }
            }
            if (SystemClock.elapsedRealtime()-lastSave>=10_000) {
                pet.persist(); lastSave=SystemClock.elapsedRealtime();
            }
            handler.postDelayed(tick,catchingUp ? 1 : 20);
        } catch (IOException | RuntimeException | LinkageError e) { fail(e.toString()); }
    }
    private void output() {
        if (audio==null) {
            int size=AudioTrack.getMinBufferSize(16000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            audio=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(size,4096)).build();
            audio.play();
        }
        audio.write(samples,0,samples.length,AudioTrack.WRITE_NON_BLOCKING);
    }
    private void closePet() {
        if (audio!=null) { audio.release(); audio=null; }
        if (pet!=null) {
            try (TamaPet closing=pet) {
                closing.persist();
                if (new File(closing.dir,"care.enabled").isFile())
                    TamaCareJob.nextCheck(this,id,title,0,1000);
            }
            catch (IOException e) { Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show(); }
            finally { pet=null; }
        }
    }
    @Override protected void stopCore() { playing=false; handler.removeCallbacks(tick); closePet(); }
    @Override protected boolean exited() { return false; }
    @Override protected int width() { return 128; }
    @Override protected int height() { return 104; }
    // Seven rows per icon, four care actions above and four below the LCD matrix.
    private static final int[][] SYMBOLS={
        {4,22,30,63,63,30,12},{12,12,12,30,63,30,12},{30,33,45,33,51,30,0},{8,12,6,30,63,63,30},
        {6,14,28,56,49,35,6},{8,28,28,62,63,30,0},{33,51,45,33,33,30,0},{12,12,12,12,0,12,0}};
    @Override protected boolean frame(int[] pixels) {
        if (!updated || pet==null) return false;
        updated=false; TamaCore.lcd(matrix);
        int paper=0xffb9c4a0, ink=0xff273527, ghost=0xffaab698;
        Arrays.fill(pixels,paper);
        for (int y=0;y<16;y++) for (int x=0;x<32;x++) {
            int c=matrix[y*32+x]!=0 ? ink : ghost;
            for (int dy=0;dy<3;dy++) Arrays.fill(pixels,(20+y*4+dy)*128+x*4,(20+y*4+dy)*128+x*4+3,c);
        }
        for (int i=0;i<8;i++) {
            int c=(pet.icons & (1<<i))!=0 ? ink : ghost;
            int origin=(i<4 ? 2 : 87)*128+(i%4)*32+10;
            for (int y=0;y<7;y++) for (int x=0;x<6;x++) if ((SYMBOLS[i][y] & (32>>x))!=0) {
                int p=origin+y*256+x*2; pixels[p]=pixels[p+1]=pixels[p+128]=pixels[p+129]=c;
            }
        }
        return true;
    }
    @Override protected void more(GameMenuDialog menu) {
        try {
            menu.action("Start a new egg",android.R.drawable.ic_menu_revert,() ->
                    new android.app.AlertDialog.Builder(this).setTitle("Start a new egg?")
                            .setMessage("This replaces the current pet in " + title + ".")
                            .setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton("Start new egg",(dialog,button) -> {
                                try (TamaPet current=TamaPet.acquire(this,id)) {
                                    if (current==null) throw new IOException("A care check is finishing. Try again in a moment.");
                                    current.newEgg();
                                    getSystemService(NotificationManager.class).cancel(id,1);
                                    menu.dismiss();
                                } catch (IOException e) { Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show(); }
                            }).show());
            boolean enabled=new File(TamaPet.dir(this,id),"care.enabled").isFile();
            menu.action(enabled ? "Turn off pet alerts" : "Turn on pet alerts",android.R.drawable.ic_dialog_info,() -> {
                menu.dismiss();
                if (!enabled && Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        !=android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},713);
                else alerts(!enabled);
            });
        } catch (IOException e) { fail(e.toString()); }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        if (request==713) {
            if (grants.length>0 && grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED) alerts(true);
            else Toast.makeText(this,"Pet alerts are off. Your pet’s clock keeps running.",Toast.LENGTH_LONG).show();
        }
    }
    private void alerts(boolean enabled) {
        try {
            TamaCareJob.configure(this,id,title,enabled);
            Toast.makeText(this,enabled ? "Pet alerts on" : "Pet alerts off",Toast.LENGTH_SHORT).show();
        } catch (IOException e) { Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show(); }
    }
}
