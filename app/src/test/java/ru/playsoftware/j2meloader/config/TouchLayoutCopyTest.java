// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import java.util.HashMap;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.TouchDeck;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.GameEdits.Scope.LAYOUT;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchLayoutCopyTest {
    @Test public void identicalCopySurvivesChangesToTheLinkedLayout() {
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchVisibility = 0;
        pad.touchOpacity = 59;
        pad.touchGamepadMappings = new HashMap<>();
        pad.touchGamepadMappings.put("action_bottom", (int) '3');
        TouchTemplate template = new TouchTemplate("ActionProfile", pad);
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry base = CONTROLS.create(catalog, template.name, TouchTemplate.values(template.source));
        ProfileModel game = new ProfileModel();
        game.sharedSettings = true;
        CONTROLS.assign(game, base.id, catalog);
        GameEdits edits = new GameEdits(game, ProfilesManager.copy(game), () -> {});
        ProfileModel editor = ProfilesManager.copy(edits.draft);

        TouchTemplate.apply(template.draft(editor), editor);
        assertEquals(TouchTemplate.values(game), TouchTemplate.values(editor));
        assertTrue(edits.dirty(LAYOUT, editor));
        assertFalse(edits.dirty(GameEdits.Scope.PAGE, edits.draft));
        assertEquals(0, game.sharedOverrides.size());

        ProfileModel saved = edits.candidate(LAYOUT, editor);
        assertTrue(saved.sharedOverrides.get("extraTouchButtons").isJsonNull());
        assertFalse(saved.sharedOverrides.has("platformTouchMappings"));
        assertFalse(saved.sharedOverrides.has("legacyKeypad"));
        assertFalse(saved.sharedOverrides.has("dockGameBar"));
        base.values.addProperty("touchOpacity", 77);
        base.values.getAsJsonObject("touchGamepadMappings").addProperty("action_bottom", (int) '4');
        base.values.addProperty("compactGameBar", true);
        base.values.addProperty("VirtualKeyboardFeedback", true);
        CONTROLS.assign(saved, saved.sharedProfileId, catalog);
        assertEquals(base.id, saved.sharedProfileId);
        assertEquals(59, saved.touchOpacity);
        assertEquals(Integer.valueOf('3'), saved.touchGamepadMappings.get("action_bottom"));
        assertTrue(saved.compactGameBar);
        assertTrue(saved.vkFeedback);
    }

    @Test public void recoveredEditorKeepsOnlyTheCopiedLayoutOverrides() {
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchOpacity = 59;
        pad.touchVisibility = 0;
        TouchTemplate template = new TouchTemplate("ActionProfile", pad);
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry base = CONTROLS.create(catalog, template.name, TouchTemplate.values(template.source));
        ProfileModel game = new ProfileModel();
        game.sharedSettings = true;
        CONTROLS.assign(game, base.id, catalog);
        GameEdits edits = new GameEdits(game, ProfilesManager.copy(game), () -> {});
        ProfileModel editor = ProfilesManager.copy(edits.draft);
        TouchTemplate.apply(template.draft(editor), editor);
        // Simulate unrelated changes captured in the serialized dialog state.
        editor.vkFeedback = true;
        editor.sharedOverrides.addProperty("VirtualKeyboardFeedback", true);
        com.google.gson.Gson json = new com.google.gson.Gson();
        ProfileModel restored = json.fromJson(json.toJson(editor), ProfileModel.class);
        ProfileModel reopened = ProfilesManager.copy(edits.draft);
        edits.restoreLayoutDraft(restored, reopened);

        assertTrue(edits.dirty(LAYOUT, reopened));
        assertFalse(edits.dirty(GameEdits.Scope.PAGE, edits.draft));
        assertTrue(reopened.sharedOverrides.get("extraTouchButtons").isJsonNull());
        assertFalse(reopened.sharedOverrides.has("VirtualKeyboardFeedback"));
        assertFalse(reopened.sharedOverrides.has("compactGameBar"));
        assertFalse(reopened.vkFeedback);
        reopened.touchSize = 2;
        ProfileModel saved = edits.candidate(LAYOUT, reopened);
        base.values.addProperty("touchOpacity", 77);
        CONTROLS.assign(saved, base.id, catalog);
        assertEquals(59, saved.touchOpacity);
        assertEquals(2, saved.touchSize);
        assertFalse(saved.vkFeedback);
    }

    @Test public void ordinarySizeEditLeavesOtherFieldsInheritedAndParentChangesPending() {
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        catalog.defaults.addProperty("touchOpacity", 59);
        ProfileModel game = new ProfileModel();
        game.sharedSettings = true;
        CONTROLS.assign(game, null, catalog);
        GameEdits edits = new GameEdits(game, ProfilesManager.copy(game), () -> {});
        edits.draft.vkFeedback = true;
        CONTROLS.capture(edits.draft);
        ProfileModel editor = ProfilesManager.copy(edits.draft);
        assertFalse(edits.dirty(LAYOUT, editor));
        editor.touchSize = 2;
        ProfileModel saved = edits.candidate(LAYOUT, editor);
        catalog.defaults.addProperty("touchOpacity", 77);
        CONTROLS.assign(saved, null, catalog);
        assertEquals(2, saved.touchSize);
        assertEquals(77, saved.touchOpacity);
        assertFalse(saved.vkFeedback);
        assertTrue(edits.draft.vkFeedback);
        assertEquals(1, saved.sharedOverrides.size());
    }
}
