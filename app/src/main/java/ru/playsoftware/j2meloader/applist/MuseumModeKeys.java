// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Activity;
import android.content.Intent;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import ru.playsoftware.j2meloader.MainActivity;

/** Global destinations for Modern browsing. Emulator activities keep their own trigger mappings. */
final class MuseumModeKeys {
    private final LibraryTriggers triggers = new LibraryTriggers();
    private final Activity activity;

    MuseumModeKeys(Activity activity) { this.activity = activity; }
    void reset() { triggers.reset(); }

    boolean key(KeyEvent event, boolean museumHome) {
        int code = event.getKeyCode();
        if (code != KeyEvent.KEYCODE_BUTTON_L2 && code != KeyEvent.KEYCODE_BUTTON_R2) return false;
        navigate(triggers.key(event.getDeviceId(), code == KeyEvent.KEYCODE_BUTTON_R2,
                event.getAction() == KeyEvent.ACTION_DOWN), museumHome);
        return true;
    }

    void motion(MotionEvent event, boolean museumHome) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getActionMasked() != MotionEvent.ACTION_MOVE) return;
        float left = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE));
        float right = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS));
        navigate(triggers.axis(event.getDeviceId(), false, left), museumHome);
        navigate(triggers.axis(event.getDeviceId(), true, right), museumHome);
    }

    private void navigate(int step, boolean museumHome) {
        if (step == 0 || (step > 0 && museumHome)) return;
        // Return through the existing Library instance even when several exhibit pages are open.
        Intent intent = new Intent(activity, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (step > 0) intent.setAction(MainActivity.SHOW_MUSEUM);
        activity.startActivity(intent);
    }
}
