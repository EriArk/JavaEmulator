// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nspire;

import android.os.Bundle;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;
import static ru.playsoftware.j2meloader.input.PlatformControls.*;

public final class NspireActivity extends HandheldActivity {
    private Process process;
    private OutputStream commands;
    private final Object frameLock = new Object();
    private final int[] latest = new int[320 * 240];
    private int generation, delivered;
    private Path system, session;
    private boolean closing;
    private long previewAfter = Long.MAX_VALUE;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new NspireLibrary().installed(this, id);
            prepareSession(new File(Config.getConfigsDir(), "nspire-" + id));
            system = NspireLibrary.system(this).toPath();
            session = new File(StoragePaths.library(this), "nspire/data/" + id).toPath();
            android.widget.ProgressBar loading = new android.widget.ProgressBar(this);
            setContentView(loading);
            new Thread(() -> {
                try {
                    Files.createDirectories(session);
                    provision(system.resolve("boot.rom"), session.resolve("boot.rom"));
                    provision(system.resolve("flash.img"), session.resolve("flash.img"));
                    provision(game.toPath(), session.resolve("game.tns"));
                    if (Files.exists(system.resolve("system.tcc2")))
                        provision(system.resolve("system.tcc2"), session.resolve("system.tcc2"));
                    runOnUiThread(this::start);
                } catch (IOException e) {
                    runOnUiThread(() -> fail("Install a matching boot ROM and NAND flash in the TI-Nspire library. " + e.getMessage()));
                }
            }, "Prepare calculator").start();
        } catch (IOException e) { fail(e.getMessage()); }
    }
    private static void provision(Path source, Path destination) throws IOException {
        if (Files.isRegularFile(destination)) return;
        Path tmp = Files.createTempFile(destination.getParent(), "copy-", ".tmp");
        try {
            Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, destination, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }
    private void start() {
        if (isDestroyed() || isFinishing()) return;
        try {
            File executable = new File(getApplicationInfo().nativeLibraryDir, "libabyssnspire.so");
            process = new ProcessBuilder(executable.getPath()).directory(session.toFile())
                    .redirectError(session.resolve("calculator.log").toFile()).start();
            commands = process.getOutputStream();
            Process child = process;
            new Thread(() -> readDisplay(child), "Calculator LCD").start();
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException e) { fail(e.getMessage()); }
    }
    private void readDisplay(Process child) {
        byte[] rgb = new byte[latest.length * 2];
        try (DataInputStream in = new DataInputStream(child.getInputStream())) {
            while (true) {
                in.readFully(rgb);
                synchronized (frameLock) {
                    for (int i = 0; i < latest.length; i++) {
                        int c = (rgb[2*i] & 255) | ((rgb[2*i+1] & 255) << 8);
                        latest[i] = 0xff000000 | ((c >> 11) * 255 / 31 << 16)
                                | (((c >> 5) & 63) * 255 / 63 << 8) | ((c & 31) * 255 / 31);
                    }
                    generation++;
                }
            }
        } catch (IOException e) {
            runOnUiThread(() -> { if (!closing) fail("Calculator stopped. Check that the boot ROM and flash belong to the same model."); });
        }
    }
    private void send(String line) {
        if (commands == null) return;
        try { commands.write((line + "\n").getBytes(StandardCharsets.US_ASCII)); commands.flush(); }
        catch (IOException e) { if (!closing) fail("Calculator connection closed"); }
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int key) { input(key, true); }
            public void release(int key) { input(key, false); }
            public void repeat(int key) {}
        };
    }
    private int horizontal, vertical;
    @Override protected boolean artworkReady() {
        return android.os.SystemClock.uptimeMillis() >= previewAfter;
    }
    private void input(int key, boolean down) {
        // The first boot can spend a long time on the OS splash and transfer dialog.
        if (down && previewAfter == Long.MAX_VALUE && Files.exists(session.resolve("installed")))
            previewAfter = android.os.SystemClock.uptimeMillis() + 2500;

        if (key == KEY_UP || key == KEY_DOWN || key == KEY_LEFT || key == KEY_RIGHT) {
            int value = key == KEY_UP || key == KEY_LEFT ? -1 : 1;
            if (key == KEY_LEFT || key == KEY_RIGHT) {
                if (down || horizontal == value) horizontal = down ? value : 0;
            } else if (down || vertical == value) vertical = down ? value : 0;
            send("pad " + ((horizontal + 1) * .5f) + " " + ((vertical + 1) * .5f)
                    + (horizontal == 0 && vertical == 0 ? " 0" : " 2"));
            return;
        }
        int matrix;
        switch (key) {
            case KEY_FIRE: matrix = 1; break;
            case APP1: matrix = 73; break;
            case APP2: matrix = 75; break;
            case APP3: matrix = 9; break;
            case APP4: matrix = 71; break;
            case F1: matrix = 69; break;
            case F2: matrix = 86; break;
            case DELETE: matrix = 64; break;
            case 32: matrix = 4; break;
            default:
                if (key < '0' || key > '9') return;
                matrix = DIGITS[key - '0'];
        }
        send("key " + matrix + (down ? " 1" : " 0"));
    }
    private static final int[] LETTERS = {50,49,48,46,45,44,39,38,37,35,34,33,28,27,26,24,23,22,17,16,15,13,12,11,6,5};
    private static int character(int c) {
        if (c >= 'a' && c <= 'z') return LETTERS[c-'a'];
        if (c >= '0' && c <= '9') return DIGITS[c-'0'];
        return c == ' ' ? 4 : -1;
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        android.view.InputDevice device = event.getDevice();
        if (commands != null && hasWindowFocus() && device != null
                && device.getKeyboardType() == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && !event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)) {
            int code = character(Character.toLowerCase(event.getUnicodeChar()));
            if (code >= 0) {
                if (event.getRepeatCount() == 0) send("key " + code + (event.getAction() == android.view.KeyEvent.ACTION_UP ? " 0" : " 1"));
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    private static final int[] DIGITS = {7,18,70,14,29,61,25,40,72,36};
    @Override protected void more(GameMenuDialog menu) {
        menu.action("Calculator keyboard", android.R.drawable.ic_menu_edit, () -> {
            android.widget.EditText input = new android.widget.EditText(this);
            input.setSingleLine();
            input.setHint("Letters and digits");
            new android.app.AlertDialog.Builder(this).setTitle("Calculator keyboard").setView(input)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("Send", (dialog, button) -> {
                        menu.dismiss();
                        android.view.View view = getWindow().getDecorView();
                        String text = input.getText().toString().toLowerCase(java.util.Locale.ROOT);
                        long delay = 150;
                        for (char c : text.toCharArray()) {
                            int code = character(c);
                            if (code < 0) continue;
                            view.postDelayed(() -> send("key " + code + " 1"), delay);
                            view.postDelayed(() -> send("key " + code + " 0"), delay + 100);
                            delay += 165;
                        }
                    }).show();
        });
        menu.action("Send game to My Documents", android.R.drawable.ic_menu_upload, () -> {
            Runnable transfer = () -> {
                menu.dismiss();
                send("resend");
                android.widget.Toast.makeText(this, "Choose Open on the calculator when the document arrives", android.widget.Toast.LENGTH_LONG).show();
            };
            if (Files.exists(session.resolve("installed")))
                new android.app.AlertDialog.Builder(this).setMessage("Replace Game.tns on this calculator with the originally imported game?")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Replace", (d, which) -> transfer.run()).show();
            else transfer.run();
        });
        if (Files.isRegularFile(session.resolve("system.tcc2")))
            menu.action("Install OS on calculator", android.R.drawable.ic_menu_upload, () -> { menu.dismiss(); send("os"); });
        menu.action("Save calculator state", android.R.drawable.ic_menu_save, () -> { send("save"); menu.dismiss(); });
    }
    @Override protected void setSpeed(int percent) { send("speed " + percent); }
    @Override protected void pauseCore(boolean paused) { send(paused ? "pause" : "resume"); }
    @Override protected void stopCore() {
        closing = true;
        send("quit");
        if (commands != null) try { commands.close(); } catch (IOException ignored) {}
    }
    @Override protected boolean frame(int[] pixels) {
        synchronized (frameLock) {
            if (generation == delivered) return false;
            System.arraycopy(latest, 0, pixels, 0, latest.length);
            delivered = generation;
            return true;
        }
    }
    @Override protected int width() { return 320; }
    @Override protected int height() { return 240; }
    @Override protected boolean exited() { return process != null && !process.isAlive(); }
}
