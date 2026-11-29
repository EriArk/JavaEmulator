/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.PlatformControls;
import static javax.microedition.lcdui.Canvas.*;

public abstract class LibretroKeys implements ControllerInput.Sink {
    protected abstract void button(int id, boolean down);

    private final int[] holds = new int[16];
    private int button(int key) {
        switch (key) {
            case KEY_UP: case '2': return 4;
            case KEY_DOWN: case '8': return 5;
            case KEY_LEFT: case '4': return 6;
            case KEY_RIGHT: case '6': return 7;
            case KEY_FIRE: return 8;
            case KEY_SOFT_RIGHT: case '0': return 0;
            case KEY_SOFT_LEFT: case '1': return 9;
            case '5': case '3': return 1;
            case '7': case KEY_CLEAR: return 2;
            case '9': case KEY_SEND: return 3;
            case '*': return 10;
            case '#': return 11;
            case PlatformControls.DELETE: return 12;
            case PlatformControls.INSERT: return 13;
            case PlatformControls.F1: return 14;
            case PlatformControls.F2: return 15;
            default: return -1;
        }
    }
    public void press(int key) {
        int id = button(key);
        if (id >= 0 && holds[id]++ == 0) button(id,true);
    }
    public void release(int key) {
        int id = button(key);
        if (id >= 0 && holds[id] > 0 && --holds[id] == 0) button(id,false);
    }
    public void repeat(int key) {}

    public static void defaultMappings(ru.playsoftware.j2meloader.config.ProfileModel profile) {
        defaultMappings(profile, '7', '9');
    }

    public static void defaultMappings(ru.playsoftware.j2meloader.config.ProfileModel profile, int leftTrigger, int rightTrigger) {
        profile.ensureKeyMappingProfiles();
        for (ru.playsoftware.j2meloader.config.ProfileModel.KeyMappingProfile binding : profile.keyMappingProfiles) {
            if (binding.mappings != null) continue;
            binding.mappings = javax.microedition.lcdui.keyboard.KeyMapper.getDefaultKeyMap();
            binding.mappings.put(android.view.KeyEvent.KEYCODE_BUTTON_L2, leftTrigger);
            binding.mappings.put(android.view.KeyEvent.KEYCODE_BUTTON_R2, rightTrigger);
            binding.mappings.put(android.view.KeyEvent.KEYCODE_BUTTON_START, '9');
            binding.mappings.put(android.view.KeyEvent.KEYCODE_BUTTON_SELECT, '7');
        }
    }
}
