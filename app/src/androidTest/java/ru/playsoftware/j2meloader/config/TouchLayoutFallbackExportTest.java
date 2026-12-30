// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import androidx.test.core.app.ApplicationProvider;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.PlatformControls;
import ru.playsoftware.j2meloader.input.TouchDeck;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchLayoutFallbackExportTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder(
            ApplicationProvider.getApplicationContext().getCacheDir());

    private static TouchTemplate exchange(ProfileModel model) throws IOException {
        byte[] file = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", model));
        return TouchLayoutFile.decode(new ByteArrayInputStream(file));
    }

    private static int[] codes(ProfileModel model, String slot) {
        TouchDeck deck = new TouchDeck(model, 1, new TouchDeck.Sink() {
            public void press(int key) {}
            public void release(int key) {}
            public void repeat(int key) {}
            public void feedback() {}
            public void invalidate() {}
        });
        deck.layout(480, 480);
        for (TouchDeck.Key key : deck.getKeys()) if (slot.equals(key.id)) return key.codes;
        throw new AssertionError(slot);
    }

    @Test public void emptyGameMappingUsesDefaultActionsForLaterSharedChords() throws Exception {
        File root = temp.getRoot();
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchGamepadMappings = new HashMap<>();
        pad.touchGamepadMappings.put("action_bottom", (int) '8');
        TouchTemplate incoming = exchange(pad);
        SharedProfiles.Catalog catalog = CONTROLS.read(root);
        SharedProfiles.Entry entry = CONTROLS.create(catalog, incoming.name, TouchTemplate.values(incoming.source));
        CONTROLS.selectTouchDefault(catalog, entry, incoming.controlSet);
        CONTROLS.write(root, catalog);

        File dir = new File(root, "configs/local");
        ProfileModel game = ProfilesManager.openGameConfig(dir);
        game.touchGamepadMappings.clear();
        assertTrue(ProfilesManager.saveConfig(game));
        pad.touchGamepadMappings.put("action_top", (int) '1');
        pad.touchGamepadMappings.put("action_right", (int) '7');
        pad.touchChords = new HashMap<>();
        pad.touchChords.put("action_top", new int[]{'1', '3'});
        pad.touchChords.put("action_right", new int[]{'7', '9'});
        entry.values = TouchTemplate.values(pad);
        CONTROLS.write(root, catalog);

        ProfileModel saved = ProfilesManager.openGameConfig(dir);
        assertEquals(0, saved.sharedOverrides.getAsJsonObject("touchGamepadMappings").size());
        assertFalse(saved.sharedOverrides.has("touchChords"));
        assertArrayEquals(new int[]{'1', '3'}, codes(saved, "action_top"));
        assertArrayEquals(new int[]{'5'}, codes(saved, "action_right"));
        File config = new File(dir, "config.json");
        File profiles = new File(root, SharedProfiles.FILE);
        byte[] local = Files.readAllBytes(config.toPath());
        byte[] shared = Files.readAllBytes(profiles.toPath());
        ProfileModel copy = exchange(saved).draft(new ProfileModel());
        assertArrayEquals(new int[]{'1', '3'}, codes(copy, "action_top"));
        assertArrayEquals(new int[]{'5'}, codes(copy, "action_right"));
        assertFalse(copy.touchChords.containsKey("action_right"));
        assertTrue(saved.touchGamepadMappings.isEmpty());
        assertEquals(2, saved.touchChords.size());
        assertArrayEquals(local, Files.readAllBytes(config.toPath()));
        assertArrayEquals(shared, Files.readAllBytes(profiles.toPath()));
    }

    @Test public void keypadAndNativeChordsCanUseTheOriginalKeyWithoutAMap() throws Exception {
        for (String engine : new String[]{"phone", "gp32"}) {
            ProfileModel game = new ProfileModel();
            game.touchLayout = TouchDeck.PHONE;
            game.platformControls = PlatformControls.forEngine(engine);
            String slot = game.platformControls == null ? "literal:53" : game.platformControls.slotPrefix() + "-5";
            int[] chord = game.platformControls == null ? new int[]{'5', '7'} : new int[]{-5, -7};
            game.touchChords = new HashMap<>();
            game.touchChords.put(slot, chord);
            assertArrayEquals(chord, codes(game, slot));
            TouchTemplate template = new TouchTemplate("ActionProfile", game);
            byte[] bytes = TouchLayoutFile.encode(template);
            ProfileModel copy = TouchLayoutFile.decode(new ByteArrayInputStream(bytes)).source;
            assertArrayEquals(chord, codes(copy, slot));
            assertNull(template.source.touchGamepadMappings);
            assertNull(template.source.platformTouchMappings);
        }
    }

    @Test public void diagonalUsesTheFirstBoundDirectionIncludingPlatformKeys() throws Exception {
        ProfileModel pad = new ProfileModel();
        pad.platformControls = PlatformControls.forEngine("lavax");
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchLeftStick = false;
        pad.touchGamepadMappings = new HashMap<>();
        pad.touchGamepadMappings.put("up", 280);
        pad.touchGamepadMappings.put("down", ControllerInput.UNBOUND);
        pad.touchGamepadMappings.put("right", 281);
        pad.touchChords = new HashMap<>();
        pad.touchChords.put("up_left", new int[]{280, 281});
        pad.touchChords.put("down_right", new int[]{281, 280});
        assertArrayEquals(new int[]{280, 281}, codes(pad, "up_left"));
        assertArrayEquals(new int[]{281, 280}, codes(pad, "down_right"));
        ProfileModel copy = exchange(pad).source;
        assertArrayEquals(new int[]{280, 281}, codes(copy, "up_left"));
        assertArrayEquals(new int[]{281, 280}, codes(copy, "down_right"));
    }

    @Test public void incomingChordStillRequiresItsExplicitBinding() throws Exception {
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchGamepadMappings = new HashMap<>();
        pad.touchGamepadMappings.put("action_top", (int) '1');
        pad.touchChords = new HashMap<>();
        pad.touchChords.put("action_top", new int[]{'1', '3'});
        byte[] file = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", pad));
        JsonObject json = JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject();
        json.getAsJsonObject("bindings").getAsJsonObject("touchGamepadMappings").remove("action_top");
        byte[] invalid = json.toString().getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> TouchLayoutFile.decode(new ByteArrayInputStream(invalid)));
    }
}
