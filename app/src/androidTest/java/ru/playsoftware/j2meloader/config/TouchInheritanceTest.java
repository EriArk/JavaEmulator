// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.*;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchInheritanceTest {
    private File root;

    @Before public void setup() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        root = Files.createTempDirectory(context.getCacheDir().toPath(), "touch-inheritance-").toFile();
    }

    @After public void cleanup() { remove(root); }

    private static void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        assertTrue(file.delete());
    }

    private ProfileModel open(String engine) throws Exception {
        ProfileModel p = ProfilesManager.openGameConfig(new File(root, "configs/" + engine));
        SharedProfiles.bindControls(p, PlatformControls.forEngine(engine));
        return p;
    }

    private static ProfileModel layout(int type) {
        ProfileModel p = new ProfileModel();
        p.touchLayout = type;
        p.touchOpacity = 76;
        return p;
    }

    private static TouchTemplate exchange(ProfileModel p) throws Exception {
        byte[] bytes = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", p));
        return TouchLayoutFile.decode(new ByteArrayInputStream(bytes));
    }

    private void choose(ProfileModel source, ProfileModel fallback) throws Exception {
        SharedProfiles.Catalog catalog = CONTROLS.read(root);
        if (fallback != null) catalog.defaults = CONTROLS.values(fallback);
        TouchTemplate t = exchange(source);
        SharedProfiles.Entry entry = CONTROLS.create(catalog, t.name, TouchTemplate.values(t.source));
        CONTROLS.selectTouchDefault(catalog, entry, t.controlSet);
        CONTROLS.write(root, catalog);
    }

    @Test public void portraitButtonDoesNotEraseLandscapePlacementOrRelabelExistingButtons() throws Exception {
        ProfileModel fallback = layout(TouchDeck.GAMEPAD);
        fallback.buttonGeometry = new HashMap<>();
        ButtonGeometry local = new ButtonGeometry();
        local.caption = "Local";
        local.hidden = true;
        local.width = 1.4f;
        fallback.buttonGeometry.put("wide:1:action_top", local);
        fallback.touchPlacements = new HashMap<>();
        TouchPlacement group = new TouchPlacement();
        group.x = .22f;
        fallback.touchPlacements.put("landscape:1:0", group);
        ProfileModel source = layout(TouchDeck.GAMEPAD);
        source.buttonGeometry = new HashMap<>();
        ButtonGeometry imported = new ButtonGeometry();
        imported.caption = "Five";
        imported.hidden = true;
        imported.height = 1.3f;
        source.buttonGeometry.put("tall:1:action_right", imported);
        choose(source, fallback);

        ProfileModel board = open("espboy");
        ButtonGeometry copied = board.buttonGeometry.get("tall:1:action_right");
        assertFalse(copied.hidden);
        assertNull(copied.caption);
        assertEquals(1.3f, copied.height, 0);
        ButtonGeometry retained = board.buttonGeometry.get("wide:1:action_top");
        assertEquals("Local", retained.caption);
        assertTrue(retained.hidden);
        assertEquals(1.4f, retained.width, 0);
        assertEquals(.22f, board.touchPlacements.get("landscape:1:0").x, 0);
        assertEquals("Five", open("java").buttonGeometry.get("tall:1:action_right").caption);
        assertTrue(ProfilesManager.saveConfig(board));
        assertEquals(TouchTemplate.values(board), TouchTemplate.values(open("espboy")));
    }

    @Test public void splitGroupOnlyKeepsWideButtonAndOtherPlacementMode() throws Exception {
        ProfileModel target = layout(TouchDeck.SPLIT);
        target.buttonGeometry = new HashMap<>();
        ButtonGeometry five = new ButtonGeometry();
        five.width = 1.25f;
        target.buttonGeometry.put("wide:3:literal:53", five);
        target.touchPlacements = new HashMap<>();
        target.touchPlacements.put("portrait:3:0:overlay", new TouchPlacement());
        target.touchPlacements.put("landscape:3:1", new TouchPlacement());
        ProfileModel source = layout(TouchDeck.SPLIT);
        source.touchPlacements = new HashMap<>();
        source.touchPlacements.put("portrait:3:0", new TouchPlacement());

        ProfileModel draft = exchange(source).draft(target);
        assertTrue(draft.buttonGeometry.containsKey("wide:3:literal:53"));
        assertEquals(3, draft.touchPlacements.size());
        TouchDeck deck = deck(draft, new ArrayList<>());
        for (int width : new int[]{360, 400, 558, 562, 800}) {
            deck.layout(width, 400);
            assertEquals(width > 560 ? 2 : 1, deck.groupCount());
            assertEquals(width > 560 ? "landscape:3:0" : "portrait:3:0", deck.placementId(0));
            assertEquals(width > 400 ? 1.25f : 1f, deck.geometry("literal:53").width, 0);
        }
        assertEquals(2, target.touchPlacements.size());
        assertEquals(1, target.buttonGeometry.size());
    }

    private static TouchDeck deck(ProfileModel p, List<Integer> pressed) {
        return new TouchDeck(p, 1, new TouchDeck.Sink() {
            public void press(int code) { pressed.add(code); }
            public void release(int code) { pressed.remove(Integer.valueOf(code)); }
            public void feedback() {}
            public void invalidate() {}
            public void repeat(int code) {}
        });
    }

    private static TouchDeck.Key key(TouchDeck deck, String id) {
        for (TouchDeck.Key key : deck.getKeys()) if (key.id.equals(id)) return key;
        throw new AssertionError(id);
    }

    private static void tap(TouchDeck deck, List<Integer> pressed, String slot, int expected) {
        TouchDeck.Key key = key(deck, slot);
        assertTrue(deck.down(0, key.bounds.centerX(), key.bounds.centerY()));
        assertEquals(slot, Collections.singletonList(expected), pressed);
        deck.up(0);
        assertTrue(pressed.isEmpty());
    }

    @Test public void systemButtonsUseTargetRolesWithBothShouldersAvailable() throws Exception {
        choose(layout(TouchDeck.GAMEPAD), null);
        for (String engine : new String[]{"gp32", "dingoo", "gameking"}) {
            ProfileModel game = open(engine);
            assertTrue(ProfilesManager.saveConfig(game));
            List<Integer> pressed = new ArrayList<>();
            TouchDeck deck = deck(open(engine), pressed);
            for (int[] size : new int[][]{{360,780}, {480,480}, {800,400}}) {
                deck.layout(size[0], size[1]);
                tap(deck, pressed, "soft_left", '7');
                tap(deck, pressed, "soft_right", '9');
                tap(deck, pressed, "action_bottom", -5);
                tap(deck, pressed, "action_right", -7);
                if (engine.equals("gp32")) {
                    tap(deck, pressed, "action_left", '*');
                    tap(deck, pressed, "action_top", '#');
                }
            }
        }
    }

    @Test public void foreignNativeDefaultKeepsTargetBindingsAfterGameReset() throws Exception {
        String a = "platform:playdate:-5", dock = "platform:playdate:55";
        ProfileModel fallback = layout(TouchDeck.PHONE);
        fallback.platformTouchMappings = new HashMap<>();
        fallback.platformTouchMappings.put(a, -7);
        fallback.platformTouchMappings.put(dock, ControllerInput.UNBOUND);
        fallback.touchChords = new HashMap<>();
        fallback.touchChords.put(a, new int[]{-7, -5});

        ProfileModel source = layout(TouchDeck.PHONE);
        source.platformControls = PlatformControls.forEngine("gp32");
        source.platformTouchMappings = new HashMap<>();
        source.platformTouchMappings.put("platform:gp32:-5", (int) '7');
        choose(source, fallback);

        ProfileModel game = open("playdate");
        TouchDeck deck = deck(game, new ArrayList<>());
        deck.layout(480, 480);
        assertArrayEquals(new int[]{-7, -5}, key(deck, a).codes);
        assertArrayEquals(new int[0], key(deck, dock).codes);
        assertEquals("Global default", CONTROLS.source(game, "platformTouchMappings", CONTROLS.read(root)));
        assertEquals(Integer.valueOf('7'), open("gp32").platformTouchMappings.get("platform:gp32:-5"));

        game.platformTouchMappings.put(dock, (int) '9');
        assertTrue(ProfilesManager.saveConfig(game));
        game = open("playdate");
        assertEquals(Integer.valueOf('9'), game.platformTouchMappings.get(dock));
        CONTROLS.clear(game, "platformTouchMappings", CONTROLS.read(root));
        assertFalse(game.sharedOverrides.has("platformTouchMappings"));
        ProfileModel copy = exchange(game).source;
        assertEquals(fallback.platformTouchMappings, copy.platformTouchMappings);
        assertArrayEquals(new int[]{-7, -5}, copy.touchChords.get(a));
    }

    @Test public void automaticGamepadKeepsPlaydateCrank() throws Exception {
        choose(layout(TouchDeck.GAMEPAD), null);
        ProfileModel game = open("playdate");
        assertEquals(76, game.touchOpacity);
        assertEquals(Integer.valueOf(TouchDeck.PHONE), game.touchLayout);
        assertEquals("Global default", CONTROLS.source(game, "touchLayout", CONTROLS.read(root)));
        List<Integer> pressed = new ArrayList<>();
        TouchDeck deck = deck(game, pressed);
        deck.layout(480, 480);
        tap(deck, pressed, "platform:playdate:55", '7');
        TouchDeck.Key dial = key(deck, "dial");
        assertTrue(deck.down(0, dial.bounds.right - 3, dial.bounds.centerY()));
        assertTrue(deck.isDialPointer(0));
        deck.cancel();
        assertFalse(deck.isDialPointer(0));
    }

    @Test public void unsupportedSecondStickIsNotShownWithoutItsActions() throws Exception {
        ProfileModel original = layout(TouchDeck.GAMEPAD);
        original.platformControls = PlatformControls.forEngine("zeebo");
        original.touchLeftStick = original.touchRightStick = true;
        original.touchGamepadMappings = new HashMap<>();
        original.touchGamepadMappings.put("stick:right/analog", 1);
        choose(original, null);
        for (String engine : new String[]{"java", "caanoo", "thumby_color"}) {
            ProfileModel game = open(engine);
            assertTrue(game.touchLeftStick);
            assertFalse(engine, game.touchRightStick);
            assertFalse(game.touchGamepadMappings.containsKey("stick:right/analog"));
        }
        ProfileModel same = open("zeebo");
        assertTrue(same.touchRightStick);
        assertEquals(Integer.valueOf(1), same.touchGamepadMappings.get("stick:right/analog"));
    }

    @Test public void localEditReopensAndFieldResetUsesTheCurrentDefault() throws Exception {
        ProfileModel old = open("gp32");
        old.screenWidth = 176;
        old.screenHeight = 220;
        old.vkFeedback = true;
        old.touchSize = 2;
        assertTrue(ProfilesManager.saveConfig(old));
        File save = new File(old.dir, "save.dat");
        byte[] marker = {3, 1, 4};
        Files.write(save.toPath(), marker);
        File config = new File(old.dir, "config.json");
        byte[] before = Files.readAllBytes(config.toPath());
        ProfileModel source = layout(TouchDeck.GAMEPAD);
        source.buttonGeometry = new HashMap<>();
        source.buttonGeometry.put("tall:1:action_right", new ButtonGeometry());
        source.buttonGeometry.put("wide:1:action_right", new ButtonGeometry());
        choose(source, null);
        assertArrayEquals(before, Files.readAllBytes(config.toPath()));

        ProfileModel game = open("gp32");
        GameEdits edits = new GameEdits(game, ProfilesManager.copy(game), () -> {});
        edits.draft.buttonGeometry.get("tall:1:action_right").width = 1.35f;
        assertTrue(edits.save(GameEdits.Scope.LAYOUT, edits.draft));
        assertFalse(edits.dirty(GameEdits.Scope.PAGE, edits.draft));
        game = open("gp32");
        assertEquals(1.35f, game.buttonGeometry.get("tall:1:action_right").width, 0);
        assertEquals(1f, game.buttonGeometry.get("wide:1:action_right").width, 0);
        assertFalse(game.sharedOverrides.has("touchGamepadMappings"));
        assertEquals(1f, open("dingoo").buttonGeometry.get("tall:1:action_right").width, 0);

        SharedProfiles.Catalog catalog = CONTROLS.read(root);
        SharedProfiles.Entry selected = CONTROLS.touchDefault(catalog);
        selected.values.getAsJsonObject("buttonGeometry").getAsJsonObject("tall:1:action_right")
                .addProperty("width", 1.15f);
        CONTROLS.write(root, catalog);
        assertEquals(1.35f, open("gp32").buttonGeometry.get("tall:1:action_right").width, 0);
        assertEquals(1.15f, open("dingoo").buttonGeometry.get("tall:1:action_right").width, 0);
        edits = new GameEdits(game, ProfilesManager.copy(game), () -> {});
        CONTROLS.clear(edits.draft, "buttonGeometry", catalog);
        assertTrue(edits.save(GameEdits.Scope.PAGE, edits.draft));
        game = open("gp32");
        assertEquals(1.15f, game.buttonGeometry.get("tall:1:action_right").width, 0);
        assertFalse(game.sharedOverrides.has("buttonGeometry"));
        assertEquals("gp32", exchange(game).controlSet);

        CONTROLS.selectTouchDefault(catalog, null, null);
        CONTROLS.write(root, catalog);
        game = open("gp32");
        assertEquals(Integer.valueOf(TouchDeck.PHONE), game.touchLayout);
        assertNull(game.buttonGeometry);
        assertEquals(2, game.touchSize);
        assertTrue(game.vkFeedback);
        assertEquals(176, game.screenWidth);
        assertEquals(220, game.screenHeight);
        assertArrayEquals(marker, Files.readAllBytes(save.toPath()));
    }

    @Test public void inactiveExtraRetainsItsChordButReusedIdDoesNotAcquireIt() throws Exception {
        ProfileModel target = layout(TouchDeck.GAMEPAD);
        ExtraTouchButton extra = new ExtraTouchButton();
        extra.code = '5';
        target.extraTouchButtons = new ArrayList<>(Collections.singletonList(extra));
        String id = "extra:" + extra.id;
        target.touchChords = new HashMap<>();
        target.touchChords.put(id, new int[]{'5','7'});
        ProfileModel source = layout(TouchDeck.PHONE);
        ProfileModel draft = exchange(source).draft(target);
        assertEquals(extra.id, draft.extraTouchButtons.get(0).id);
        draft.touchLayout = TouchDeck.GAMEPAD;
        assertArrayEquals(new int[]{'5','7'}, exchange(draft).source.touchChords.get(id));

        ExtraTouchButton replacement = new ExtraTouchButton();
        replacement.id = extra.id;
        replacement.code = '5';
        replacement.shape = "round";
        source.extraTouchButtons = new ArrayList<>(Collections.singletonList(replacement));
        draft = exchange(source).draft(target);
        assertFalse(draft.touchChords.containsKey(id));
        assertArrayEquals(new int[]{'5','7'}, target.touchChords.get(id));
    }

    @Test public void missingNamedBaseUsesSelectedDefaultUntilTheAssignmentReturns() throws Exception {
        choose(layout(TouchDeck.GAMEPAD), null);
        SharedProfiles.Catalog c = CONTROLS.read(root);
        SharedProfiles.Entry personal = CONTROLS.create(c, "Personal", CONTROLS.values(layout(TouchDeck.PHONE)));
        CONTROLS.write(root, c);
        ProfileModel game = open("espboy");
        CONTROLS.assign(game, personal.id, c);
        game.touchOpacity = 58;
        assertTrue(ProfilesManager.saveConfig(game));
        c.profiles.remove(personal);
        CONTROLS.write(root, c);
        game = open("espboy");
        assertEquals(Integer.valueOf(TouchDeck.GAMEPAD), game.touchLayout);
        assertEquals(Integer.valueOf(-5), game.touchGamepadMappings.get("action_bottom"));
        assertEquals("ActionProfile", CONTROLS.source(game, "touchLayout", c));
        assertEquals(58, game.touchOpacity);
        assertTrue(ProfilesManager.saveConfig(game));
        assertEquals("ActionProfile", game.sharedPortableName);
        c.profiles.add(personal);
        CONTROLS.write(root, c);
        game = open("espboy");
        assertEquals(personal.id, game.sharedProfileId);
        assertEquals(Integer.valueOf(TouchDeck.PHONE), game.touchLayout);
        assertEquals(58, game.touchOpacity);
    }

    @Test public void phoneVariantIsChosenBeforeMergingKeypadPositions() throws Exception {
        ProfileModel fallback = layout(TouchDeck.PHONE);
        fallback.buttonGeometry = new HashMap<>();
        fallback.buttonGeometry.put("tall:0:literal:53", new ButtonGeometry());
        fallback.buttonGeometry.put("wide:0:literal:53", new ButtonGeometry());
        fallback.touchPlacements = new HashMap<>();
        fallback.touchPlacements.put("portrait:0:0", new TouchPlacement());
        ProfileModel phone = layout(TouchDeck.PHONE);
        phone.buttonGeometry = new HashMap<>();
        ButtonGeometry five = new ButtonGeometry();
        five.width = 1.2f;
        phone.buttonGeometry.put("tall:0:literal:53", five);
        phone.touchPlacements = new HashMap<>();
        TouchPlacement pad = new TouchPlacement();
        pad.x = .34f;
        phone.touchPlacements.put("portrait:0:0", pad);
        choose(phone, fallback);
        ProfileModel target = open("wipi");
        assertTrue(target.forcePhoneKeypad);
        assertEquals(1.2f, target.buttonGeometry.get("tall:0:literal:53").width, 0);
        assertEquals(1f, target.buttonGeometry.get("wide:0:literal:53").width, 0);
        assertEquals(.34f, target.touchPlacements.get("portrait:0:0").x, 0);
    }

    @Test public void restoreKeepsDefaultLinkAcrossDecimalButtonPositions() throws Exception {
        ProfileModel source = layout(TouchDeck.PHONE);
        source.buttonGeometry = new HashMap<>();
        ButtonGeometry key = new ButtonGeometry();
        key.x = -.005729995f;
        key.y = -.375f;
        source.buttonGeometry.put("wide:0:literal:-7", key);
        choose(source, null);
        ProfileModel game = open("phone");
        CONTROLS.prepareSave(game);
        Gson gson = new Gson();
        String backup = gson.toJson(game);
        File destination = new File(root, "restore");
        assertTrue(destination.mkdir());
        CONTROLS.importCatalog(CONTROLS.read(root), destination);
        ProfileModel restored = gson.fromJson(backup, ProfileModel.class);
        CONTROLS.importPortable(restored, destination);
        assertNull(restored.sharedProfileId);
        assertEquals(1, CONTROLS.read(destination).profiles.size());

        // A real change still needs its own profile, reused across restored games.
        restored.sharedPortable.getAsJsonObject("buttonGeometry")
                .getAsJsonObject("wide:0:literal:-7").addProperty("x", -.006f);
        ProfileModel another = gson.fromJson(gson.toJson(restored), ProfileModel.class);
        CONTROLS.importPortable(restored, destination);
        CONTROLS.importPortable(another, destination);
        assertNotNull(restored.sharedProfileId);
        assertEquals(restored.sharedProfileId, another.sharedProfileId);
        assertEquals(2, CONTROLS.read(destination).profiles.size());
    }

    @Test public void portableGameKeepsTargetActionsAndFollowsAMatchingCatalog() throws Exception {
        ProfileModel source = layout(TouchDeck.GAMEPAD);
        source.touchGamepadMappings = new HashMap<>();
        source.touchGamepadMappings.put("action_bottom", (int)'7');
        choose(source, null);
        ProfileModel game = open("gp32");
        game.touchSize = 2;
        assertTrue(ProfilesManager.saveConfig(game));
        String exchange = new String(TouchLayoutFile.encode(new TouchTemplate("Export", game)), StandardCharsets.UTF_8);
        assertFalse(exchange.contains("touchControlSet"));
        SharedProfiles.Catalog catalog = CONTROLS.read(root);
        CONTROLS.touchDefault(catalog).values.addProperty("touchOpacity", 64);
        CONTROLS.write(root, catalog);
        File config = new File(game.dir, "config.json");
        byte[] before = Files.readAllBytes(config.toPath());
        String backup = new String(SharedProfiles.portableConfig(config), StandardCharsets.UTF_8);
        assertArrayEquals(before, Files.readAllBytes(config.toPath()));
        Gson gson = new Gson();
        ProfileModel restored = gson.fromJson(backup, ProfileModel.class);
        assertEquals(-5, restored.sharedPortable.getAsJsonObject("touchGamepadMappings")
                .get("action_bottom").getAsInt());
        assertEquals(64, restored.sharedPortable.get("touchOpacity").getAsInt());
        SharedProfiles.importPortable(restored, root);
        assertNull(restored.sharedProfileId);
        assertEquals(1, CONTROLS.read(root).profiles.size());

        File other = new File(root, "other");
        assertTrue(other.mkdir());
        restored = gson.fromJson(backup, ProfileModel.class);
        restored.dir = new File(other, "configs/renamed");
        assertTrue(restored.dir.mkdirs());
        SharedProfiles.importPortable(restored, other);
        SharedProfiles.resolve(restored, true);
        SharedProfiles.bindControls(restored, PlatformControls.forEngine("gp32"));
        assertEquals(Integer.valueOf(-5), restored.touchGamepadMappings.get("action_bottom"));
        assertEquals(2, restored.touchSize);
        assertEquals("gp32", CONTROLS.find(CONTROLS.read(other), restored.sharedProfileId).controlSet);
        assertNull(CONTROLS.read(other).touchDefaultId);
    }

    @Test public void openingSettingsDoesNotReplaceUnreadableGameWithTheSharedLayout() throws Exception {
        ProfileModel game = open("java");
        game.touchLayout = TouchDeck.SPLIT;
        game.splitDpadLeft = true;
        assertTrue(ProfilesManager.saveConfig(game));
        File config = new File(game.dir, "config.json");
        byte[] bytes = Files.readAllBytes(config.toPath());
        byte[] truncated = java.util.Arrays.copyOf(bytes, bytes.length / 2);
        Files.write(config.toPath(), truncated);
        choose(layout(TouchDeck.GAMEPAD), null);
        try {
            ProfilesManager.openGameConfig(game.dir);
            fail("Replaced an unreadable game configuration");
        } catch (IOException expected) {
            assertArrayEquals(truncated, Files.readAllBytes(config.toPath()));
        }
        Files.write(config.toPath(), bytes);
        ProfileModel recovered = open("java");
        assertEquals(Integer.valueOf(TouchDeck.SPLIT), recovered.touchLayout);
        assertTrue(recovered.splitDpadLeft);
    }
}
