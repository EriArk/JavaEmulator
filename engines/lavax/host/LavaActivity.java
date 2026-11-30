/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.lavax;

import android.os.Bundle;
import android.app.AlertDialog;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class LavaActivity extends HandheldActivity {
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new LavaLibrary().installed(this,id);
            saves = new File(StoragePaths.library(this),"lavax/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"lavax-" + id));
            if (!LavaCore.start(game.getPath(),saves.getPath())) throw new IOException("LavaX could not load this package");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("LavaX keyboard", android.R.drawable.ic_menu_edit, () -> keyboard(menu));
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves,"slot.lavstate").isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    @Override protected boolean canSaveOnExit() { return true; }
    @Override protected void saveAndExit() { checkpoint(null, true); }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = LavaCore.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : "Could not " + (save ? "save" : "load") + " state", android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu == null) finish();
                else if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "Lava save state").start();
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int code) { setKey(code, true); }
            public void release(int code) { setKey(code, false); }
            public void repeat(int code) {}
        };
    }
    private void setKey(int code, boolean down) {
        int key;
        switch (code) {
            case -1: key = 273; break;
            case -2: key = 274; break;
            case -3: key = 276; break;
            case -4: key = 275; break;
            case -5: key = 13; break;
            case -6: key = 'b'; break;
            case -7: key = 27; break;
            case '*': key = 280; break;
            case '#': key = 281; break;
            default: key = code;
        }
        LavaCore.key(key, down);
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        android.view.InputDevice device = event.getDevice();
        if (saves != null && hasWindowFocus() && device != null
                && device.getKeyboardType() == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && !event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)) {
            int ch = keyboardKey(event);
            if (ch > 0) {
                LavaCore.key(ch, event.getAction() != android.view.KeyEvent.ACTION_UP);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private static int keyboardKey(KeyEvent event) {
        int code = event.getKeyCode();
        if (code >= KeyEvent.KEYCODE_F1 && code <= KeyEvent.KEYCODE_F6) return 282 + code - KeyEvent.KEYCODE_F1;
        switch (code) {
            case KeyEvent.KEYCODE_SHIFT_LEFT: return 304;
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return 303;
            case KeyEvent.KEYCODE_ENTER: return 13;
            case KeyEvent.KEYCODE_ESCAPE: return 27;
            case KeyEvent.KEYCODE_DEL: return 8;
            case KeyEvent.KEYCODE_TAB: return 9;
            case KeyEvent.KEYCODE_PAGE_UP: return 280;
            case KeyEvent.KEYCODE_PAGE_DOWN: return 281;
            default:
                int ch = Character.toLowerCase(event.getUnicodeChar());
                return ch >= 32 && ch <= 126 ? ch : 0;
        }
    }

    private void sendKey(int key, long delay) {
        android.view.View view = getWindow().getDecorView();
        view.postDelayed(() -> { if (hasWindowFocus() && !isDestroyed()) LavaCore.key(key, true); }, delay);
        view.postDelayed(() -> { if (!isDestroyed()) LavaCore.key(key, false); }, delay + 90);
    }

    private void keyboard(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        EditText text = new EditText(this);
        text.setSingleLine();
        panel.addView(text);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("LavaX keyboard").setView(panel)
                .setPositiveButton("Send", (d, which) -> {
                    menu.dismiss();
                    String value = text.getText().toString().toLowerCase(java.util.Locale.ROOT);
                    for (int i = 0; i < value.length(); i++) sendKey(value.charAt(i), 160L * i + 120);
                }).setNegativeButton(android.R.string.cancel, null).create();
        for (int row = 0; row < 2; row++) {
            LinearLayout group = new LinearLayout(this);
            panel.addView(group);
            for (int col = 0; col < 3; col++) {
                int index = row * 3 + col;
                Button button = new Button(this);
                button.setText("F" + (index + 1));
                group.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
                button.setOnClickListener(v -> {
                    dialog.dismiss();
                    menu.dismiss();
                    sendKey(282 + index, 120);
                });
            }
        }
        dialog.show();
    }

    private int geometry = (160 << 16) | 80;
    @Override protected int framebufferGeometry() { return geometry = LavaCore.geometry(); }
    @Override protected int artworkWarmupFrames() { return 2; }
    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x, float y, boolean down) {
        LavaCore.pointer(Math.round(x * 65534 / Math.max(1, width() - 1)) - 32767,
                Math.round(y * 65534 / Math.max(1, height() - 1)) - 32767, down);
    }
    @Override protected void setSpeed(int percent) { LavaCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { LavaCore.pause(paused); }
    @Override protected void stopCore() { LavaCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return LavaCore.frame(pixels); }
    @Override protected int width() { return geometry >>> 16; }
    @Override protected int height() { return geometry & 65535; }
    @Override protected boolean exited() { return LavaCore.exited(); }
}
