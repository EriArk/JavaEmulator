// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import androidx.test.core.app.ApplicationProvider;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ru.playsoftware.j2meloader.input.*;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchRoundTripTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder(
            ApplicationProvider.getApplicationContext().getCacheDir());

    private static TouchTemplate exchange(ProfileModel model) throws Exception {
        byte[] file = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", model));
        return TouchLayoutFile.decode(new ByteArrayInputStream(file));
    }

    private static TouchDeck.Key key(TouchDeck deck, String id) {
        for (TouchDeck.Key key : deck.getKeys()) if (id.equals(key.id)) return key;
        throw new AssertionError(id);
    }

    private static void checkPad(ProfileModel model, int width, int height, int... five) {
        ArrayList<Integer> pressed = new ArrayList<>();
        TouchDeck deck = new TouchDeck(model, 1, new TouchDeck.Sink() {
            public void press(int code) { pressed.add(code); }
            public void release(int code) { pressed.remove(Integer.valueOf(code)); }
            public void feedback() {}
            public void invalidate() {}
            public void repeat(int code) {}
        });
        deck.layout(width, height);
        assertArrayEquals(new int[]{'1','3'}, key(deck, "action_top").codes);
        TouchDeck.Key toggle = key(deck, "literal:10000");
        assertTrue(deck.down(0, toggle.bounds.centerX(), toggle.bounds.centerY()));
        deck.up(0);
        TouchDeck.Key digit = key(deck, "literal:53");
        assertTrue(deck.down(0, digit.bounds.centerX(), digit.bounds.centerY()));
        assertEquals(five.length, pressed.size());
        for (int code : five) assertTrue(pressed.contains(code));
        deck.up(0);
        assertTrue(pressed.isEmpty());
    }

    private static ProfileModel gamepad() {
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchLeftStick = true;
        pad.touchGamepadMappings = new HashMap<>();
        pad.touchGamepadMappings.put("action_top", (int)'1');
        pad.touchChords = new HashMap<>();
        pad.touchChords.put("action_top", new int[]{'1','3'});
        return pad;
    }

    @Test public void localNumberKeySurvivesALaterSharedChordAndExport() throws Exception {
        ProfileModel pad = gamepad();
        TouchTemplate imported = exchange(pad);
        File root = temp.getRoot();
        SharedProfiles.Catalog catalog = CONTROLS.read(root);
        SharedProfiles.Entry entry = CONTROLS.create(catalog, imported.name, TouchTemplate.values(imported.source));
        CONTROLS.selectTouchDefault(catalog, entry, imported.controlSet);
        CONTROLS.write(root, catalog);

        File dir = new File(root, "configs/local");
        ProfileModel local = ProfilesManager.openGameConfig(dir);
        local.touchGamepadMappings.put("literal:53", (int)'0');
        assertTrue(ProfilesManager.saveConfig(local));
        assertFalse(local.sharedOverrides.has("touchChords"));

        pad.touchGamepadMappings.put("literal:53", (int)'7');
        pad.touchChords.put("literal:53", new int[]{'7','9'});
        entry.values = TouchTemplate.values(pad);
        CONTROLS.write(root, catalog);
        ProfileModel reopened = ProfilesManager.openGameConfig(dir);
        checkPad(reopened, 360, 780, '0');
        TouchTemplate received = exchange(reopened);
        checkPad(received.draft(new ProfileModel()), 800, 400, '0');
        assertFalse(received.source.touchChords.containsKey("literal:53"));
        assertArrayEquals(new int[]{'7','9'}, reopened.touchChords.get("literal:53"));
        assertEquals(entry.id, CONTROLS.read(root).touchDefaultId);
        checkPad(ProfilesManager.openGameConfig(new File(root, "configs/other")), 480, 480, '7','9');
        checkPad(ProfilesManager.openGameConfig(dir), 360, 780, '0');
    }

    @Test public void nativeAndExtraButtonsKeepOnlyMatchingChordsInTheCopy() throws Exception {
        ProfileModel game = new ProfileModel();
        game.platformControls = PlatformControls.forEngine("gp32");
        game.touchLayout = TouchDeck.PHONE;
        String slot = game.platformControls.slotPrefix() + "-5";
        game.platformTouchMappings = new HashMap<>();
        game.platformTouchMappings.put(slot, -7);
        ExtraTouchButton toggle = new ExtraTouchButton();
        toggle.shape = "wide";
        toggle.toggle = true;
        toggle.code = '7';
        game.extraTouchButtons = new ArrayList<>();
        game.extraTouchButtons.add(toggle);
        String extra = "extra:" + toggle.id;
        game.touchChords = new HashMap<>();
        game.touchChords.put(slot, new int[]{-5,-7});
        game.touchChords.put(extra, new int[]{'7','9'});

        ProfileModel first = exchange(game).source;
        assertEquals(-7, (int) first.platformTouchMappings.get(slot));
        assertFalse(first.touchChords.containsKey(slot));
        assertArrayEquals(new int[]{'7','9'}, first.touchChords.get(extra));
        assertTrue(first.extraTouchButtons.get(0).toggle);

        game.platformTouchMappings.put(slot, -5);
        toggle.code = '9';
        ProfileModel second = exchange(game).source;
        assertArrayEquals(new int[]{-5,-7}, second.touchChords.get(slot));
        assertFalse(second.touchChords.containsKey(extra));
        assertEquals('9', second.extraTouchButtons.get(0).code);
        assertEquals(2, game.touchChords.size());
    }

    @Test public void localPlacementHintKeepsTheVersionTwoFileCompatible() throws Exception {
        ProfileModel pad = gamepad();
        pad.touchLeftStick = false;
        String id = "tall:1:soft_left";
        pad.buttonGeometry = new HashMap<>();
        ButtonGeometry left = new ButtonGeometry();
        left.x = 115f / 640;
        pad.buttonGeometry.put(id, left);
        byte[] previous = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", pad));
        JsonObject values = TouchTemplate.values(pad);
        JsonObject button = values.getAsJsonObject("buttonGeometry").getAsJsonObject(id);
        assertFalse(button.has("gapAspect"));
        button.addProperty("gapAspect", 1f);
        CONTROLS.applyValues(pad, values);
        TouchTemplate template = new TouchTemplate("ActionProfile", pad);
        byte[] bytes = TouchLayoutFile.encode(template);
        assertArrayEquals(previous, bytes);
        assertEquals(1f, TouchTemplate.values(template.source).getAsJsonObject("buttonGeometry")
                .getAsJsonObject(id).get("gapAspect").getAsFloat(), 0f);
        assertEquals(left.x, exchange(pad).source.buttonGeometry.get(id).x, 0f);

        JsonObject file = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(2, file.get("version").getAsInt());
        file.getAsJsonObject("layout").getAsJsonObject("buttonGeometry").getAsJsonObject(id)
                .addProperty("gapAspect", 1f);
        byte[] invalid = file.toString().getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> TouchLayoutFile.decode(new ByteArrayInputStream(invalid)));
    }

    @Test public void conflictingBindingInsideAnIncomingFileIsStillInvalid() throws Exception {
        byte[] bytes = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", gamepad()));
        JsonObject file = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        file.getAsJsonObject("bindings").getAsJsonObject("touchGamepadMappings")
                .addProperty("action_top", (int)'2');
        byte[] invalid = file.toString().getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> TouchLayoutFile.decode(new ByteArrayInputStream(invalid)));
    }
}
