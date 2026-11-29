/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import android.view.InputDevice;
import android.view.MotionEvent;

/** Shared Android motion decoding for gameplay and controller identification. */
public final class ControllerMotion {
    private ControllerMotion() { }

    public static final class Sticks {
        public final float leftX, leftY, rightX, rightY;
        private Sticks(float x, float y, float rx, float ry) {
            leftX = x; leftY = y; rightX = rx; rightY = ry;
        }
    }

    public interface Rotation { void position(int deviceId, float x, float y); }

    private static RightStickAxes.Ranges ranges(MotionEvent event) {
        InputDevice device = event.getDevice();
        return axis -> {
            InputDevice.MotionRange range = device == null ? null : device.getMotionRange(axis, event.getSource());
            return range == null ? null : new RightStickAxes.Range(range.getMin(), range.getMax(), range.getFlat());
        };
    }

    public static Sticks sticks(MotionEvent event) {
        RightStickAxes.Ranges ranges = ranges(event);
        RightStickAxes axes = RightStickAxes.select(ranges);
        float rx = axes.x < 0 ? 0 : ranges.get(axes.x).value(event.getAxisValue(axes.x));
        float ry = axes.y < 0 ? 0 : ranges.get(axes.y).value(event.getAxisValue(axes.y));
        return new Sticks(centered(event, MotionEvent.AXIS_X), centered(event, MotionEvent.AXIS_Y), rx, ry);
    }

    private static float centered(MotionEvent event, int axis) {
        InputDevice device = event.getDevice();
        InputDevice.MotionRange range = device == null ? null : device.getMotionRange(axis, event.getSource());
        float value = event.getAxisValue(axis);
        return Float.isFinite(value) && Math.abs(value) > Math.max(range == null ? 0 : range.getFlat(), .15f) ? value : 0;
    }

    public static void update(ControllerInput input, MotionEvent event) {
        update(input, event, false, null);
    }

    public static void update(ControllerInput input, MotionEvent event, boolean left, Rotation crank) {
        if (event.getActionMasked() != MotionEvent.ACTION_MOVE || !event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return;
        Sticks s = sticks(event);
        if (crank != null) {
            RightStickAxes axes = RightStickAxes.select(ranges(event));
            int x = left ? MotionEvent.AXIS_X : axes.x;
            int y = left ? MotionEvent.AXIS_Y : axes.y;
            if (x >= 0 && y >= 0) {
                for (int i = 0; i < event.getHistorySize(); i++)
                    crank.position(event.getDeviceId(), event.getHistoricalAxisValue(x,i), event.getHistoricalAxisValue(y,i));
                crank.position(event.getDeviceId(), event.getAxisValue(x), event.getAxisValue(y));
            }
        }
        updateButtons(input, event, s, crank != null && left, crank != null && !left);
    }

    /** Preserve hats and triggers when the guest reads a stick as analog axes. */
    public static void updateButtons(ControllerInput input, MotionEvent event, Sticks sticks,
                                     boolean analogLeft, boolean analogRight) {
        input.axes(event.getDeviceId(), analogLeft ? 0 : sticks.leftX, analogLeft ? 0 : sticks.leftY,
                centered(event, MotionEvent.AXIS_HAT_X), centered(event, MotionEvent.AXIS_HAT_Y),
                Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE)),
                Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS)),
                analogRight ? 0 : sticks.rightX, analogRight ? 0 : sticks.rightY);
    }
}
