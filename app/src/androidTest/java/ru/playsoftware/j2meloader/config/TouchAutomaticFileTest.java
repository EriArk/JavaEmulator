// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.microedition.lcdui.keyboard.LegacyLayout;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.PlatformControls;
import ru.playsoftware.j2meloader.input.TouchDeck;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.input.ControllerInput.UNBOUND;

public class TouchAutomaticFileTest {
    private static ProfileModel gamepad() {
        ProfileModel pad = new ProfileModel();
        pad.platformControls = PlatformControls.forEngine("thumby_color");
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchGamepadMappings = new HashMap<>();
        for (String key : new String[]{"action_bottom", "action_right", "action_left", "action_top",
                "fire", "soft_left", "soft_right"}) pad.touchGamepadMappings.put(key, UNBOUND);
        for (char digit : "0123456789*#".toCharArray())
            pad.touchGamepadMappings.put("literal:" + (int) digit, UNBOUND);
        return pad;
    }

    private static byte[] encode(ProfileModel pad) throws IOException {
        return TouchLayoutFile.encode(new TouchTemplate("ActionProfile", pad));
    }

    private static JsonObject file(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static TouchTemplate decode(JsonObject file) throws IOException {
        return TouchLayoutFile.decode(new ByteArrayInputStream(file.toString().getBytes(StandardCharsets.UTF_8)));
    }

    private static void reject(JsonObject file) {
        assertThrows(IOException.class, () -> decode(file));
    }

    private static JsonObject automaticFile() throws IOException {
        ProfileModel pad = gamepad();
        pad.touchInheritedUnbound = new TreeSet<>(pad.touchGamepadMappings.keySet());
        return file(encode(pad));
    }

    @Test public void automaticKeysSurviveAnExplicitUnbindAndAnUnrelatedChord() throws Exception {
        ProfileModel pad = gamepad();
        pad.touchInheritedUnbound = new TreeSet<>(pad.touchGamepadMappings.keySet());
        pad.setGamepadBinding("literal:35", UNBOUND);
        pad.setGamepadBinding("soft_left", (int) '#');
        pad.touchChords = new HashMap<>();
        pad.touchChords.put("soft_left", new int[]{'#', '*'});
        byte[] bytes = encode(pad);
        JsonObject file = file(bytes);
        assertEquals(3, file.get("version").getAsInt());
        assertFalse(file.getAsJsonObject("layout").has("automaticUnbound"));
        assertFalse(file.getAsJsonObject("layout").has("touchInheritedUnbound"));
        JsonArray slots = file.getAsJsonObject("bindings").getAsJsonArray("automaticUnbound");
        assertEquals(17, slots.size());
        int i = 0;
        for (String key : pad.touchInheritedUnbound) assertEquals(key, slots.get(i++).getAsString());

        TouchTemplate imported = TouchLayoutFile.decode(new ByteArrayInputStream(bytes));
        assertEquals(pad.touchInheritedUnbound, imported.source.touchInheritedUnbound);
        assertTrue(imported.source.isAutomaticallyUnbound("literal:42"));
        assertFalse(imported.source.isAutomaticallyUnbound("literal:35"));
        assertEquals(UNBOUND, (int) imported.source.touchGamepadMappings.get("literal:35"));
        assertArrayEquals(new int[]{'#', '*'}, imported.source.touchChords.get("soft_left"));
        assertArrayEquals(bytes, TouchLayoutFile.encode(imported));
    }

    @Test public void fullLegacyTablesRemainExplicitAndWriteVersionTwo() throws Exception {
        ProfileModel pad = gamepad();
        byte[] bytes = encode(pad);
        TouchTemplate empty = new TouchTemplate("ActionProfile", pad);
        empty.source.touchInheritedUnbound = Collections.emptySet();
        assertArrayEquals(bytes, TouchLayoutFile.encode(empty));
        JsonObject file = file(bytes);
        JsonObject bindings = file.getAsJsonObject("bindings");
        assertEquals(2, file.get("version").getAsInt());
        assertFalse(bindings.has("automaticUnbound"));
        for (int version : new int[]{2, 1}) {
            file.addProperty("version", version);
            if (version == 1) bindings.remove("touchChords");
            TouchTemplate imported = decode(file);
            assertFalse(imported.source.isAutomaticallyUnbound("literal:35"));
            assertArrayEquals(bytes, TouchLayoutFile.encode(imported));
            bindings.add("automaticUnbound", JsonParser.parseString("[\"literal:35\"]"));
            reject(file);
            bindings.remove("automaticUnbound");
        }
    }

    @Test public void onlyVersionThreeAcceptsTheExactField() throws Exception {
        JsonObject file = automaticFile();
        file.addProperty("version", 4);
        assertThrows(TouchLayoutFile.Unsupported.class, () -> decode(file));
        file.addProperty("version", "3");
        reject(file);
        file.addProperty("version", 3);
        JsonObject bindings = file.getAsJsonObject("bindings");
        JsonElement slots = bindings.remove("automaticUnbound");
        reject(file);
        bindings.add("touchInheritedUnbound", slots);
        reject(file);
        bindings.add("automaticUnbound", slots);
        reject(file);
    }

    @Test public void maskRequiresOneToNineteenSortedUniqueStrings() throws Exception {
        JsonObject file = automaticFile();
        JsonObject bindings = file.getAsJsonObject("bindings");
        assertEquals(19, decode(file).source.touchInheritedUnbound.size());
        bindings.getAsJsonArray("automaticUnbound").add("soft_right");
        reject(file);
        for (String invalid : new String[]{"null", "{}", "\"fire\"", "[]", "[35]", "[null]", "[true]",
                "[[\"fire\"]]", "[\"fire\",\"fire\"]", "[\"soft_left\",\"fire\"]"}) {
            bindings.add("automaticUnbound", JsonParser.parseString(invalid));
            reject(file);
        }
        bindings.add("automaticUnbound", JsonParser.parseString("[\"fire\"]"));
        assertEquals(Collections.singleton("fire"), decode(file).source.touchInheritedUnbound);
    }

    @Test public void maskRequiresAnEligibleUnboundMappingWithoutAChord() throws Exception {
        JsonObject file = automaticFile();
        JsonObject bindings = file.getAsJsonObject("bindings");
        JsonObject mappings = bindings.getAsJsonObject("touchGamepadMappings");
        mappings.addProperty("up", UNBOUND);
        mappings.addProperty("literal:-1", UNBOUND);
        for (String invalid : new String[]{"up", "literal:-1", "literal:035", "literal:10000", "unknown"}) {
            JsonArray slots = new JsonArray();
            slots.add(invalid);
            bindings.add("automaticUnbound", slots);
            reject(file);
        }
        bindings.add("automaticUnbound", JsonParser.parseString("[\"soft_left\"]"));
        mappings.remove("soft_left");
        reject(file);
        mappings.addProperty("soft_left", (int) '#');
        reject(file);
        mappings.addProperty("soft_left", UNBOUND);
        bindings.add("touchChords", JsonParser.parseString("{\"soft_left\":[35,42]}"));
        reject(file);
    }

    @Test public void nonGamepadLayoutsCannotCarryAMask() throws Exception {
        for (int layout : new int[]{TouchDeck.PHONE, TouchDeck.SPLIT, TouchDeck.SHARED_LEGACY}) {
            ProfileModel pad = gamepad();
            pad.touchLayout = layout;
            if (layout == TouchDeck.SHARED_LEGACY) {
                pad.legacyKeypad = new LegacyLayout();
                Arrays.fill(pad.legacyKeypad.origins, -1);
                Arrays.fill(pad.legacyKeypad.scales, 1f);
            }
            JsonObject file = file(encode(pad));
            file.addProperty("version", 3);
            file.getAsJsonObject("bindings").add("automaticUnbound", JsonParser.parseString("[\"literal:35\"]"));
            reject(file);
        }
    }
}
