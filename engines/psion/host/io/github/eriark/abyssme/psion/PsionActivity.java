// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.psion;

import android.app.AlertDialog;
import android.media.*;
import android.os.Bundle;
import android.widget.EditText;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class PsionActivity extends HandheldActivity {
    private Process guest;
    private OutputStream commands;
    private final int[] display = new int[240 * 80];
    private boolean changed;
    private volatile boolean quitting, done;
    private volatile String problem;
    private static final int SPECIAL = 0x01000000;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        if (!ru.playsoftware.j2meloader.BuildConfig.PSION_SIBO) {
            new AlertDialog.Builder(this).setMessage("This Series 3 game requires the SIBO runtime.")
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
            return;
        }
        try {
            String id = getIntent().getStringExtra("installed");
            PsionLibrary library = new PsionLibrary();
            String entry = library.mount(this, id);
            File disk = library.disk(this, id);
            prepareSession(new File(Config.getConfigsDir(), "psion-" + id));
            ProcessBuilder builder = new ProcessBuilder("/system/bin/app_process", "/system/bin",
                    "io.github.eriark.abyssme.psion.PsionGuest", disk.getPath(), entry);
            builder.environment().put("CLASSPATH", getApplicationInfo().sourceDir);
            builder.environment().put("LD_LIBRARY_PATH", getApplicationInfo().nativeLibraryDir);
            builder.directory(getCacheDir());
            builder.redirectError(new File(getCacheDir(), "psion-runtime.log"));
            guest = builder.start();
            commands = guest.getOutputStream();
            new Thread(this::receive, "Series 3 display").start();
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | RuntimeException e) { fail(e.toString()); }
    }
    private void receive() {
        AudioTrack audio = null;
        byte[] frameBytes = new byte[display.length * 4];
        IntBuffer colors = ByteBuffer.wrap(frameBytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(guest.getInputStream()))) {
            while (!quitting) {
                int type = in.readUnsignedByte();
                int size = in.readInt();
                if (size < 0 || size > 16 * 1024 * 1024) throw new IOException("Invalid guest output");
                if (type == 'F' && size == frameBytes.length) {
                    in.readFully(frameBytes);
                    synchronized (display) {
                        colors.position(0);
                        colors.get(display);
                        changed = true;
                    }
                } else if (type == 'A') {
                    byte[] samples = new byte[size];
                    in.readFully(samples);
                    if (audio == null) {
                        int buffer = AudioTrack.getMinBufferSize(8000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
                        audio = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME).build()).setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(8000).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(Math.max(8192,buffer)).build();
                        audio.play();
                    }
                    audio.write(samples,0,size);
                } else if (type == 'X') {
                    byte[] message = new byte[size];
                    in.readFully(message);
                    if (size > 0) problem = new String(message,StandardCharsets.UTF_8);
                    done = true;
                    break;
                } else throw new IOException("Unknown Series 3 frame");
            }
        } catch (IOException | RuntimeException e) {
            if (!quitting) problem = "Series 3 runtime stopped: " + e;
        } finally {
            if (audio != null) audio.release();
        }
    }
    private void send(String command) {
        if (commands == null || quitting || done) return;
        try { commands.write((command + "\n").getBytes(StandardCharsets.US_ASCII)); commands.flush(); }
        catch (IOException e) { if (!quitting) problem = "Series 3 controls disconnected"; }
    }
    private void key(int code, boolean down) {
        int qt;
        switch (code) {
            case KEY_FIRE: qt = SPECIAL + 4; break;
            case KEY_UP: qt = SPECIAL + 0x13; break;
            case KEY_DOWN: qt = SPECIAL + 0x15; break;
            case KEY_LEFT: qt = SPECIAL + 0x12; break;
            case KEY_RIGHT: qt = SPECIAL + 0x14; break;
            case KEY_SOFT_RIGHT: qt = SPECIAL; break;
            case KEY_SOFT_LEFT: qt = SPECIAL + 0x30; break;
            default: qt = code;
        }
        send("K " + qt + (down ? " 1" : " 0"));
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        android.view.InputDevice device = event.getDevice();
        if (commands != null && hasWindowFocus() && device != null &&
                device.getKeyboardType() == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC &&
                !event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)) {
            int c = event.getUnicodeChar();
            if (c >= 32 && c <= 126) {
                key(c,event.getAction() != android.view.KeyEvent.ACTION_UP);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void more(GameMenuDialog menu) {
        menu.action("Psion keyboard", android.R.drawable.ic_menu_edit, () -> {
            EditText text = new EditText(this);
            text.setSingleLine();
            new AlertDialog.Builder(this).setTitle("Type on Series 3").setView(text)
                .setPositiveButton("Send", (d,w) -> {
                    menu.dismiss();
                    String typed = text.getText().toString();
                    getWindow().getDecorView().post(() -> typed.chars().forEach(c -> { key(c,true); key(c,false); }));
                }).setNegativeButton(android.R.string.cancel,null).show();
        });
    }
    @Override protected ControllerInput.Sink keys() { return new ControllerInput.Sink() {
        public void press(int code) { key(code,true); }
        public void release(int code) { key(code,false); }
        public void repeat(int code) { key(code,true); }
    }; }
    @Override protected boolean frame(int[] pixels) {
        synchronized (display) {
            if (!changed) return false;
            System.arraycopy(display,0,pixels,0,pixels.length);
            changed = false;
            return true;
        }
    }
    @Override protected int width() { return 240; }
    @Override protected int height() { return 80; }
    @Override protected void setSpeed(int percent) { send("S " + percent); }
    @Override protected void pauseCore(boolean paused) { send("P " + (paused ? 1 : 0)); }
    @Override protected void stopCore() {
        quitting = true;
        if (guest != null) guest.destroy();
    }
    @Override protected String error() { return problem; }
    @Override protected boolean exited() { return done; }
    @Override protected int artworkWarmupFrames() { return 4; }
}
