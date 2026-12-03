/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.wqx;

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

public final class WqxGameActivity extends HandheldActivity {
    private File saves;
    private boolean saving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id = getIntent().getStringExtra("installed");
            File game = new WqxLibrary().installed(this,id);
            saves = new File(StoragePaths.library(this),"wqx/data/" + id);
            Files.createDirectories(saves.toPath());
            prepareSession(new File(Config.getConfigsDir(),"wqx-" + id));
            File system = WqxLibrary.system(this);
            if (new File(system,"obj_lu.bin").length() != WqxLibrary.ROM_SIZE)
                throw new IOException("Open the Wenquxing library menu and install obj_lu.bin.");
            WqxCore.system(system.getPath());
            if (!WqxCore.start(game.getPath(),saves.getPath())) throw new IOException("NC1020 could not load this package");
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | LinkageError e) { fail(e.toString()); }
    }
    @Override protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action("NC1020 keyboard", android.R.drawable.ic_menu_edit, () -> keyboard(menu));
        menu.action("Save state", android.R.drawable.ic_menu_save, () -> checkpoint(menu,true));
        if (new File(saves,"slot.wqxstate").isFile())
            menu.action("Load state", android.R.drawable.ic_menu_revert, () -> checkpoint(menu,false));
    }

    @Override protected boolean canSaveOnExit() { return true; }
    @Override protected void saveAndExit() { checkpoint(null, true); }

    private void checkpoint(ru.playsoftware.j2meloader.input.GameMenuDialog menu, boolean save) {
        if (saving) return;
        saving = true;
        new Thread(() -> {
            boolean ok = WqxCore.checkpoint(saves.getPath(),save);
            runOnUiThread(() -> {
                saving = false;
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this, ok ? (save ? "State saved" : "State loaded")
                        : "Could not " + (save ? "save" : "load") + " state", android.widget.Toast.LENGTH_SHORT).show();
                if (ok && menu == null) finish();
                else if (ok && menu.isShowing()) menu.dismiss();
            });
        }, "Wenquxing save state").start();
    }
    @Override protected ControllerInput.Sink keys() {
        return new ru.playsoftware.j2meloader.handheld.LibretroKeys() {
            @Override protected void button(int id, boolean down) {
                if (id == 3) WqxCore.key(290, down); // NC1020 Games (F9)
                else WqxCore.button(id, down);
            }
        };
    }

    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {
        ru.playsoftware.j2meloader.handheld.LibretroKeys.defaultMappings(profile);
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        android.view.InputDevice device = event.getDevice();
        if (saves != null && hasWindowFocus() && device != null
                && device.getKeyboardType() == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && !event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)) {
            int ch = keyboardKey(event);
            if (ch > 0) {
                WqxCore.key(ch, event.getAction() != android.view.KeyEvent.ACTION_UP);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private static int keyboardKey(KeyEvent event) {
        int code = event.getKeyCode();
        if (code >= KeyEvent.KEYCODE_F1 && code <= KeyEvent.KEYCODE_F12) return 282 + code - KeyEvent.KEYCODE_F1;
        switch (code) {
            case KeyEvent.KEYCODE_SHIFT_LEFT: return 0;
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return 0;
            case KeyEvent.KEYCODE_ENTER: return 13;
            case KeyEvent.KEYCODE_ESCAPE: return 27;
            case KeyEvent.KEYCODE_DEL: return 8;
            case KeyEvent.KEYCODE_TAB: return 9;
            case KeyEvent.KEYCODE_PAGE_UP: return 0x254;
            case KeyEvent.KEYCODE_PAGE_DOWN: return 0x255;
            default:
                int ch = Character.toLowerCase(event.getUnicodeChar());
                return ch >= 32 && ch <= 126 ? ch : 0;
        }
    }

    private void sendKey(int key, long delay) {
        android.view.View view = getWindow().getDecorView();
        view.postDelayed(() -> { if (hasWindowFocus() && !isDestroyed()) WqxCore.key(key, true); }, delay);
        view.postDelayed(() -> { if (!isDestroyed()) WqxCore.key(key, false); }, delay + 90);
    }

    private void keyboard(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        EditText text = new EditText(this);
        text.setSingleLine();
        panel.addView(text);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("NC1020 keyboard").setView(panel)
                .setPositiveButton("Send", (d, which) -> {
                    menu.dismiss();
                    String value = text.getText().toString().toLowerCase(java.util.Locale.ROOT);
                    for (int i = 0; i < value.length(); i++) sendKey(value.charAt(i), 160L * i + 120);
                }).setNegativeButton(android.R.string.cancel, null).create();
        for (int row = 0; row < 3; row++) {
            LinearLayout group = new LinearLayout(this);
            panel.addView(group);
            for (int col = 0; col < 4; col++) {
                int index = row * 4 + col;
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

    @Override protected void setSpeed(int percent) { WqxCore.speed(percent); }
    @Override protected void pauseCore(boolean paused) { WqxCore.pause(paused); }
    @Override protected void stopCore() { WqxCore.stop(); }
    @Override protected boolean frame(int[] pixels) { return WqxCore.frame(pixels); }
    @Override protected int width() { return 160; }
    @Override protected int height() { return 80; }
    @Override protected boolean exited() { return WqxCore.exited(); }
}
