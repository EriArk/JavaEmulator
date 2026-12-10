/* SPDX-License-Identifier: GPL-3.0-only */
package com.j_phone.system;

import android.content.Context;
import android.os.BatteryManager;
import android.os.SystemClock;
import com.kddi.system.PhoneSystem;
import javax.microedition.util.ContextHolder;

/** Handset capabilities exposed to early J-PHONE games. */
public final class DeviceControl {
    public static final int BATTERY = 1, FIELD_INTENSITY = 2, KEY_STATE = 3,
            VIBRATION = 4, BACK_LIGHT = 5, EIGHT_DIRECTIONS = 6, FLIP_STATE = 7,
            MEMORY_CARD = 8, SPEAKER_STATE = 9, ENHANCED_KEY_STATE = 10;
    private static final DeviceControl INSTANCE = new DeviceControl();
    private boolean diagonals;
    private long vibrationUntil;

    private DeviceControl() {}

    public static DeviceControl getDefaultDeviceControl() {
        return INSTANCE;
    }

    public synchronized int getDeviceState(int device) {
        switch (device) {
            case KEY_STATE:
            case ENHANCED_KEY_STATE:
                int keys = PhoneSystem.getKeyState(diagonals);
                return (keys & 0xffffff) | ((keys >>> 24 & 1) << 19);
            case BATTERY:
                BatteryManager battery = (BatteryManager) ContextHolder.getAppContext()
                        .getSystemService(Context.BATTERY_SERVICE);
                int charge = battery == null ? 0 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                return Math.max(0, Math.min(100, charge));
            case FIELD_INTENSITY: // No emulated cellular network.
            case MEMORY_CARD:
            case FLIP_STATE: return 0;
            case SPEAKER_STATE: return 1;
            default: throw new IllegalArgumentException("Unknown J-PHONE device " + device);
        }
    }

    public synchronized boolean setDeviceActive(int device, boolean active) {
        switch (device) {
            case EIGHT_DIRECTIONS:
                diagonals = active;
                return true;
            case VIBRATION:
                boolean supported = ContextHolder.vibrate(active ? 2000 : 0);
                vibrationUntil = active && supported ? SystemClock.uptimeMillis() + 2000 : 0;
                return supported;
            case BACK_LIGHT: return false;
            default: throw new IllegalArgumentException("Not a switchable J-PHONE device: " + device);
        }
    }

    public synchronized boolean isDeviceActive(int device) {
        switch (device) {
            case EIGHT_DIRECTIONS: return diagonals;
            case VIBRATION: return SystemClock.uptimeMillis() < vibrationUntil;
            case BACK_LIGHT: return false;
            default: throw new IllegalArgumentException("Not a switchable J-PHONE device: " + device);
        }
    }
}
