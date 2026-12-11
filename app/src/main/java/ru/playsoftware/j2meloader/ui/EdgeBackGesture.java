// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.view.MotionEvent;
import android.view.View;

/** A short inward edge gesture for Modern menus, including devices with three-button navigation. */
public final class EdgeBackGesture {
    private float x, y;
    private int direction;
    public MotionEvent cancelIfBack(MotionEvent e, View window) {
        float dp = window.getResources().getDisplayMetrics().density;
        float dx = e.getX() - x, dy = Math.abs(e.getY() - y);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x = e.getX(); y = e.getY();
                direction = x <= 24*dp ? 1 : x >= window.getWidth()-24*dp ? -1 : 0;
                break;
            case MotionEvent.ACTION_MOVE:
                if (dy > 16*dp && dy > Math.abs(dx)) direction = 0;
                break;
            case MotionEvent.ACTION_UP:
                boolean back = direction * dx > 64*dp && Math.abs(dx) > 2*dy;
                direction = 0;
                if (back) {
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    return cancel;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN: case MotionEvent.ACTION_CANCEL: direction = 0; break;
        }
        return null;
    }
}
