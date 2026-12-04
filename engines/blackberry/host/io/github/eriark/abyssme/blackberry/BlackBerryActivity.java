// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.blackberry;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.widget.EditText;
import android.app.AlertDialog;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.*;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class BlackBerryActivity extends HandheldActivity implements SensorEventListener {
    private final ArrayDeque<Integer> events = new ArrayDeque<>();
    private final Set<Player> players = new HashSet<>(), suspended = new HashSet<>();
    private File directory;
    private int width, height, speed = 100;
    private long serial, displayed;
    private byte[] latest;
    private boolean paused = true, closed, touching;
    private int lastX, lastY;
    private SensorManager sensors;
    private Sensor accelerometer;
    private int accelerometerUsers;
    private boolean listening;
    private final int[] acceleration = {0, 0, 1000};

    private volatile boolean done;
    private volatile String failure;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        sensors = getSystemService(SensorManager.class);
        accelerometer = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        try {
            String id = getIntent().getStringExtra("installed");
            directory = new BlackBerryLibrary().directory(this, id);
            Properties info = BlackBerryLibrary.details(directory);
            width = Integer.parseInt(info.getProperty("width"));
            height = Integer.parseInt(info.getProperty("height"));
            File data = new File(StoragePaths.library(this), "blackberry/data/" + id);
            Files.createDirectories(data.toPath());
            prepareSession(new File(Config.getConfigsDir(), "blackberry-" + id));
            sessionStarted(getIntent().getStringExtra("title"));
            new Thread(() -> {
                try {
                    BlackBerryLibrary.runtime(this).callAttr("play", new File(directory, "game.cod").toString(),
                            new File(data, "records.sqlite").toString(), width, height, this);
                    done = true;
                } catch (RuntimeException e) {
                    Log.e("BlackBerry", "Guest stopped", e);
                    failure = e.getMessage();
                } finally { closePlayers(); }
            }, "BlackBerry game").start();
        } catch (RuntimeException | IOException e) { fail(e.toString()); }
    }

    public synchronized void useAccelerometer(boolean open) {
        accelerometerUsers = Math.max(0, accelerometerUsers + (open ? 1 : -1));
        updateAccelerometer();
    }

    private void updateAccelerometer() {
        boolean needed = accelerometerUsers > 0 && !paused && !closed && accelerometer != null;
        if (needed == listening) return;
        if (needed) {
            listening = sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        } else {
            sensors.unregisterListener(this);
            listening = false;
        }
    }

    @Override public synchronized void onSensorChanged(SensorEvent event) {
        for (int i = 0; i < 3; i++) {
            acceleration[i] = Math.round(event.values[i] * 1000 / SensorManager.GRAVITY_EARTH);
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
    public synchronized int[] accelerationSample() { return acceleration.clone(); }

    public synchronized void present(byte[] pixels) {
        if (closed || paused) return;
        latest = pixels;
        serial++;
    }

    @Override protected synchronized boolean frame(int[] pixels) {
        if (latest == null || displayed == serial) return false;
        ByteBuffer.wrap(latest).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels);
        for (int i = 0; i < pixels.length; i++) pixels[i] |= 0xff000000;
        displayed = serial;
        return true;
    }
    @Override protected synchronized long presentedFrames() { return serial; }

    public synchronized boolean waitForGame(int millis) throws InterruptedException {
        long end = SystemClock.elapsedRealtime() + Math.max(0L, (long)millis * 100 / speed);
        while (!closed) {
            if (paused) wait();
            else {
                long left = end - SystemClock.elapsedRealtime();
                if (left <= 0) break;
                wait(left);
            }
        }
        return !closed;
    }

    private synchronized void input(int key, int state) {
        if (!closed) enqueue(state, key, 0);
    }
    private void enqueue(int kind, int x, int y) {
        events.add(kind);
        events.add(x);
        events.add(y);
    }
    @Override protected boolean usesStylus() { return true; }
    @Override protected synchronized void stylus(float x, float y, boolean down) {
        if (closed || (!touching && !down)) return;
        if (down) { lastX = (int)x; lastY = (int)y; }
        enqueue(down ? (touching ? 4 : 3) : 5, lastX, lastY);
        touching = down;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        InputDevice device = event.getDevice();
        if (!paused && device != null && device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && !event.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            int key = event.getUnicodeChar();
            if (key >= 32 && key <= 126) {
                input(key, event.getAction() == KeyEvent.ACTION_UP ? 0 : event.getRepeatCount() == 0 ? 1 : 2);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void more(GameMenuDialog menu) {
        menu.action("BlackBerry keyboard", android.R.drawable.ic_menu_edit, () -> {
            EditText text = new EditText(this);
            text.setSingleLine();
            new AlertDialog.Builder(this).setTitle("BlackBerry keyboard").setView(text)
                    .setPositiveButton("Send", (dialog, which) -> {
                        menu.dismiss();
                        text.getText().toString().chars().forEach(key -> { input(key, 1); input(key, 0); });
                    }).setNegativeButton(android.R.string.cancel, null).show();
        });
    }

    public synchronized int[] takeEvents() {
        int[] batch = new int[events.size()];
        Set<Integer> changed = new HashSet<>();
        int used = 0;
        Iterator<Integer> cursor = events.iterator();
        while (cursor.hasNext()) {
            int kind = cursor.next(), x = cursor.next(), y = cursor.next();
            // A short Android tap can arrive entirely between two game updates.
            // Give the guest one update with that key held before releasing it.
            if (kind < 3 && !changed.add(x)) break;
            batch[used++] = kind;
            batch[used++] = x;
            batch[used++] = y;
        }
        for (int i=0; i<used; i++) events.remove();
        return used == batch.length ? batch : Arrays.copyOf(batch, used);
    }

    public void icon(byte[] bytes) throws IOException {
        File icon = new File(directory, "icon.png");
        if (icon.isFile()) return;
        android.util.AtomicFile file = new android.util.AtomicFile(icon);
        FileOutputStream out = file.startWrite();
        try {
            out.write(bytes);
            file.finishWrite(out);
        } catch (IOException e) { file.failWrite(out); throw e; }
    }

    public synchronized Player createAudio(byte[] bytes, String type) throws IOException {
        Player player = Manager.createPlayer(new ByteArrayInputStream(bytes), type);
        players.add(player);
        return player;
    }
    public synchronized void disposeAudio(Player player) {
        players.remove(player);
        suspended.remove(player);
        player.close();
    }
    private synchronized void closePlayers() {
        for (Player p : players) p.close();
        players.clear();
        suspended.clear();
    }

    @Override protected ControllerInput.Sink keys() { return new ControllerInput.Sink() {
        public void press(int key) { input(key, 1); }
        public void repeat(int key) { input(key, 2); }
        public void release(int key) { input(key, 0); }
    }; }
    @Override protected synchronized void pauseCore(boolean pause) {
        if (paused == pause) return;
        paused = pause;
        updateAccelerometer();
        try {
            if (pause) {
                for (Player p : players) if (p.getState() == Player.STARTED) { p.stop(); suspended.add(p); }
            } else {
                for (Player p : suspended) p.start();
                suspended.clear();
            }
        } catch (Exception e) { Log.w("BlackBerry", "Audio pause or resume failed", e); }
        notifyAll();
    }
    @Override protected synchronized void stopCore() { closed = true; updateAccelerometer(); notifyAll(); }
    @Override protected synchronized void setSpeed(int percent) { speed = Math.max(1, percent); }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected boolean exited() { return done; }
    @Override protected String error() { return failure; }
}
