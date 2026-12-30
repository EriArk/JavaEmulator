/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import android.util.SparseIntArray;
import org.junit.Test;
import ru.playsoftware.j2meloader.config.ProfileModel;

import static android.view.KeyEvent.*;
import static javax.microedition.lcdui.Canvas.*;
import static org.junit.Assert.*;

public class ZodiacMappingTest {
    private static final PlatformControls ZODIAC = PlatformControls.forEngine("zodiac");

    private static void checkButtons(SparseIntArray map) {
        assertEquals('9', map.get(KEYCODE_BUTTON_START));
        assertEquals('7', map.get(KEYCODE_BUTTON_SELECT));
        assertEquals('*', map.get(KEYCODE_BUTTON_L2));
        assertEquals('#', map.get(KEYCODE_BUTTON_R2));
    }

    @Test public void libraryRemapBeforeFirstLaunchPreservesZodiacControls() {
        ProfileModel game = new ProfileModel();
        game.ensureKeyMappingProfiles();
        assertNull(game.getActiveKeyMappings());
        SparseIntArray edit = PlatformControls.resolveMappings(ZODIAC, game.getActiveKeyMappings());
        checkButtons(edit);
        edit.put(KEYCODE_BUTTON_A, '5'); // D
        game.keyMappingProfiles.add(new ProfileModel.KeyMappingProfile("Custom", edit));
        game.setActiveKeyMappingProfile(game.keyMappingProfiles.size() - 1);
        SparseIntArray launched = PlatformControls.resolveMappings(ZODIAC, game.getActiveKeyMappings());
        assertEquals('5', launched.get(KEYCODE_BUTTON_A));
        checkButtons(launched);
        game.setActiveKeyMappingProfile(0);
        assertNull(game.getActiveKeyMappings());
        assertEquals(KEY_FIRE, PlatformControls.resolveMappings(ZODIAC, null).get(KEYCODE_BUTTON_A));
    }

    @Test public void explicitBindingsHavePriorityEvenWhenTheyMatchGenericDefaults() {
        SparseIntArray saved = new SparseIntArray();
        saved.put(KEYCODE_BUTTON_START, KEY_SOFT_RIGHT);
        saved.put(KEYCODE_BUTTON_L2, ControllerInput.UNBOUND);
        SparseIntArray resolved = PlatformControls.resolveMappings(ZODIAC, saved);
        assertEquals(KEY_SOFT_RIGHT, resolved.get(KEYCODE_BUTTON_START));
        assertEquals(ControllerInput.UNBOUND, resolved.get(KEYCODE_BUTTON_L2));
        assertEquals('#', resolved.get(KEYCODE_BUTTON_R2));
        assertEquals('7', resolved.get(KEYCODE_BUTTON_SELECT));
        assertEquals(2, saved.size());
        assertEquals(KEY_SOFT_RIGHT, PlatformControls.resolveMappings(null, null).get(KEYCODE_BUTTON_START));
    }
}
