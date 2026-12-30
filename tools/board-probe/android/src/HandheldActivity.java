// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.app.Activity;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** Only the Android surface and callbacks needed by the real PackagedWebActivity. */
public abstract class HandheldActivity extends Activity {
    final CountDownLatch destroyed = new CountDownLatch(1);
    WebView surface;
    String launchError;

    protected abstract void more(GameMenuDialog menu);
    protected abstract int width();
    protected abstract int height();
    protected abstract String error();
    protected abstract boolean frame(int[] pixels);
    protected abstract boolean exited();
    protected abstract boolean artworkReady();
    protected abstract void setSpeed(int percent);
    protected abstract void pauseCore(boolean paused);
    protected abstract void stopCore();
    protected abstract boolean usesStylus();
    protected abstract boolean multiTouch();
    protected abstract void guestTouch(int id, int action, float x, float y);
    protected abstract ControllerInput.Sink keys();
    protected void prepareSession(File directory) {}
    protected void sessionStarted(String title) {}

    protected void fail(String message) {
        launchError = message;
        TextView text = new TextView(this);
        text.setText(message);
        setContentView(text);
    }

    @Override protected void onDestroy() {
        if (surface != null) stopCore();
        super.onDestroy();
        destroyed.countDown();
    }
}

// Direct WebView instead of the handheld virtual display and renderer.
final class HandheldWebDisplay {
    final WebView web;
    private final HandheldActivity host;
    private final int width, height;

    HandheldWebDisplay(HandheldActivity host, String title, int width, int height) {
        this.host = host;
        this.width = width;
        this.height = height;
        host.surface = web = new WebView(host);
    }

    void show() {
        FrameLayout layout = new FrameLayout(host);
        int scale = Math.max(1, Math.min(host.getResources().getDisplayMetrics().widthPixels / width,
                host.getResources().getDisplayMetrics().heightPixels / height) - 1);
        layout.addView(web, new FrameLayout.LayoutParams(width * scale, height * scale, Gravity.CENTER));
        host.setContentView(layout);
    }

    boolean frame(int[] pixels) { throw new UnsupportedOperationException(); }

    void close() {
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        host.surface = null;
    }
}
