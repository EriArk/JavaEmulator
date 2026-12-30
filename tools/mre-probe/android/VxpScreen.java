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

import java.util.zip.CRC32;

import javax.microedition.lcdui.overlay.FpsCounter;

import io.github.eriark.abyssme.mre.MreGameActivity;

/** Passive observer of the normal displayed MRE frames in the private player process. */
public final class VxpScreen implements Application.ActivityLifecycleCallbacks {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] pixels = new int[240 * 320];
    private final long[] stamp = {-1, 0};
    private HandheldScreen screen;
    private FpsCounter fps;
    private boolean reported;
    private int changed;
    private long previous;
    private final byte[] rgb565 = new byte[240 * 320 * 2];
    private final CRC32 crc = new CRC32();

    private void find(View v) {
        if (v instanceof HandheldScreen) screen = (HandheldScreen) v;
        if (v instanceof FpsCounter) fps = (FpsCounter) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) find(group.getChildAt(i));
        }
    }

    // Undo the native RGB565 expansion for comparison with the host checks.
    private long checksum() {
        int n = 0;
        for (int color : pixels) {
            int word = ((color >>> 8) & 0xf800) | ((color >>> 5) & 0x07e0) | ((color >>> 3) & 0x001f);
            rgb565[n++] = (byte) word;
            rgb565[n++] = (byte) (word >>> 8);
        }
        crc.reset();
        crc.update(rgb565);
        return crc.getValue();
    }

    private void sample(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        if (screen == null || fps == null) find(a.findViewById(android.R.id.content));
        if (screen != null && screen.copyPresented(pixels, stamp, stamp[0])) {
            long hash = checksum();
            if (hash != previous || changed == 0) {
                previous = hash;
                ++changed;
                Log.i("VxpScreen", "frame=" + stamp[0] + " changes=" + changed + " crc="
                        + Long.toHexString(hash));
            }
        }
        if (!reported && fps != null && fps.isShown() && fps.getText().toString().matches("[1-9][0-9]* FPS")) {
            reported = true;
            Log.i("VxpScreen", "visible " + fps.getText() + " lines=" + fps.getLineCount()
                    + " x=" + fps.getX() + " y=" + fps.getY()
                    + " size=" + fps.getWidth() + "x" + fps.getHeight());
        }
        main.postDelayed(() -> sample(a), 150);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {
        if (!(a instanceof MreGameActivity)) return;
        screen = null;
        fps = null;
        reported = false;
        changed = 0;
        stamp[0] = -1;
        Log.i("VxpScreen", "begin " + a.getIntent().getStringExtra("title"));
    }
    @Override public void onActivityResumed(Activity a) {
        if (a instanceof MreGameActivity) main.post(() -> sample(a));
    }
    @Override public void onActivityPaused(Activity a) {
        if (a instanceof MreGameActivity) {
            main.removeCallbacksAndMessages(null);
            Log.i("VxpScreen", "pause frame=" + stamp[0] + " changes=" + changed);
        }
    }
    @Override public void onActivityDestroyed(Activity a) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
}
