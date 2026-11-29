// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.VolumeControl;
import opendoja.audio.mld.ma3.MLD;
import opendoja.audio.mld.ma3.MLDPlayer;
import opendoja.audio.mld.ma3.SineSamplerProvider;

public final class AudioPresenter implements MediaPresenter {
    private volatile MediaListener listener;
    private int generation;
    public synchronized MediaResource getMediaResource() { return sound; }
    public void setMediaListener(MediaListener next) { listener = next; }
    private static final Set<AudioPresenter> presenters = Collections.newSetFromMap(new WeakHashMap<>());
    private MediaManager.Sound sound;
    private Thread worker;
    private Player standard;
    private AudioTrack track;
    private int volume = 100;
    private int repeats;
    private boolean paused;

    public static AudioPresenter getAudioPresenter() { return getAudioPresenter(0); }
    public static synchronized AudioPresenter getAudioPresenter(int port) {
        if (port < 0) throw new IllegalArgumentException("Negative audio port");
        AudioPresenter presenter = new AudioPresenter();
        presenters.add(presenter);
        return presenter;
    }
    static synchronized void stopAll() { for (AudioPresenter p : presenters) p.stop(); }
    public synchronized void setSound(MediaSound sound) { stop(); this.sound = (MediaManager.Sound)sound; }
    public synchronized void setAttribute(int key, int value) {
        if (key == 6) repeats = value;
        if (key == 4) {
            volume = Math.max(0,Math.min(100,value));
            if (track != null) track.setVolume(volume/100f);
            if (standard != null && standard.getControl("VolumeControl") instanceof VolumeControl)
                ((VolumeControl) standard.getControl("VolumeControl")).setLevel(volume);
        }
    }
    public void play() { play(0); }
    public synchronized void play(int offsetMs) {
        if (offsetMs < 0) throw new IllegalArgumentException("Negative start time");
        stop();
        if (sound == null) return;
        byte[] bytes = sound.bytes;
        if (bytes == null) throw new IllegalStateException("Call use() on the sound first");
        if (bytes.length >= 8 && bytes[0]=='m' && bytes[1]=='e' && bytes[2]=='l' && bytes[3]=='o') {
            int count = repeats;
            int playback = generation;
            worker = new Thread(() -> streamMld(bytes, offsetMs, count, playback),"DoJa MLD");
            worker.start();
        } else {
            try {
                String type = bytes.length > 3 && bytes[0]=='M' && bytes[1]=='T' ? "audio/midi"
                        : bytes.length > 3 && bytes[0]=='R' && bytes[1]=='I' ? "audio/wav" : "audio/mpeg";
                standard = Manager.createPlayer(new ByteArrayInputStream(bytes),type);
                int playback = generation;
                standard.addPlayerListener((player,event,data) -> {
                    if (javax.microedition.media.PlayerListener.END_OF_MEDIA.equals(event)) complete(playback);
                });
                standard.realize();
                standard.setLoopCount(repeats < 0 ? -1 : repeats+1);
                standard.setMediaTime(offsetMs*1000L);
                setAttribute(4,volume);
                standard.start();
            } catch (Exception error) { stop(); Log.w("DoJa","Cannot play sound",error); }
        }
    }

    private void streamMld(byte[] bytes, int offsetMs, int repeats, int playback) {
        final int rate = 22050;
        AudioTrack output = null;
        try {
            int declared = java.nio.ByteBuffer.wrap(bytes,4,4).getInt();
            if (declared < 0 || declared > bytes.length-8) throw new IllegalArgumentException("Invalid MLD length");
            MLD song = new MLD(bytes);
            output = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(4096,AudioTrack.getMinBufferSize(rate,
                    AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT)),AudioTrack.MODE_STREAM);
            synchronized (this) {
                if (worker != Thread.currentThread()) return;
                track = output;
                output.setVolume(volume/100f);
                if (!paused) output.play();
            }
            short[] pcm = new short[1024];
            float[] samples = new float[pcm.length];
            long skip = (long)offsetMs*rate/1000;
            long written = 0;
            do {
                MLDPlayer player = new MLDPlayer(song,new SineSamplerProvider(), rate);
                player.setLoopEnabled(false);
                while (!Thread.currentThread().isInterrupted()) {
                    Arrays.fill(samples,0f);
                    int frames = player.render(samples,0,samples.length/2);
                    player.drainEvents(event -> {});
                    if (frames < 0) break;
                    int start = (int)Math.min(frames,skip);
                    skip -= start;
                    for (int i=start*2;i<frames*2;i++) pcm[i]=(short)Math.round(Math.max(-1f,Math.min(1f,samples[i]))*32767);
                    int at=start*2;
                    while (at < frames*2 && !Thread.currentThread().isInterrupted()) {
                        int n = output.write(pcm,at,frames*2-at);
                        if (n <= 0) return;
                        at+=n;
                        written+=n;
                    }
                }
            } while (!Thread.currentThread().isInterrupted() && (repeats < 0 || repeats-- > 0));
            while (!Thread.currentThread().isInterrupted() && Integer.toUnsignedLong(output.getPlaybackHeadPosition()) < written/2)
                Thread.sleep(10);
            if (!Thread.currentThread().isInterrupted()) complete(playback);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (Exception error) { Log.w("DoJa","Cannot play MLD",error); }
        finally {
            synchronized (this) {
                if (track == output) track = null;
                if (worker == Thread.currentThread()) worker = null;
            }
            if (output != null) output.release();
        }
    }
    private void complete(int playback) {
        IApplication app = IApplication.getCurrentApp();
        if (app == null) return;
        javax.microedition.lcdui.Display.getDisplay(app).callSerially(() -> {
            MediaListener target;
            synchronized (this) { target = generation == playback ? listener : null; }
            if (target != null) target.mediaAction(this,3,0);
        });
    }
    public synchronized void pause() {
        if (paused || (worker == null && standard == null)) return;
        paused = true;
        if (track != null) track.pause();
        try { if (standard != null) standard.stop(); }
        catch (javax.microedition.media.MediaException e) { Log.w("DoJa", "Cannot pause sound", e); }
    }
    public synchronized void restart() {
        if (!paused) return;
        paused = false;
        if (track != null) track.play();
        try { if (standard != null) standard.start(); }
        catch (javax.microedition.media.MediaException e) { Log.w("DoJa", "Cannot resume sound", e); }
    }
    public synchronized void stop() {
        paused = false;
        generation++;
        if (worker != null) { worker.interrupt(); worker = null; }
        if (track != null) { track.pause(); track.flush(); track = null; }
        if (standard != null) { standard.close(); standard = null; }
    }
    public void close() { stop(); }
}
