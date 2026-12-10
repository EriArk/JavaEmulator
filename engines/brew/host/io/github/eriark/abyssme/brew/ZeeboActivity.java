// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import static javax.microedition.lcdui.Canvas.*;
import ru.playsoftware.j2meloader.input.PlatformControls;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.ControllerMotion;

public final class ZeeboActivity extends BrewActivity {
    @Override protected boolean console() { return true; }
    @Override protected void controllerMotion(ControllerInput input,
            android.view.MotionEvent event, ru.playsoftware.j2meloader.config.ProfileModel settings) {
        if (event.getActionMasked() != android.view.MotionEvent.ACTION_MOVE) return;
        android.util.SparseIntArray mappings = settings.getActiveKeyMappings();
        boolean left = !mappedStick(mappings, ControllerInput.STICK_UP);
        boolean right = !mappedStick(mappings, ControllerInput.RIGHT_STICK_UP);
        ControllerMotion.Sticks sticks = ControllerMotion.sticks(event);
        ControllerMotion.updateButtons(input, event, sticks, left, right);
        physicalAxes(left ? sticks.leftX : 0, left ? sticks.leftY : 0,
                right ? sticks.rightX : 0, right ? sticks.rightY : 0);
    }

    private static boolean mappedStick(android.util.SparseIntArray mappings, int first) {
        if (mappings == null) return false;
        for (int i = 0; i < 8; i++) if (mappings.indexOfKey(first - i) >= 0) return true;
        return false;
    }

    @Override protected void guestAxes(float lx, float ly, float rx, float ry) { BrewCore.axes(lx, ly, rx, ry); }
    @Override protected void send(int key, boolean down) {
        int button;
        switch (key) {
            case KEY_FIRE: button = 0; break;
            case KEY_SOFT_RIGHT: button = 1; break;
            case KEY_SOFT_LEFT: button = 2; break;
            case '5': button = 3; break;
            case '#': button = 4; break;
            case PlatformControls.DELETE: button = 5; break;
            case '*': button = 6; break;
            case PlatformControls.INSERT: button = 7; break;
            case PlatformControls.F2: button = 8; break;
            case '7': button = 9; break;
            case PlatformControls.F1: button = 10; break;
            case '9': button = 11; break;
            case KEY_UP: button = 12; break;
            case KEY_LEFT: button = 13; break;
            case KEY_DOWN: button = 14; break;
            case KEY_RIGHT: button = 15; break;
            default: return;
        }
        BrewCore.pad(button, down);
    }
}
