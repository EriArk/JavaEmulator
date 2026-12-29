// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import com.google.gson.JsonObject;
import java.util.*;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.*;
import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchDefaultBindingsTest {
    @Test public void allTargetsUseSupportedButtonsWithoutChangingTheSource() {
        Set<String> engines = new LinkedHashSet<>(Arrays.asList(SharedProfileDialog.ENGINES));
        // The picker shows a single representative of each of these shared button sets.
        engines.addAll(Arrays.asList("gamate","gameking","hartung","megaduck","mre","supervision"));
        ProfileModel phone = new ProfileModel();
        phone.touchLayout = TouchDeck.GAMEPAD;
        phone.touchOpacity = 58;
        phone.touchGamepadMappings = new HashMap<>();
        phone.touchGamepadMappings.put("action_top",(int)'8');
        phone.touchChords = new HashMap<>();
        phone.touchChords.put("action_top",new int[]{'8','2'});
        ExtraTouchButton extra = new ExtraTouchButton();
        extra.code = '7';
        extra.label = "Jump";
        phone.extraTouchButtons = new ArrayList<>(Collections.singletonList(extra));
        TouchTemplate template = new TouchTemplate("Gamepad",phone);
        JsonObject original = TouchTemplate.values(template.source);

        for (String engine : engines) {
            ProfileModel game = new ProfileModel();
            game.touchLayout = TouchDeck.PHONE;
            PlatformControls controls = PlatformControls.forEngine(engine);
            game.platformControls = controls;
            assertSame(engine,controls,PlatformControls.forEngine(TouchTemplate.engine(controls)));
            CONTROLS.applyValues(game,template.defaultsFor(game));
            assertEquals(engine,58,game.touchOpacity);
            if (controls == null) {
                assertArrayEquals(engine,new int[]{'8','2'},game.touchChords.get("action_top"));
            } else {
                assertTrue(engine,game.touchChords == null || game.touchChords.isEmpty());
                if (game.touchGamepadMappings != null) {
                    for (Map.Entry<String,Integer> binding : game.touchGamepadMappings.entrySet()) {
                        int code = binding.getValue();
                        if (code != ControllerInput.UNBOUND)
                            assertTrue(engine + " " + binding,controls.hasKey(code));
                    }
                }
                if (game.extraTouchButtons != null) {
                    for (ExtraTouchButton button : game.extraTouchButtons)
                        assertTrue(engine,controls.phoneKeypad() && controls.hasKey(button.code));
                }
                if (!controls.phoneKeypad() && game.touchLayout == TouchDeck.GAMEPAD) {
                    Integer primary = game.touchGamepadMappings.get("action_bottom");
                    assertNotNull(engine,primary);
                    assertNotEquals(engine,(Integer)ControllerInput.UNBOUND,primary);
                }
            }
            assertEquals(engine,original,TouchTemplate.values(template.source));
        }
    }
}
