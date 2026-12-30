// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import io.github.eriark.abyssme.thumby.DonutCard;
import io.github.eriark.abyssme.thumby.ThumbyGameActivity;
import java.io.DataInputStream;
import java.io.IOException;
import javax.microedition.lcdui.overlay.FpsCounter;

/** Read the displayed 5x7 glyph and wait for the game's own two flash writes. */
public final class DonutScreen implements Application.ActivityLifecycleCallbacks {
    private static final String TAG = "DonutScreen";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] frame = new int[72 * 40];
    private final long[] stamp = {-1, 0};
    private final byte[] font = new byte[130];
    private HandheldScreen screen;
    private FpsCounter fps;
    private int count = -1;
    private long nextCheck;
    private boolean haveSave;
    private int lastWidth, lastHeight;

    private void find(View v) {
        if (v instanceof HandheldScreen) screen = (HandheldScreen) v;
        if (v instanceof FpsCounter) fps = (FpsCounter) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) find(group.getChildAt(i));
        }
    }

    private int digit() {
        for (int d = 0; d <= 9; ++d) {
            boolean match = true;
            for (int x = 0; x < 5 && match; ++x) {
                int glyph = 0;
                for (int y = 0; y < 7; ++y)
                    if ((frame[72 * y + 28 + x] & 0x800000) != 0) glyph |= 1 << y;
                match = glyph == (font[80 + 5 * d + x] & 127);
            }
            if (match) return d;
        }
        return -1;
    }

    private void sample(Activity a) {
        if (a.isDestroyed() || a.isFinishing()) return;
        if (screen == null || fps == null) find(a.findViewById(android.R.id.content));
        if (screen != null && screen.copyPresented(frame, stamp, stamp[0])) {
            int shown = digit();
            if (shown != count && shown >= 0) {
                count = shown;
                Log.i(TAG, "frame=" + stamp[0] + " count=" + count);
            }
        }
        if (screen != null && (screen.getWidth() != lastWidth || screen.getHeight() != lastHeight)
                && fps != null && fps.isShown() && fps.getText().toString().matches("[1-9][0-9]* FPS")) {
            lastWidth = screen.getWidth();
            lastHeight = screen.getHeight();
            Log.i(TAG, "visible " + fps.getText());
            Log.i(TAG, lastWidth + "x" + lastHeight + " label at " + fps.getX()
                    + "," + fps.getY() + " size " + fps.getWidth() + "x" + fps.getHeight());
        }
        long now = SystemClock.elapsedRealtime();
        if (count == 1 && !haveSave && now >= nextCheck) {
            nextCheck = now + 1500;
            try {
                haveSave = DonutCard.saved(a, a.getIntent().getStringExtra("installed"));
                if (haveSave) Log.i(TAG, "flash contains 1 and backup at frame=" + stamp[0]);
            } catch (IOException e) {
                Log.d(TAG, "Flash changing", e);
            }
        }
        main.postDelayed(() -> sample(a), 180);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {
        if (!(a instanceof ThumbyGameActivity)) return;
        try (DataInputStream in = new DataInputStream(a.getAssets().open("thumby/lib/font5x7.bin"))) {
            in.readFully(font);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        screen = null;
        fps = null;
        count = -1;
        stamp[0] = -1;
        nextCheck = 0;
        haveSave = false;
        lastWidth = lastHeight = 0;
    }
    @Override public void onActivityResumed(Activity a) {
        if (a instanceof ThumbyGameActivity) main.post(() -> sample(a));
    }
    @Override public void onActivityPaused(Activity a) {
        if (a instanceof ThumbyGameActivity) {
            main.removeCallbacksAndMessages(null);
            Log.i(TAG, "paused at " + stamp[0]);
        }
    }
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivityDestroyed(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
}
