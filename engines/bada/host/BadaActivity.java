// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import android.app.AlertDialog;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.widget.EditText;
import io.github.eriark.abyssme.bada.bridge.BuildConfig;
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
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public class BadaActivity extends HandheldActivity {
    private int width, height, penX, penY;
    private boolean touching, paused = true;
    private volatile boolean closed, done;
    private volatile String failure;
    private OspPlayer osp;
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
            if (OspArchive.nativeGame(p)) {
                if (!BuildConfig.HAS_OSP) throw new IOException("This game needs the native bada OSP player.");
                if (!(this instanceof OspActivity)) throw new IOException("Reopen the native game from the library.");
                osp = new OspPlayer();
            } else if (!BuildConfig.HAS_MARMALADE) {
                throw new IOException("This game needs the bada Marmalade player.");
            }
            width = Integer.parseInt(p.getProperty("width", "480"));
            height = Integer.parseInt(p.getProperty("height", "800"));
            if (osp != null) { width = OspArchive.WIDTH; height = OspArchive.HEIGHT; }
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
            if (osp != null) {
                temp = BadaRuntime.newSession(this, true);
                File program = OspArchive.stage(game, temp);
                osp.play(program, new File(temp, "Res"), saves);
                done = true;
                return;
            }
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
        } catch (IOException | InterruptedException | RuntimeException | LinkageError e) {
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
        if (osp != null) return osp.read(pixels);
        if (latest == null) return false;
        latest.get(pixels);
        latest = null;
        return true;
    }
    @Override protected synchronized long presentedFrames() { return osp == null ? serial : osp.presented(); }
    @Override protected void more(GameMenuDialog menu) {
        if (osp == null || !osp.canType()) return;
        menu.action("Type text", android.R.drawable.ic_menu_edit, () -> {
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setHint("English letters and numbers");
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
            new AlertDialog.Builder(this).setTitle("Type in game").setView(input)
                    .setPositiveButton("Send", (dialog, which) -> {
                        osp.text(input.getText().toString());
                        menu.dismiss();
                    })
                    .setNegativeButton(android.R.string.cancel, null).show();
        });
    }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected boolean multiTouch() { return osp != null; }
    @Override protected boolean usesStylus() { return osp == null; }
    @Override protected void guestTouch(int id, int action, float x, float y) {
        if (osp == null) return;
        // HandheldScreen normalizes pointer edges and sends one UP per cancelled finger.
        int type;
        switch (action) {
            case MotionEvent.ACTION_DOWN: type = OspPlayer.DOWN; break;
            case MotionEvent.ACTION_MOVE: type = OspPlayer.MOVE; break;
            case MotionEvent.ACTION_UP: type = OspPlayer.UP; break;
            default: return;
        }
        osp.finger(id, type, (int)x, (int)y);
    }
    @Override protected synchronized void stylus(float x, float y, boolean down) {
        if (!touching && !down) return;
        if (down) { penX = (int)x; penY = (int)y; }
        // Only the mapped Touch key uses this pen in OSP. Its lift has no coordinates.
        if (osp != null) osp.touch(down, touching, penX, penY);
        else command((down ? touching ? "move" : "down" : "up") + " " + penX + " " + penY);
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
        if (osp != null) {
            if (value) touching = false;
            osp.pause(value);
        }
        command(value ? "pause" : "resume");
    }
    @Override protected synchronized void stopCore() {
        if (osp != null) osp.close();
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
        if (osp != null) osp.speed(percent);
        command("speed " + percent);
    }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected boolean exited() { return done; }
    @Override protected String error() { return failure; }
}
