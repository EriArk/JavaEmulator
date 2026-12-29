// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import io.github.eriark.abyssme.storage.StoragePaths;
import io.github.eriark.abyssme.nokiageos.bridge.BuildConfig;
import java.io.*;
import java.util.Properties;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class GeosActivity extends HandheldActivity {
    private GeosSession session;
    private boolean leaving, paused;
    private final android.os.Handler typing = new android.os.Handler(android.os.Looper.getMainLooper());
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this))
            return;
        FrameLayout loading = new FrameLayout(this);
        ProgressBar spinner = new ProgressBar(this);
        spinner.setContentDescription("Starting Nokia Communicator");
        loading.addView(spinner, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(loading);
        String id = getIntent().getStringExtra("installed");
        try {
            GeosLibrary lib = new GeosLibrary();
            File card = lib.card(this, id);
            Properties meta = lib.metadata(card);
            prepareSession(new File(Config.getConfigsDir(), "nokiageos-" + id));
            File saves = new File(StoragePaths.library(this), "nokiageos/data/" + id);
            new Thread(() -> {
                try {
                    File disk = GeosDisk.open(this, card, saves, meta.getProperty("guestTitle"));
                    runOnUiThread(() -> {
                        if (leaving || isFinishing() || isDestroyed())
                            return;
                        try {
                            session = new GeosSession(this, disk, saves);
                            sessionStarted(meta.getProperty("title"));
                        } catch (IOException e) {
                            fail(e.getMessage());
                        }
                    });
                } catch (IOException e) {
                    runOnUiThread(() -> {
                        if (!leaving && !isDestroyed())
                            fail(e.getMessage());
                    });
                }
            }, "Install Communicator game").start();
        } catch (IOException e) {
            fail(e.getMessage());
        }
    }
    @Override
    public void onDestroy() {
        leaving = true;
        typing.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    protected void configureProfile(ProfileModel p) {
        usePlatformControls("nokiageos");
    }
    protected void pauseCore(boolean p) {
        paused = p;
        if (session != null)
            session.command('P', p ? 1 : 0);
    }
    protected void setSpeed(int percent) {
        if (session != null)
            session.command('S', percent);
    }
    protected void stopCore() {
        if (session != null)
            session.close();
    }
    protected boolean frame(int[] pixels) {
        return session != null && session.frame(pixels);
    }
    @Override
    protected long presentedFrames() {
        if (!BuildConfig.PORTABLE)
            return super.presentedFrames();
        return session == null ? 0 : session.delivered;
    }
    protected int width() {
        return GeosSession.WIDTH;
    }
    protected int height() {
        return GeosSession.HEIGHT;
    }
    protected String error() {
        return session == null ? null : session.error;
    }
    protected boolean artworkReady() {
        return session != null && session.firstGuestFrame != 0
            && android.os.SystemClock.uptimeMillis() - session.firstGuestFrame >= 3000;
    }
    protected boolean exited() {
        return false;
    }
    private void code(int key, boolean down) {
        if (session != null)
            session.command(down ? 'D' : 'U', key);
    }
    private void key(int k, boolean down) {
        int sym;
        switch (k) {
            case KEY_UP:
                sym = 273;
                break;
            case KEY_DOWN:
                sym = 274;
                break;
            case KEY_LEFT:
                sym = 276;
                break;
            case KEY_RIGHT:
                sym = 275;
                break;
            case KEY_FIRE:
                sym = 13;
                break;
            case KEY_CLEAR:
                sym = 8;
                break;
            case KEY_SOFT_LEFT:
                sym = 282;
                break;
            case '2':
                sym = 283;
                break;
            case '3':
                sym = 284;
                break;
            case KEY_SOFT_RIGHT:
                sym = 285;
                break;
            case '*':
            case '#':
                if (down)
                    code(306, true);
                code(k == '*' ? 293 : 283, down);
                if (!down)
                    code(306, false);
                return;
            default:
                sym = k;
        }
        code(sym, down);
    }
    protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int k) {
                key(k, true);
            }
            public void release(int k) {
                key(k, false);
            }
            public void repeat(int k) {}
        };
    }
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        InputDevice device = e.getDevice();
        if (session != null && !paused && device != null
            && device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            && !e.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            int c = e.getUnicodeChar();
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_ENTER)
                c = 13;
            else if (k == KeyEvent.KEYCODE_DEL)
                c = 8;
            else if (k == KeyEvent.KEYCODE_ALT_LEFT)
                c = 308;
            else if (k >= KeyEvent.KEYCODE_F1 && k <= KeyEvent.KEYCODE_F12)
                c = 282 + k - KeyEvent.KEYCODE_F1;
            else if (k == KeyEvent.KEYCODE_SHIFT_LEFT)
                c = 304;
            else if (k == KeyEvent.KEYCODE_CTRL_LEFT)
                c = 306;
            else if (c >= 'A' && c <= 'Z')
                c = Character.toLowerCase(c);
            if (c > 0 && c < 323) {
                code(c, e.getAction() == KeyEvent.ACTION_DOWN);
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }
    protected void more(GameMenuDialog menu) {
        menu.action("Communicator keyboard", android.R.drawable.ic_menu_edit, () -> {
            menu.dismiss();
            EditText text = new EditText(this);
            text.setSingleLine(true);
            new AlertDialog.Builder(this)
                .setTitle("Type on the Communicator")
                .setView(text)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Type",
                    (d, w) -> {
                        String value = text.getText().toString();
                        int delay = 100;
                        for (char ch : value.toCharArray()) {
                            if (ch < 32 || ch > 126)
                                continue;
                            String shifted = "~!@#$%^&*()_+{}|:\"<>?";
                            String plain = "`1234567890-=[]\\;',./";
                            int index = shifted.indexOf(ch);
                            boolean shift = index >= 0 || Character.isUpperCase(ch);
                            int k = index >= 0 ? plain.charAt(index) : Character.toLowerCase(ch);
                            typing.postDelayed(() -> {
                                if (shift)
                                    code(304, true);
                                code(k, true);
                            }, delay);
                            typing.postDelayed(() -> {
                                code(k, false);
                                if (shift)
                                    code(304, false);
                            }, delay + 30);
                            delay += 65;
                        }
                    })
                .show();
        });
    }
}
