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

/** Test-only observer. Sample already presented ARGB frames without polling the guest core. */
public final class CardScreen implements Application.ActivityLifecycleCallbacks {
    private static final String TAG = "CardScreen";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Class<? extends HandheldActivity> player;
    private final CRC32 crc = new CRC32();
    private final long[] stamp = {-1, 0};
    private HandheldScreen screen;
    private FpsCounter fps;
    private int[] pixels;
    private byte[] bytes;
    private long previous;
    private boolean reported;

    public CardScreen(Class<? extends HandheldActivity> player) {
        this.player = player;
    }

    private void find(View v) {
        if (v instanceof HandheldScreen) screen = (HandheldScreen) v;
        if (v instanceof FpsCounter) fps = (FpsCounter) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) find(group.getChildAt(i));
        }
    }

    private long checksum() {
        int n = 0;
        for (int pixel : pixels) {
            bytes[n++] = (byte) pixel;
            bytes[n++] = (byte) (pixel >>> 8);
            bytes[n++] = (byte) (pixel >>> 16);
            bytes[n++] = (byte) (pixel >>> 24);
        }
        crc.reset();
        crc.update(bytes);
        return crc.getValue();
    }

    private void sample(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        if (screen == null || fps == null) find(a.findViewById(android.R.id.content));
        if (screen != null) {
            int count = screen.width() * screen.height();
            if (count > 0 && (pixels == null || pixels.length != count)) {
                pixels = new int[count];
                bytes = new byte[count * 4];
                stamp[0] = previous = -1;
                Log.i(TAG, "size=" + screen.width() + "x" + screen.height());
            }
            if (count > 0 && screen.copyPresented(pixels, stamp, stamp[0])) {
                long hash = checksum();
                if (previous != hash) {
                    previous = hash;
                    Log.i(TAG, "frame=" + stamp[0] + " argb=" + Long.toHexString(hash));
                }
            }
        }
        if (!reported && fps != null && fps.isShown()
                && fps.getText().toString().matches("[1-9][0-9]*\\s+FPS")) {
            reported = true;
            Log.i(TAG, "visible " + fps.getText().toString().replace('\n', ' ') + " lines="
                    + fps.getLineCount() + " size=" + fps.getWidth() + "x" + fps.getHeight());
        }
        ui.postDelayed(() -> sample(a), 100);
    }

    @Override public void onActivityResumed(Activity a) {
        if (!player.isInstance(a)) return;
        Log.i(TAG, "resume " + a.getIntent().getStringExtra("title"));
        reported = false;
        ui.post(() -> sample(a));
    }

    @Override public void onActivityPaused(Activity a) {
        if (!player.isInstance(a)) return;
        ui.removeCallbacksAndMessages(null);
        Log.i(TAG, "pause frame=" + stamp[0] + " argb=" + Long.toHexString(previous));
        screen = null;
        fps = null;
        pixels = null;
        bytes = null;
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
}
