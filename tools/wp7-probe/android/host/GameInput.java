// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import static io.github.eriark.abyssme.wp7.CardProbe.*;
import static android.view.KeyEvent.KEYCODE_BUTTON_X;
import static android.view.KeyEvent.KEYCODE_BUTTON_Y;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.microedition.lcdui.overlay.FpsCounter;
import io.github.eriark.abyssme.wp7.runtime.Player;

/** Register in the test application in :wp7 only. No hooks in the game, interpreter or Player. */
public final class GameInput implements Application.ActivityLifecycleCallbacks {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Bitmap image = Bitmap.createBitmap(800, 480, Bitmap.Config.ARGB_8888);
    private Activity game;
    private SurfaceView surface;
    private FpsCounter fps;
    private String phase;
    private long deadline;

    @Override public void onActivityResumed(Activity activity) {
        if (!(activity instanceof Player) || game != null) return;
        game = activity;
        try {
            phase = new String(Files.readAllBytes(new File(activity.getFilesDir(), "phase").toPath()),
                    StandardCharsets.US_ASCII);
        } catch (Exception e) { throw new AssertionError(e); }
        require((phase.equals("pong") ? PONG : SIGNAL).equals(game.getIntent().getStringExtra("installed")),
                "wrong game launched");
        deadline = SystemClock.uptimeMillis() + 30000;
        waitFor(4, this::begin);
    }

    private static long frames() { return Long.getLong("abyssme.wp7.frames", 0L); }

    private void waitFor(long target, Runnable next) {
        require(SystemClock.uptimeMillis() < deadline, "timeout at " + frames() + " waiting for " + target);
        if (game.hasWindowFocus() && frames() >= target) next.run();
        else main.postDelayed(() -> waitFor(target, next), 25);
    }

    private void locate(View view) {
        if (view instanceof SurfaceView) surface = (SurfaceView) view;
        if (view instanceof FpsCounter) fps = (FpsCounter) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) locate(group.getChildAt(i));
        }
    }

    private void begin() {
        locate(game.findViewById(android.R.id.content));
        require(surface != null && fps != null, "Player or controls missing");
        Log.i(TAG, phase + " process=" + Application.getProcessName() +
                " surface=" + surface.getWidth() + "x" + surface.getHeight());
        if (phase.equals("open")) {
            passed();
        } else if (phase.equals("pad")) {
            key(KeyEvent.KEYCODE_DPAD_UP, true);
            waitFor(frames() + 3, () -> copy(() -> {
                boat(200, "unmapped cardinal");
                key(KeyEvent.KEYCODE_DPAD_RIGHT, true);
                waitFor(frames() + 3, () -> copy(() -> {
                    boat(400, "diagonal");
                    key(KeyEvent.KEYCODE_DPAD_RIGHT, false);
                    key(KeyEvent.KEYCODE_DPAD_UP, false);
                    tap(630, 396);
                    waitFor(frames() + 4, () -> copy(() -> {
                        boat(630, "touch after diagonal release");
                        stick(1);
                        waitFor(frames() + 3, () -> copy(() -> {
                            boat(400, "un-zoned stick");
                            stick(0);
                            passed();
                        }));
                    }));
                }));
            }));
        } else if (phase.equals("pong")) {
            copy(() -> {
                require(!color(650, 250, 0xffac44), "paddle before selection");
                long before = frames();
                tap(590, 270);
                tap(590, 270);
                Log.i(TAG, "pair posted frames " + before + " to " + frames());
                waitFor(before + 6, () -> copy(() -> {
                    require(color(650, 250, 0xffac44), "menu did not start PongTwo");
                    passed();
                }));
            });
        } else if (phase.equals("zones")) {
            require(!fps.isShown(), "unexpected initial Show FPS");
            key(KEYCODE_BUTTON_X, true);
            waitFor(frames() + 42, () -> copy(() -> {
                require(score() == 0 && color(480, 396, 0x6aebd8) && !color(400, 396, 0x6aebd8),
                        "single controller contact");
                key(KEYCODE_BUTTON_Y, true);
                waitFor(frames() + 4, () -> copy(() -> {
                    require(color(400, 396, 0x6aebd8) && color(565, 396, 0x6aebd8), "missing second contact");
                    catchNext(1);
                }));
            }));
        } else {
            require(phase.equals("restore"), "unexpected phase");
            waitFor(frames() + 40, () -> copy(() -> {
                require(score() == 6, "cold score");
                require(fps.isShown() && fps.getText().toString().matches("[1-9][0-9]* FPS"),
                        "missing overlay " + fps.getText());
                Log.i(TAG, "restored " + fps.getText());
                passed();
            }));
        }
    }

    private void boat(int x, String step) {
        require(color(x, 396, 0x6aebd8) && !color(x - 60, 396, 0x6aebd8)
                && !color(x + 60, 396, 0x6aebd8), step);
        Log.i(TAG, step + " boat=" + x);
    }

    private void stick(float x) {
        long now = SystemClock.uptimeMillis();
        MotionEvent move = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, x, 0, 0);
        move.setSource(InputDevice.SOURCE_JOYSTICK);
        try { require(game.getWindow().getCallback().dispatchGenericMotionEvent(move), "unhandled stick"); }
        finally { move.recycle(); }
    }

    private void catchNext(int expected) {
        waitFor(frames() + 3, () -> copy(() -> {
            int actual = score();
            if (actual == expected - 1) {
                catchNext(expected);
                return;
            }
            require(actual == expected, "score " + actual + " instead of " + expected);
            Log.i(TAG, "score=" + actual + " frame=" + frames());
            if (expected == 1) {
                key(KEYCODE_BUTTON_Y, false);
                key(KEYCODE_BUTTON_X, false);
            }
            if (expected == 6) passed();
            else {
                tap(new int[]{400, 160, 640, 280, 520, 400}[expected], 396);
                catchNext(expected + 1);
            }
        }));
    }

    private void copy(Runnable next) {
        PixelCopy.request(surface, image, result -> {
            require(result == PixelCopy.SUCCESS, "PixelCopy " + result);
            next.run();
        }, main);
    }

    private boolean color(int x, int y, int rgb) {
        int value = image.getPixel(x, y);
        for (int s = 0; s <= 16; s += 8)
            if (Math.abs((value >> s & 255) - (rgb >> s & 255)) > 8) return false;
        return true;
    }

    private int score() {
        int result = 0;
        for (int i = 0; i < 6; i++) {
            int x = 488 + 38 * i;
            if (color(x, 40, 0xffd560)) {
                require(result == i, "gap in score");
                result++;
            } else require(color(x, 40, 0x133d59), "score background");
        }
        return result;
    }

    private void key(int code, boolean down) {
        long now = SystemClock.uptimeMillis();
        KeyEvent event = new KeyEvent(now, now, down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                code, 0, 0, 44, 0, 0, InputDevice.SOURCE_GAMEPAD);
        require(game.getWindow().getCallback().dispatchKeyEvent(event), "unhandled key " + code);
    }

    private void tap(int x, int y) {
        int[] origin = new int[2];
        surface.getLocationInWindow(origin);
        long now = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(now, now, action, origin[0] + x * surface.getWidth() / 800f,
                    origin[1] + y * surface.getHeight() / 480f, 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            try { require(game.dispatchTouchEvent(event), "unhandled touch"); }
            finally { event.recycle(); }
        }
    }

    private void passed() { Log.i(TAG, "PASS " + phase + " frames=" + frames()); }

    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) { main.removeCallbacksAndMessages(null); }
}
