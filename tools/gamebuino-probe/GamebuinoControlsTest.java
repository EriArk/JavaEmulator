/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import android.util.SparseIntArray;
import io.github.eriark.abyssme.gamebuino.GamebuinoLibrary;
import org.junit.Test;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.SharedProfiles;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.PlatformControls;

import static android.view.KeyEvent.*;
import static javax.microedition.lcdui.Canvas.*;
import static org.junit.Assert.*;

public class GamebuinoControlsTest {
    private static final PlatformControls CLASSIC = PlatformControls.forEngine("gamebuino");

    private static SparseIntArray openCard(ProfileModel game) {
        SharedProfiles.bindControls(game, CLASSIC);
        CartridgeLibrary library = new GamebuinoLibrary();
        library.configureProfile(game);
        return PlatformControls.resolveMappings(game.platformControls, game.getActiveKeyMappings());
    }

    @Test public void untouchedCardMatchesFirstLaunch() {
        ProfileModel game = new ProfileModel();
        SparseIntArray card = openCard(game);
        SparseIntArray launch = PlatformControls.resolveMappings(CLASSIC, null);
        assertEquals(KEY_SOFT_RIGHT, card.get(KEYCODE_BUTTON_START));
        assertEquals(KEY_SOFT_LEFT, card.get(KEYCODE_BUTTON_SELECT));
        assertEquals(launch.size(), card.size());
        for (int i = 0; i < launch.size(); i++) {
            assertEquals(launch.valueAt(i), card.get(launch.keyAt(i), ControllerInput.UNBOUND));
        }
        assertNull(game.getActiveKeyMappings());
    }

    @Test public void remappingABeforePlayKeepsStartAndSelect() {
        ProfileModel game = new ProfileModel();
        SparseIntArray edit = openCard(game);
        edit.put(KEYCODE_BUTTON_A, KEY_SOFT_LEFT);
        game.keyMappingProfiles.add(new ProfileModel.KeyMappingProfile("Custom 1", edit));
        game.setActiveKeyMappingProfile(game.keyMappingProfiles.size() - 1);
        SparseIntArray launch = PlatformControls.resolveMappings(CLASSIC, game.getActiveKeyMappings());
        assertEquals(KEY_SOFT_LEFT, launch.get(KEYCODE_BUTTON_A));
        assertEquals(KEY_SOFT_RIGHT, launch.get(KEYCODE_BUTTON_START));
        assertEquals(KEY_SOFT_LEFT, launch.get(KEYCODE_BUTTON_SELECT));
        game.setActiveKeyMappingProfile(0);
        assertEquals(KEY_FIRE, openCard(game).get(KEYCODE_BUTTON_A));
    }

    @Test public void savedBindingsAndUnboundButtonsKeepPriority() {
        ProfileModel game = new ProfileModel();
        SparseIntArray saved = new SparseIntArray();
        saved.put(KEYCODE_BUTTON_START, KEY_FIRE);
        saved.put(KEYCODE_BUTTON_SELECT, ControllerInput.UNBOUND);
        game.setActiveKeyMappings(saved);
        SparseIntArray card = openCard(game);
        assertEquals(KEY_FIRE, card.get(KEYCODE_BUTTON_START));
        assertEquals(ControllerInput.UNBOUND, card.get(KEYCODE_BUTTON_SELECT));
        assertEquals(2, saved.size());

        // A previously copied table may also contain deliberate numeric bindings.
        card.put(KEYCODE_BUTTON_START, '9');
        card.put(KEYCODE_BUTTON_SELECT, '7');
        game.setActiveKeyMappings(card);
        SparseIntArray reopened = openCard(game);
        assertEquals('9', reopened.get(KEYCODE_BUTTON_START));
        assertEquals('7', reopened.get(KEYCODE_BUTTON_SELECT));
    }
}
