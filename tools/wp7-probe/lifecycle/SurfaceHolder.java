// SPDX-License-Identifier: GPL-3.0-only
package android.view;

import android.graphics.Canvas;

/** Host SurfaceView model with an optional refusal and a count at unlockCanvasAndPost. */
public final class SurfaceHolder {
    public interface Callback {
        void surfaceCreated(SurfaceHolder holder);
        void surfaceDestroyed(SurfaceHolder holder);
        void surfaceChanged(SurfaceHolder holder, int format, int width, int height);
    }

    public static boolean available = true;
    public static int posts;
    private Canvas locked;

    public void addCallback(Callback callback) { callback.surfaceCreated(this); }

    public Canvas lockCanvas() {
        if (locked != null) throw new AssertionError("canvas still locked");
        if (!available) return null;
        locked = new Canvas();
        return locked;
    }

    public void unlockCanvasAndPost(Canvas canvas) {
        if (canvas == null || canvas != locked) throw new AssertionError("wrong canvas");
        locked = null;
        posts++;
    }
}
