// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.psion;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.AtomicFile;
import java.io.*;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.LockSupport;

/** One worker owns the native machine, speaker and deterministic resume journal. */
final class EpocGuest {
    static { System.loadLibrary("psionepoc"); }
    static native long open(boolean color, boolean gray16, String rom, String card) throws IOException;
    static native void mount(long h) throws IOException;
    static native int step(long h, short[] output);
    static native void input(long h, int type, int x, int y, boolean down);
    static native void frame(long h, int[] output);
    static native void close(long h);

    interface Listener { void status(String text); void failed(String message); }
    final File rom, sis, directory;
    final boolean color, gray16;
    final Listener listener;
    private final AtomicFile journal;
    private final ConcurrentLinkedQueue<int[]> pending = new ConcurrentLinkedQueue<>();
    private final ArrayList<int[]> history = new ArrayList<>();
    private final int[] pixels;
    private volatile boolean updated, ready;
    volatile boolean stopped, paused = true;
    volatile int speed = 100;
    private int tick;
    private long handle;
    private int restoreEnd, restoredTicks, percentReported=-1;
    EpocGuest(File rom, File sis, File directory, boolean color, boolean gray16, Listener listener) {
        this.rom=rom; this.sis=sis; this.directory=directory; this.color=color; this.gray16=gray16; this.listener=listener;
        journal = new AtomicFile(new File(directory,"session-v1"));
        pixels = new int[640*(color ? 480 : 240)];
    }
    void event(int type, int x, int y, boolean down) {
        if (ready && !stopped) pending.add(new int[]{0,type,x,y,down ? 1 : 0});
    }
    boolean copy(int[] dest) {
        synchronized (pixels) {
            if (!updated) return false;
            System.arraycopy(pixels,0,dest,0,pixels.length);
            updated=false;
            return true;
        }
    }
    private void present() {
        synchronized (pixels) { frame(handle,pixels); updated=true; }
    }
    private void advance(int frames) {
        for (int i=0;i<frames && !stopped;i++) {
            step(handle,null);
            if (restoreEnd>0 && ++restoredTicks%64==0) {
                int percent=(int)(100L*restoredTicks/restoreEnd);
                if (percent!=percentReported) {
                    percentReported=percent;
                    listener.status("Restoring your Psion session · "+percent+"%");
                }
            }
        }
    }
    private void tap(int x,int y) {
        input(handle,1,x,y,true); advance(12);
        input(handle,1,x,y,false); advance(16);
    }
    private void key(int key) {
        input(handle,0,key,0,true); advance(8);
        input(handle,0,key,0,false); advance(16);
    }
    // Open the first (and only) file on E:. The user controls the guest installer.
    private void boot() throws IOException {
        if (color) {
            advance(3000); listener.status("Opening the installer card…"); mount(handle); advance(2600); key(148); advance(90);
            tap(147,10); advance(50); tap(329,116); advance(50);
            tap(374,167); advance(700); tap(90,32); tap(90,32);
        } else {
            advance(1630); tap(646,262); advance(64); tap(100,164); advance(200);
            mount(handle); advance(1200); tap(16,25); tap(197,20); tap(310,122);
            tap(475,150); advance(280); tap(97,35); tap(97,35);
        }
        advance(900);
    }
    private void apply(int[] e) { input(handle,e[1],e[2],e[3],e[4]!=0); }
    private void restore() throws IOException {
        FileInputStream file;
        try { file=journal.openRead(); }
        catch (FileNotFoundException missing) {
            if (journal.getBaseFile().exists()) throw missing;
            return;
        }
        try (DataInputStream in=new DataInputStream(new BufferedInputStream(file))) {
            if (in.readInt()!=0x45504331) throw new IOException("Unrecognized EPOC session");
            int end=in.readInt(), count=in.readInt();
            if (end<0 || count<0 || file.getChannel().size()!=12L+20L*count)
                throw new IOException("Incomplete EPOC session");
            restoreEnd=end;
            for (int i=0;i<count;i++) {
                int[] e={in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readInt()};
                if (e[0]<tick || e[0]>end) throw new IOException("Invalid EPOC session timing");
                advance(e[0]-tick);
                if (stopped) return;
                tick=e[0]; apply(e); history.add(e);
            }
            advance(end-tick); tick=end;
        }
    }
    private void save() throws IOException {
        FileOutputStream file=journal.startWrite();
        try {
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(file));
            out.writeInt(0x45504331); out.writeInt(tick); out.writeInt(history.size());
            for (int[] event:history) for(int value:event) out.writeInt(value);
            out.flush(); journal.finishWrite(file);
        } catch (IOException e) { journal.failWrite(file); throw e; }
    }
    void run() {
        AudioTrack audio=null;
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create EPOC session directory");
            File card=File.createTempFile("epoc-", ".img", directory);
            try {
                EpocCard.create(sis,card);
                handle=open(color,gray16,rom.getPath(),card.getPath());
            } finally { card.delete(); }
            boot();
            if (stopped) return;
            if (journal.getBaseFile().exists()) listener.status("Restoring your Psion session…");
            restore();
            if (stopped) return;
            present(); ready=true; listener.status("");
            int buffer=AudioTrack.getMinBufferSize(8000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            audio=new AudioTrack(AudioManager.STREAM_MUSIC,8000,AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(8192,buffer),AudioTrack.MODE_STREAM);
            audio.play();
            short[] samples=new short[1024];
            long deadline=System.nanoTime();
            int saved=tick, nextInput=tick;
            while (!stopped) {
                if (paused) {
                    if (saved!=tick) { save(); saved=tick; }
                    LockSupport.parkNanos(10_000_000); deadline=System.nanoTime();
                    continue;
                }
                if (tick>=nextInput) {
                    int[] event=pending.poll();
                    if (event!=null) {
                        event[0]=tick; apply(event); history.add(event);
                        nextInput=tick+3;
                    }
                }
                int count=step(handle,samples);
                if (count>0) audio.write(samples,0,count,AudioTrack.WRITE_NON_BLOCKING);
                tick++;
                if (tick%3==0) present();
                if (tick-saved>=640) { save(); saved=tick; }
                deadline+=1_562_500_000L/Math.max(1,speed);
                long now=System.nanoTime();
                if (deadline<now-50_000_000) deadline=now;
                LockSupport.parkNanos(deadline-now);
            }
            // Release held inputs at the saved boundary, including a pointer lifted by Activity teardown.
            java.util.HashMap<Integer,int[]> held=new java.util.HashMap<>();
            for(int[] e:history) {
                int key=e[1]==0 ? e[2] : -1;
                if(e[4]!=0) held.put(key,e); else held.remove(key);
            }
            for(int[] e:held.values()) history.add(new int[]{tick,e[1],e[2],e[3],0});
            save();
        } catch (IOException | RuntimeException error) { listener.failed(error.toString()); }
        finally {
            if (audio!=null) audio.release();
            if (handle!=0) close(handle);
        }
    }
}
