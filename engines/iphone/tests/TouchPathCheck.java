// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

/**
 * Input for the Touch Path test IPA. Only compile this into a disposable QA host.
 * Call if (TouchPathCheck.dispatch(screen, event)) return true; in dispatchKeyEvent
 * after the paused check. Leave at least one second between trials.
 */
final class TouchPathCheck {
    // Return to the starting point. If a bridge keeps only the end coordinates,
    // UIKit will interpret the following tap as the second tap of a double tap.
    private static final int[][] PATH = {
        {315, 357}, {315, 457}, {315, 656}, {515, 656},
        {728, 656}, {881, 656}, {881, 421}, {881, 357}, {315, 357}
    };

    static boolean dispatch(View screen, KeyEvent event) {
        int key = event.getKeyCode();
        if (key < KeyEvent.KEYCODE_F7 || key > KeyEvent.KEYCODE_F10) return false;
        if (event.getAction() != KeyEvent.ACTION_UP || event.isCanceled()) return true;
        long start = SystemClock.uptimeMillis();
        // One identical path per key. F7 batches moves, F8 sends them separately
        // in a burst, F9 paces them, F10 is a genuine double tap without moves.
        boolean paced = key == KeyEvent.KEYCODE_F9;
        int last = PATH.length - 1;
        if (!paced) start -= last + 1;
        send(screen, start, MotionEvent.ACTION_DOWN, 0, 0, 0);
        if (key == KeyEvent.KEYCODE_F7) {
            send(screen, start, MotionEvent.ACTION_MOVE, 1, last, 1);
        } else if (key != KeyEvent.KEYCODE_F10) {
            for (int i = 1; i <= last; i++) {
                int point = i;
                long down = start;
                if (paced) screen.postDelayed(() ->
                        send(screen, down, MotionEvent.ACTION_MOVE, point, point, point * 12), i * 12L);
                else send(screen, start, MotionEvent.ACTION_MOVE, i, i, i);
            }
        }
        long down = start;
        int lift = paced ? (last + 1) * 12 : last + 1;
        Runnable finish = () -> {
            send(screen, down, MotionEvent.ACTION_UP, 0, 0, lift);
            screen.postDelayed(() -> {
                long then = SystemClock.uptimeMillis();
                send(screen, then, MotionEvent.ACTION_DOWN, 0, 0, 0);
                send(screen, then, MotionEvent.ACTION_UP, 0, 0, 0);
            }, 65);
        };
        if (paced) screen.postDelayed(finish, lift);
        else finish.run();
        return true;
    }

    private static void send(View screen, long down, int action, int first, int last, int offset) {
        float sx = screen.getWidth() / 1240f, sy = screen.getHeight() / 1080f;
        MotionEvent event = MotionEvent.obtain(down, down + offset, action,
                PATH[first][0] * sx, PATH[first][1] * sy, 0);
        try {
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            for (int i = first + 1; i <= last; i++) {
                event.addBatch(down + i, PATH[i][0] * sx, PATH[i][1] * sy, 1, 1, 0);
            }
            screen.dispatchTouchEvent(event);
        } finally {
            event.recycle();
        }
    }
}
