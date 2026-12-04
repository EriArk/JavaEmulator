// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.util;

import android.os.Handler;
import android.os.Looper;
import com.nttdocomo.ui.IApplication;
import javax.microedition.lcdui.Display;

public final class Timer implements TimeKeeper {
    private final Handler clock = new Handler(Looper.getMainLooper());
    private TimerListener listener;
    private Runnable tick;
    private boolean repeat, disposed;
    private int interval;

    public int getMinTimeInterval() { return 1; }
    public int getResolution() { return 1; }
    private void checkIdle() {
        if (disposed || tick != null) throw new IllegalStateException();
    }
    public synchronized void setRepeat(boolean repeat) { checkIdle(); this.repeat = repeat; }
    public synchronized void setTime(int time) {
        checkIdle();
        if (time < 0) throw new IllegalArgumentException();
        interval = time;
    }
    public synchronized void setListener(TimerListener listener) { this.listener = listener; }
    public synchronized void start() {
        checkIdle();
        IApplication app = IApplication.getCurrentApp();
        Display display = Display.getDisplay(app);
        tick = new Runnable() {
            public void run() { display.callSerially(() -> deliver(this, app)); }
        };
        clock.postDelayed(tick, Math.max(1, interval));
    }
    private void deliver(Runnable scheduled, IApplication app) {
        TimerListener target;
        synchronized (this) {
            if (tick != scheduled) return;
            if (app != IApplication.getCurrentApp()) { stop(); return; }
            if (repeat) clock.postDelayed(tick, Math.max(1, interval));
            else tick = null;
            target = listener;
        }
        if (target != null) target.timerExpired(this);
    }
    public synchronized void stop() {
        if (tick != null) clock.removeCallbacks(tick);
        tick = null;
    }
    public synchronized void dispose() { stop(); listener = null; disposed = true; }
}
