// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import android.os.Bundle;
import android.util.Log;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class BadaActivity extends HandheldActivity {
    private int width, height, penX, penY;
    private boolean touching, paused = true;
    private volatile boolean closed, done;
    private volatile String failure;
    private Process process;
    private int speed = 100;
    private OutputStream commands;
    private IntBuffer latest;
    private long serial;
    private volatile String lastError;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File directory = new BadaLibrary().directory(this, id);
            Properties p = BadaLibrary.details(directory);
            width = Integer.parseInt(p.getProperty("width", "480"));
            height = Integer.parseInt(p.getProperty("height", "800"));
            if (width <= 0 || height <= 0 || (long)width * height > 4096L * 4096) throw new IOException("Invalid game surface size");
            File saves = new File(StoragePaths.library(this), "bada/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(), "bada-" + id));
            sessionStarted(p.getProperty("title"));
            new Thread(() -> play(new File(directory, "game.zip"), saves), "bada player").start();
        } catch (IOException | RuntimeException e) { fail(e.toString()); }
    }

    private void play(File game, File saves) {
        File temp = null;
        Process guest = null;
        try {
            File root = BadaRuntime.prepare(this);
            temp = BadaRuntime.newSession(this);
            synchronized (this) {
                if (closed) return;
                guest = BadaRuntime.start(this, root, temp, game, saves, width, height);
                process = guest;
                commands = guest.getOutputStream();
                command("speed " + speed);
                command(paused ? "pause" : "resume");
            }
            InputStream errors = guest.getErrorStream();
            new Thread(() -> readErrors(errors), "bada diagnostics").start();
            byte[] read = new byte[width * height * 4];
            byte[] display = new byte[read.length];
            try (DataInputStream frames = new DataInputStream(new BufferedInputStream(guest.getInputStream()))) {
                while (true) {
                    frames.readFully(read);
                    synchronized (this) {
                        byte[] swap = display;
                        display = read;
                        read = swap;
                        latest = ByteBuffer.wrap(display).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
                        serial++;
                    }
                }
            } catch (EOFException end) { /* Exit status distinguishes normal completion from failure. */ }
            if (!closed && guest.waitFor() != 0) throw new IOException(lastError == null ? "bada game stopped" : lastError);
            done = true;
        } catch (IOException | InterruptedException | RuntimeException e) {
            if (!closed) {
                failure = e.toString();
                Log.e("AbyssBada", "Game stopped", e);
                runOnUiThread(() -> fail(failure));
            }
        } finally {
            if (guest != null && guest.isAlive()) guest.destroyForcibly();
            if (temp != null) BadaRuntime.remove(temp);
        }
    }
    private void readErrors(InputStream errors) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(errors))) {
            for (String line; (line = r.readLine()) != null;) {
                Log.d("AbyssBada", line);
                if (line.contains("Error") || line.contains("error") || line.startsWith("CANNOT LINK")) lastError = line;
            }
        } catch (IOException e) { if (!closed) Log.w("AbyssBada", "Reading player log", e); }
    }
    private synchronized void command(String text) {
        if (commands == null || closed) return;
        try {
            commands.write((text + "\n").getBytes(StandardCharsets.US_ASCII));
            commands.flush();
        } catch (IOException e) { if (!closed) Log.w("AbyssBada", "Player closed its input", e); }
    }
    @Override protected synchronized boolean frame(int[] pixels) {
        if (latest == null) return false;
        latest.get(pixels);
        latest = null;
        return true;
    }
    @Override protected synchronized long presentedFrames() { return serial; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected boolean usesStylus() { return true; }
    @Override protected synchronized void stylus(float x, float y, boolean down) {
        if (!touching && !down) return;
        if (down) { penX = (int)x; penY = (int)y; }
        command((down ? touching ? "move" : "down" : "up") + " " + penX + " " + penY);
        touching = down;
    }
    @Override protected ControllerInput.Sink keys() { return new ControllerInput.Sink() {
        public void press(int key) {
            if (key == javax.microedition.lcdui.Canvas.KEY_FIRE) stylus(width / 2f, height / 2f, true);
        }
        public void repeat(int key) {}
        public void release(int key) {
            if (key == javax.microedition.lcdui.Canvas.KEY_FIRE) stylus(0, 0, false);
        }
    }; }
    @Override protected synchronized void pauseCore(boolean value) {
        paused = value;
        command(value ? "pause" : "resume");
    }
    @Override protected synchronized void stopCore() {
        command("quit");
        closed = true;
        Process guest = process;
        if (guest != null) new Thread(() -> {
            try { if (!guest.waitFor(1, TimeUnit.SECONDS)) guest.destroyForcibly(); }
            catch (InterruptedException e) { guest.destroyForcibly(); Thread.currentThread().interrupt(); }
        }, "bada close").start();
    }
    @Override protected synchronized void setSpeed(int percent) {
        speed = percent;
        command("speed " + percent);
    }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected boolean exited() { return done; }
    @Override protected String error() { return failure; }
}
