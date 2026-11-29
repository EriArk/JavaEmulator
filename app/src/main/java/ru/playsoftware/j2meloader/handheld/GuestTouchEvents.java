/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import android.os.SystemClock;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

/** Reassembles real and controller contacts into one Android touchscreen gesture for a guest view. */
public final class GuestTouchEvents {
    private static final class Finger {
        final MotionEvent.PointerProperties properties = new MotionEvent.PointerProperties();
        final MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
    }
    private final SparseArray<Finger> fingers = new SparseArray<>();
    private int usedIds;
    private long downTime;

    public void send(View guest, int sourceId, int action, float x, float y) {
        if (guest == null) return;
        long now = SystemClock.uptimeMillis();
        Finger finger = fingers.get(sourceId);
        if (action == MotionEvent.ACTION_DOWN) {
            if (finger != null || usedIds == -1) return;
            if (fingers.size() == 0) downTime = now;
            finger = new Finger();
            finger.properties.id = Integer.numberOfTrailingZeros(~usedIds);
            finger.properties.toolType = MotionEvent.TOOL_TYPE_FINGER;
            usedIds |= 1 << finger.properties.id;
            fingers.put(sourceId,finger);
        } else if (finger == null) return;
        finger.coords.x = x; finger.coords.y = y;
        finger.coords.pressure = action == MotionEvent.ACTION_UP ? 0 : 1; finger.coords.size = 1;
        int count = fingers.size();
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i=0; i<count; i++) {
            properties[i] = fingers.valueAt(i).properties;
            coords[i] = fingers.valueAt(i).coords;
        }
        int combined = action;
        if (count > 1 && action != MotionEvent.ACTION_MOVE) {
            combined = (action == MotionEvent.ACTION_DOWN ? MotionEvent.ACTION_POINTER_DOWN : MotionEvent.ACTION_POINTER_UP)
                    | fingers.indexOfKey(sourceId) << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
        }
        MotionEvent event = MotionEvent.obtain(downTime,now,combined,count,properties,coords,
                0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try { guest.dispatchTouchEvent(event); }
        finally {
            event.recycle();
            if (action == MotionEvent.ACTION_UP) {
                usedIds &= ~(1 << finger.properties.id);
                fingers.remove(sourceId);
            }
        }
    }
}
