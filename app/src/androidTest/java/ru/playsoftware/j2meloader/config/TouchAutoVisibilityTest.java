// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import androidx.test.core.app.ApplicationProvider;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ru.playsoftware.j2meloader.input.*;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;
import static ru.playsoftware.j2meloader.input.ControllerInput.UNBOUND;

/** Generated gamepads only. Check the actual buttons and their hit targets. */
public final class TouchAutoVisibilityTest implements TouchDeck.Sink {
    private static final String SWITCH = "literal:10000", HASH = "literal:35";
    private final ArrayList<Integer> events = new ArrayList<>();
    @Rule public final TemporaryFolder temp = new TemporaryFolder(
            ApplicationProvider.getApplicationContext().getCacheDir());

    @Override public void press(int code) { events.add(code); }
    @Override public void release(int code) { events.add(-code); }
    @Override public void repeat(int code) { fail(); }
    @Override public void feedback() {}
    @Override public void invalidate() {}

    private static SharedProfiles.Catalog catalog(ProfileModel pad, String engine) {
        pad.touchLayout = TouchDeck.GAMEPAD;
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry entry = CONTROLS.create(catalog, "Pad", CONTROLS.values(pad));
        CONTROLS.selectTouchDefault(catalog, entry, engine);
        return catalog;
    }

    private static ProfileModel inherit(SharedProfiles.Catalog catalog, String engine) {
        ProfileModel p = new ProfileModel();
        p.sharedSettings = true;
        p.platformControls = PlatformControls.forEngine(engine);
        assertNotNull(p.platformControls);
        CONTROLS.assign(p, null, catalog);
        return p;
    }

    private TouchDeck play(ProfileModel p) {
        TouchDeck deck = new TouchDeck(p, 1.5f, this);
        deck.layout(540, 846);
        return deck;
    }

    private static TouchDeck.Key find(TouchDeck deck, String slot) {
        for (TouchDeck.Key key : deck.getKeys()) if (slot.equals(key.id)) return key;
        return null;
    }

    private void tap(TouchDeck deck, String slot, int... expected) {
        TouchDeck.Key key = find(deck, slot);
        assertNotNull(slot, key);
        events.clear();
        assertTrue(slot, deck.down(1, key.bounds.centerX(), key.bounds.centerY()));
        assertTrue(deck.up(1));
        if (expected.length == 0) assertTrue(slot, events.isEmpty());
        else assertEquals(slot, Arrays.asList(expected[0], -expected[0]), events);
    }

    @Test public void onlyTheEditorExposesTheWholeAdaptedGamepad() {
        SharedProfiles.Catalog catalog = catalog(new ProfileModel(), "phone");
        for (String engine : new String[]{"espboy", "thumby_color"}) {
            ProfileModel p = inherit(catalog, engine);
            JsonObject before = CONTROLS.values(p);
            TouchDeck game = play(p);
            assertNull(find(game, SWITCH));
            TouchDeck editor = TouchDeck.forEditor(p, 1.5f, this);
            boolean esp = engine.equals("espboy");
            for (int[] size : new int[][]{{540,846}, {640,640}, {846,540}}) {
                game.layout(size[0], size[1]);
                editor.layout(size[0], size[1]);
                for (String slot : esp ? new String[]{"action_left","action_top",SWITCH}
                        : new String[]{"soft_left",SWITCH}) {
                    TouchDeck.Key key = find(editor, slot);
                    assertNotNull(slot, key);
                    assertNull(slot, find(game, slot));
                    assertTrue(game.editableKeys().stream().anyMatch(k -> slot.equals(k.id)));
                    float x = key.bounds.centerX(), y = key.bounds.centerY();
                    assertFalse(slot, game.containsKey(x,y));
                    assertFalse(slot, game.down(1,x,y));
                }
                tap(game, "soft_right", '9');
                tap(game, "action_bottom", -5);
                tap(game, "action_right", -7);
                if (esp) tap(game, "soft_left", '7');
                else {
                    tap(game, "action_left", '*');
                    tap(game, "action_top", '#');
                }
                tap(editor, SWITCH);
                assertEquals(12, editor.getKeys().stream().filter(k -> !k.isLayoutSwitch()
                        && k.id.startsWith("literal:") && k.codes.length == 0).count());
                tap(editor, SWITCH);
            }
            CONTROLS.capture(p);
            assertEquals(0, p.sharedOverrides.size());
            assertEquals(before, CONTROLS.values(p));
        }
    }

    @Test public void aNewBindingReopensItsLayerAndResetReturnsToActions() {
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        ProfileModel p = inherit(c, "espboy");
        TouchDeck game = play(p);
        assertNull(find(game, SWITCH));
        p.touchGamepadMappings.put("action_top", -5);
        p.touchGamepadMappings.put(HASH, (int)'7');
        game.layout(540,846);
        tap(game, "action_top", -5);
        assertNull(find(game, "action_left"));
        tap(game, SWITCH);
        tap(game, HASH, '7');
        assertNull(find(game, "literal:48"));
        CONTROLS.capture(p);
        assertTrue(p.sharedOverrides.has("touchGamepadMappings"));
        CONTROLS.clear(p, "touchGamepadMappings", c);
        game.layout(540,846);
        assertNull(find(game, SWITCH));
        assertNull(find(game, "action_top"));
        tap(game, "action_bottom", -5);

        ExtraTouchButton extra = new ExtraTouchButton();
        extra.code = UNBOUND;
        p.extraTouchButtons = new ArrayList<>();
        p.extraTouchButtons.add(extra);
        p.touchLeftStick = true;
        game.layout(540,846);
        assertNotNull(find(game, "stick:left"));
        tap(game, "extra:" + extra.id);
        extra.code = -7;
        game.layout(540,846);
        tap(game, "extra:" + extra.id, -7);
        assertNull(find(game, SWITCH));
    }

    @Test public void explicitSourceAndGameUnbindsStayReachable() {
        ProfileModel source = new ProfileModel();
        source.touchGamepadMappings = new HashMap<>();
        source.touchGamepadMappings.put("action_left", UNBOUND);
        source.touchGamepadMappings.put(HASH, UNBOUND);
        SharedProfiles.Catalog c = catalog(source, "phone");
        ProfileModel p = inherit(c, "espboy");
        TouchDeck game = play(p);
        tap(game, "action_left");
        assertNull(find(game, "action_top"));
        tap(game, SWITCH);
        tap(game, HASH);
        assertNull(find(game, "literal:48"));

        // The table is a single override, even when its values match the default.
        p.sharedOverrides.add("touchGamepadMappings", CONTROLS.values(p).get("touchGamepadMappings"));
        CONTROLS.assign(p, null, c);
        game = play(p);
        tap(game, "action_top");
        tap(game, SWITCH);
        tap(game, "literal:48");
        p.touchGamepadMappings.clear();
        CONTROLS.capture(p);
        CONTROLS.assign(p, null, c);
        assertTrue(p.touchGamepadMappings.isEmpty());
        assertNotNull(find(play(p), SWITCH));
        p.touchGamepadMappings = null;
        CONTROLS.capture(p);
        CONTROLS.assign(p, null, c);
        assertNull(p.touchGamepadMappings);
        assertNotNull(find(play(p), SWITCH));
    }

    @Test public void matchingNamedAndLegacyLayoutsKeepIdenticalUnboundTables() {
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        ProfileModel game = inherit(c, "thumby_color");
        assertNull(find(play(game), "soft_left"));
        SharedProfiles.Entry saved = CONTROLS.create(c, "Custom", CONTROLS.values(game));
        saved.controlSet = "thumby_color";
        CONTROLS.assign(game, saved.id, c);
        tap(play(game), "soft_left");
        CONTROLS.assign(game, null, c);
        assertNull(find(play(game), "soft_left"));
        CONTROLS.selectTouchDefault(c, saved, saved.controlSet);
        CONTROLS.assign(game, null, c);
        tap(play(game), "soft_left");
        assertNotNull(find(play(game), SWITCH));
        ProfileModel legacy = new ProfileModel();
        legacy.platformControls = game.platformControls;
        CONTROLS.applyValues(legacy, saved.values);
        CONTROLS.assign(legacy, null, catalog(new ProfileModel(), "phone"));
        tap(play(legacy), "soft_left");
        assertNotNull(find(play(legacy), SWITCH));
    }

    @Test public void tryingANamedProfileAndUndoingItKeepsEachVisibilityChoice() {
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        ProfileModel live = inherit(c, "thumby_color");
        SharedProfiles.Entry named = CONTROLS.create(c, "Personal", CONTROLS.values(live));
        named.controlSet = "thumby_color";
        ProfileModel draft = ProfilesManager.copy(live);
        CONTROLS.assign(draft, named.id, c);
        ProfilesManager.beginPreview(live);
        ProfilesManager.copyInto(draft, live);
        tap(play(live), "soft_left");
        ProfilesManager.undoPreview(live);
        assertNull(find(play(live), "soft_left"));
    }

    @Test public void reopeningRecomputesVisibilityWithoutChangingTheFiles() throws Exception {
        File root = temp.getRoot(), dir = new File(root, "configs/espboy-test");
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        CONTROLS.write(root, c);
        byte[] catalog = Files.readAllBytes(new File(root, CONTROLS.FILE).toPath());
        ProfileModel game = ProfilesManager.loadGameConfig(dir);
        SharedProfiles.bindControls(game, PlatformControls.forEngine("espboy"));
        assertNull(find(play(game), SWITCH));
        game.touchOpacity = 44;
        assertTrue(ProfilesManager.saveConfig(game));
        byte[] config = Files.readAllBytes(new File(dir, "config.json").toPath());
        assertFalse(new Gson().toJson(game).contains("automaticUnbound"));
        game = ProfilesManager.loadGameConfig(dir);
        SharedProfiles.bindControls(game, PlatformControls.forEngine("espboy"));
        assertEquals(44, game.touchOpacity);
        assertEquals(1, game.sharedOverrides.size());
        assertNull(find(play(game), SWITCH));
        assertArrayEquals(config, Files.readAllBytes(new File(dir, "config.json").toPath()));
        assertArrayEquals(catalog, Files.readAllBytes(new File(root, CONTROLS.FILE).toPath()));
    }

    private static TouchTemplate exchange(ProfileModel p) throws Exception {
        byte[] file = TouchLayoutFile.encode(new TouchTemplate("Board", p));
        return TouchLayoutFile.decode(new java.io.ByteArrayInputStream(file));
    }

    private void checkLayer(ProfileModel p, boolean restored) {
        TouchDeck deck = play(p);
        if (!restored) {
            assertNull(find(deck, SWITCH));
            return;
        }
        tap(deck, SWITCH);
        tap(deck, HASH);
        assertNull(find(deck, "literal:48"));
    }

    @Test public void transferAdaptedLayoutsThroughFileNamedAndGlobalProfiles() throws Exception {
        for (boolean restore : new boolean[]{false, true}) {
            ProfileModel color = inherit(catalog(new ProfileModel(), "phone"), "thumby_color");
            if (restore) color.setGamepadBinding(HASH, UNBOUND);
            color.setGamepadBinding("soft_left", (int)'#');
            color.touchChords = new HashMap<>();
            color.touchChords.put("soft_left", new int[]{'#', '*'});
            checkLayer(color, restore);
            TouchTemplate imported = exchange(color);
            ProfileModel target = inherit(catalog(new ProfileModel(), "phone"), "thumby_color");
            if (!restore) target.setGamepadBinding(HASH, UNBOUND);
            ProfileModel draft = imported.draft(target);
            checkLayer(draft, restore);
            TouchTemplate.apply(draft, target);
            checkLayer(target, restore);
            assertArrayEquals(new int[]{35, 42}, find(play(target), "soft_left").codes);

            for (boolean fromGame : new boolean[]{true, false}) {
                File root = temp.newFolder();
                SharedProfiles.Catalog profiles = new SharedProfiles.Catalog();
                JsonObject values = fromGame ? CONTROLS.profileValues(ProfilesManager.copy(color))
                        : CONTROLS.layoutValues(imported.source);
                SharedProfiles.Entry entry = CONTROLS.create(profiles, "Board", values);
                CONTROLS.selectTouchDefault(profiles, entry, "thumby_color");
                CONTROLS.write(root, profiles);
                profiles = CONTROLS.read(root);
                ProfileModel linked = inherit(profiles, "thumby_color");
                checkLayer(linked, restore);
                assertEquals(0, linked.sharedOverrides.size());
                CONTROLS.assign(linked, entry.id, profiles);
                checkLayer(linked, restore);
                assertArrayEquals(new int[]{35, 42}, find(play(linked), "soft_left").codes);
                ProfileModel esp = inherit(profiles, "espboy");
                checkLayer(esp, restore);
                tap(play(esp), "soft_left", '7');
                assertNull(find(play(esp), "action_top"));
                assertNull(esp.touchChords);
            }
        }
    }

    @Test public void unmarkedLegacyTemplateReplacesAHiddenTargetAndPreviewCanUndo() throws Exception {
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        ProfileModel game = inherit(c, "thumby_color");
        ProfileModel old = new ProfileModel();
        old.platformControls = game.platformControls;
        CONTROLS.applyValues(old, CONTROLS.values(game));
        TouchTemplate explicit = exchange(old);
        ProfileModel draft = explicit.draft(game);
        assertNotNull(find(play(draft), SWITCH));
        TouchTemplate.apply(draft, game);
        assertNotNull(find(play(game), SWITCH));
        CONTROLS.clear(game, null, c);
        assertNull(find(play(game), SWITCH));

        SharedProfiles.Entry saved = CONTROLS.create(c, "Sparse", CONTROLS.profileValues(game));
        ProfileModel full = inherit(new SharedProfiles.Catalog(), "thumby_color");
        CONTROLS.applyValues(full, CONTROLS.values(old));
        ProfilesManager.beginPreview(full);
        CONTROLS.assign(game, saved.id, c);
        ProfilesManager.copyInto(game, full);
        checkLayer(full, false);
        ProfilesManager.undoPreview(full);
        assertNotNull(find(play(full), SWITCH));
    }

    @Test public void portableDefinitionAndCatalogRestoreTheSameAutomaticSlots() throws Exception {
        File root = temp.newFolder();
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        CONTROLS.write(root, c);
        ProfileModel p = openColor(new File(root, "configs/portable"));
        assertTrue(ProfilesManager.saveConfig(p));
        assertEquals(0, p.sharedOverrides.size());
        File copied = temp.newFolder();
        CONTROLS.importPortable(p, copied);
        SharedProfiles.Catalog restored = CONTROLS.read(copied);
        assertEquals(1, restored.profiles.size());
        CONTROLS.assign(p, p.sharedProfileId, restored);
        checkLayer(p, false);
        assertNull(find(play(p), "soft_left"));
        File other = temp.newFolder();
        CONTROLS.importCatalog(restored, other);
        SharedProfiles.Catalog reread = CONTROLS.read(other);
        CONTROLS.assign(p, reread.profiles.get(0).id, reread);
        checkLayer(p, false);
    }

    private ProfileModel openColor(File dir) throws Exception {
        ProfileModel game = ProfilesManager.loadGameConfig(dir);
        SharedProfiles.bindControls(game, PlatformControls.forEngine("thumby_color"));
        return game;
    }

    @Test public void assigningOneChordDoesNotExposeAnEmptyLayer() throws Exception {
        File root = temp.getRoot(), dir = new File(root, "configs/color-chord");
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        CONTROLS.write(root, c);
        ProfileModel live = openColor(dir);
        GameEdits edit = new GameEdits(live, ProfilesManager.copy(live), () -> {});
        edit.draft.setGamepadBinding("soft_left", (int)'#');
        edit.draft.touchChords = new HashMap<>();
        edit.draft.touchChords.put("soft_left", new int[]{'#', '*'});
        assertTrue(edit.save(GameEdits.Scope.LAYOUT, edit.draft));
        for (ProfileModel p : new ProfileModel[]{live, openColor(dir)}) {
            TouchDeck deck = play(p);
            assertNull(find(deck, SWITCH));
            TouchDeck.Key key = find(deck, "soft_left");
            assertNotNull(key);
            events.clear();
            assertTrue(deck.down(1, key.bounds.centerX(), key.bounds.centerY()));
            assertTrue(deck.up(1));
            assertEquals(Arrays.asList(35, 42, -42, -35), events);
            assertFalse(TouchTemplate.values(p).has("touchInheritedUnbound"));
        }
        assertTrue(edit.undoLast());
        for (ProfileModel p : new ProfileModel[]{live, openColor(dir)}) {
            assertNull(p.touchInheritedUnbound);
            assertNull(find(play(p), SWITCH));
            assertNull(find(play(p), "soft_left"));
        }
    }

    @Test public void choosingUnboundOnAnAutomaticSlotRestoresOnlyThatSlot() throws Exception {
        File root = temp.getRoot(), dir = new File(root, "configs/color-restore");
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        CONTROLS.write(root, c);
        ProfileModel live = openColor(dir);
        GameEdits edit = new GameEdits(live, ProfilesManager.copy(live), () -> {});
        edit.draft.setGamepadBinding("soft_left", UNBOUND);
        assertTrue(edit.dirty(GameEdits.Scope.LAYOUT, edit.draft));
        assertTrue(edit.save(GameEdits.Scope.LAYOUT, edit.draft));
        ProfileModel reopened = openColor(dir);
        for (ProfileModel p : new ProfileModel[]{live, reopened}) {
            assertTrue(p.sharedOverrides.has("touchGamepadMappings"));
            tap(play(p), "soft_left");
            assertNull(find(play(p), SWITCH));
        }
        CONTROLS.clear(reopened, "touchOpacity", c);
        tap(play(reopened), "soft_left");
        CONTROLS.clear(reopened, null, c);
        assertTrue(ProfilesManager.saveConfig(reopened));
        assertNull(find(play(openColor(dir)), "soft_left"));
        assertNull(openColor(dir).touchInheritedUnbound);
    }

    @Test public void savingNewButtonsFromALayoutDraftSurvivesRestartAndReset() throws Exception {
        File root = temp.getRoot(), dir = new File(root, "configs/espboy-edit");
        SharedProfiles.Catalog c = catalog(new ProfileModel(), "phone");
        CONTROLS.write(root, c);
        ProfileModel live = ProfilesManager.loadGameConfig(dir);
        SharedProfiles.bindControls(live, PlatformControls.forEngine("espboy"));
        assertNull(find(play(live), SWITCH));
        GameEdits edit = new GameEdits(live, ProfilesManager.copy(live), () -> {});
        edit.draft.setGamepadBinding("action_left", -7);
        edit.draft.setGamepadBinding(HASH, (int)'9');
        assertTrue(edit.save(GameEdits.Scope.LAYOUT, edit.draft));
        ProfileModel reopened = ProfilesManager.loadGameConfig(dir);
        SharedProfiles.bindControls(reopened, PlatformControls.forEngine("espboy"));
        for (ProfileModel p : new ProfileModel[]{live, reopened}) {
            TouchDeck game = play(p);
            tap(game, "action_left", -7);
            assertNull(find(game, "action_top"));
            tap(game, SWITCH);
            tap(game, HASH, '9');
            assertNull(find(game, "literal:48"));
        }
        CONTROLS.clear(reopened, "touchGamepadMappings", c);
        assertTrue(ProfilesManager.saveConfig(reopened));
        reopened = ProfilesManager.loadGameConfig(dir);
        SharedProfiles.bindControls(reopened, PlatformControls.forEngine("espboy"));
        assertNull(find(play(reopened), SWITCH));
        assertNull(find(play(reopened), "action_left"));
    }
}
