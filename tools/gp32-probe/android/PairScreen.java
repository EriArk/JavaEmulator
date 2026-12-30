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

import io.github.eriark.abyssme.gp32.Gp32GameActivity;

/** Passive observer of the normal displayed GP32 frames in the private player process. */
public final class PairScreen implements Application.ActivityLifecycleCallbacks {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] pixels = new int[320 * 240];
    private final long[] stamp = {-1, 0};
    private HandheldScreen screen;
    private FpsCounter fps;
    private boolean diagnostic, reported;
    private int changed, previous;

    private void find(View v) {
        if (v instanceof HandheldScreen) screen = (HandheldScreen) v;
        if (v instanceof FpsCounter) fps = (FpsCounter) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) find(group.getChildAt(i));
        }
    }

    private String readDiagnostic() {
        int x = 320, y = 240, count = 0, buttons = 0;
        for (int i = 0; i < 218 * 320; ++i) {
            if ((pixels[i] & 0xffffff) != 0xf8f8f8) continue;
            x = Math.min(x, i % 320);
            y = Math.min(y, i / 320);
            count++;
        }
        for (int i = 0; i < 10; ++i)
            if ((pixels[224 * 320 + 24 + 30 * i] & 0xffffff) == 0xf8f800) buttons |= 1 << i;
        return " white=" + count + " box=" + x + "," + y + " buttons=" + buttons;
    }

    private void sample(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        if (screen == null || fps == null) find(a.findViewById(android.R.id.content));
        if (screen != null && screen.copyPresented(pixels, stamp, stamp[0])) {
            int hash = Arrays.hashCode(pixels);
            if (hash != previous || changed == 0) {
                previous = hash;
                ++changed;
                if (diagnostic || changed <= 2 || changed % 8 == 0)
                    Log.i("PairScreen", "frame=" + stamp[0] + " changes=" + changed + " hash="
                            + Integer.toHexString(hash) + (diagnostic ? readDiagnostic() : ""));
            }
        }
        if (!reported && fps != null && fps.isShown() && fps.getText().toString().matches("[1-9][0-9]* FPS")) {
            reported = true;
            Log.i("PairScreen", "visible " + fps.getText());
        }
        main.postDelayed(() -> sample(a), 150);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {
        if (!(a instanceof Gp32GameActivity)) return;
        screen = null;
        fps = null;
        reported = false;
        changed = 0;
        stamp[0] = -1;
        diagnostic = "GPem test".equals(a.getIntent().getStringExtra("title"));
        Log.i("PairScreen", diagnostic ? "begin diagnostic" : "begin homebrew");
    }
    @Override public void onActivityResumed(Activity a) {
        if (a instanceof Gp32GameActivity) main.post(() -> sample(a));
    }
    @Override public void onActivityPaused(Activity a) {
        if (a instanceof Gp32GameActivity) {
            main.removeCallbacksAndMessages(null);
            Log.i("PairScreen", "pause frame=" + stamp[0] + " changes=" + changed);
        }
    }
    @Override public void onActivityDestroyed(Activity a) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
}
