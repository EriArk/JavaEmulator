// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import java.util.Arrays;
import javax.microedition.lcdui.overlay.FpsCounter;
import io.github.eriark.abyssme.espboy.EspboyActivity;

/** Test process only. Read the same LCD samples and FPS label as the app. */
public final class FormulaScreen implements Application.ActivityLifecycleCallbacks {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] pixels = new int[128 * 128];
    private final long[] stamp = {-1, 0};
    private HandheldScreen screen;
    private FpsCounter fps;
    private String high, current;
    private int changes, previous;
    private int lastWidth, lastHeight;

    private void find(View v) {
        if (v instanceof HandheldScreen) screen = (HandheldScreen)v;
        if (v instanceof FpsCounter) fps = (FpsCounter)v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup)v;
            for (int i = 0; i < g.getChildCount(); ++i) find(g.getChildAt(i));
        }
    }

    // One bit for each black pixel in the guest's two right-aligned LCD fields.
    private String digits(int start) {
        StringBuilder bits = new StringBuilder(80);
        boolean zero = true, ink = false;
        for (int y = 0; y < 8; ++y) {
            int mask = 0;
            for (int x = 0; x < 40; ++x) {
                boolean dark = (pixels[y * 128 + start + x] & 0xe0e0e0) == 0;
                ink |= dark;
                zero &= dark == (x >= 34 && x <= 38 && (y == 0 || y == 7 || x == 34 || x == 38));
                mask = mask * 2 + (dark ? 1 : 0);
                if ((x & 3) == 3) {
                    bits.append(Character.forDigit(mask, 16));
                    mask = 0;
                }
            }
        }
        return !ink ? "empty" : zero ? "zero" : bits.toString();
    }

    private void sample(Activity a) {
        if (a.isDestroyed() || a.isFinishing()) return;
        if (screen == null || fps == null) find(a.findViewById(android.R.id.content));
        if (screen != null && screen.copyPresented(pixels, stamp, stamp[0])) {
            int hash = Arrays.hashCode(pixels);
            if (hash != previous) {
                previous = hash;
                changes++;
            }
            String left = digits(16), right = digits(72);
            if (!left.equals(high) || !right.equals(current)) {
                high = left;
                current = right;
                Log.i("FormulaScreen", "frame=" + stamp[0] + " changes=" + changes
                        + " best=" + left + " score=" + right);
            }
        }
        if (screen != null && (screen.getWidth() != lastWidth || screen.getHeight() != lastHeight)
                && fps != null && fps.isShown() && fps.getText().toString().matches("[1-9][0-9]* FPS")) {
            lastWidth = screen.getWidth();
            lastHeight = screen.getHeight();
            Log.i("FormulaScreen", "visible " + fps.getText());
            Log.i("FormulaScreen", lastWidth + "x" + lastHeight + " label at " + fps.getX()
                    + "," + fps.getY() + " size " + fps.getWidth() + "x" + fps.getHeight());
        }
        main.postDelayed(() -> sample(a), 160);
    }

    @Override public void onActivityResumed(Activity a) {
        if (a instanceof EspboyActivity) main.post(() -> sample(a));
    }
    @Override public void onActivityPaused(Activity a) {
        if (a instanceof EspboyActivity) {
            main.removeCallbacksAndMessages(null);
            Log.i("FormulaScreen", "paused at " + stamp[0] + " with " + changes + " changed samples");
        }
    }
    @Override public void onActivityDestroyed(Activity a) {
        if (a instanceof EspboyActivity) {
            screen = null;
            fps = null;
            stamp[0] = -1;
            high = current = null;
            changes = previous = 0;
            lastWidth = lastHeight = 0;
        }
    }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
}
