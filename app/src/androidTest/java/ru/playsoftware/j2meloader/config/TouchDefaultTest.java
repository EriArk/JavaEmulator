// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import ru.playsoftware.j2meloader.input.*;
import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchDefaultTest {
    private File root;

    @Before public void setup() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        root = Files.createTempDirectory(context.getCacheDir().toPath(),"touch-default-").toFile();
    }
    @After public void cleanup() { remove(root); }
    private void remove(File f) {
        File[] files = f.listFiles();
        if (files != null) for (File child : files) remove(child);
        assertTrue(f.delete());
    }
    private ProfileModel open(String engine) throws Exception {
        ProfileModel p = ProfilesManager.openGameConfig(new File(root,"configs/" + engine + "-test"));
        SharedProfiles.bindControls(p,PlatformControls.forEngine(engine));
        return p;
    }
    private SharedProfiles.Entry choose(SharedProfiles.Catalog c, TouchTemplate t) throws Exception {
        SharedProfiles.Entry e = CONTROLS.create(c,t.name,TouchTemplate.values(t.source));
        CONTROLS.selectTouchDefault(c,e,t.controlSet);
        CONTROLS.write(root,c);
        return e;
    }
    @Test public void justSavedProfileCanBecomeDefaultBeforeClosingTheImport() throws Exception {
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.buttonGeometry = new HashMap<>();
        ButtonGeometry button = new ButtonGeometry();
        button.x = -.02f;
        button.y = .09f;
        button.caption = "Eight";
        pad.buttonGeometry.put("tall:1:action_bottom", button);
        TouchTemplate layout = TouchLayoutFile.decode(new ByteArrayInputStream(
                TouchLayoutFile.encode(new TouchTemplate("ActionProfile", pad))));
        SharedProfiles.Catalog first = CONTROLS.read(root);
        SharedProfiles.Entry saved = CONTROLS.create(first, layout.name, TouchTemplate.values(layout.source));
        saved.controlSet = layout.controlSet;
        CONTROLS.write(root, first);

        // The confirmation reopens the catalog while the dialog holds the in-memory entry.
        SharedProfiles.Catalog current = CONTROLS.read(root);
        SharedProfiles.Entry selected = CONTROLS.find(current, saved.id);
        assertTrue(saved.sameDefinition(selected));
        CONTROLS.selectTouchDefault(current, selected, layout.controlSet);
        CONTROLS.write(root, current);
        assertEquals(saved.id, CONTROLS.read(root).touchDefaultId);
        assertEquals(-.02f, open("espboy").buttonGeometry.get("tall:1:action_bottom").x, 0f);

        assertFalse(saved.sameDefinition(null));
        selected.controlSet = "espboy";
        assertFalse(saved.sameDefinition(selected));
        selected.controlSet = saved.controlSet;
        selected.name = "Changed";
        assertFalse(saved.sameDefinition(selected));
        selected.name = saved.name;
        selected.values.getAsJsonObject("buttonGeometry").getAsJsonObject("tall:1:action_bottom")
                .addProperty("x", Math.nextUp(button.x));
        assertFalse(saved.sameDefinition(selected));
    }

    @Test public void importedPadAdaptsAtLaunchAndKeepsExceptionsAfterRestart() throws Exception {
        SharedProfiles.Catalog c = CONTROLS.read(root);
        c.defaults.addProperty("touchOpacity",79);
        SharedProfiles.Entry own = CONTROLS.create(c,"Personal",c.defaults);
        CONTROLS.write(root,c);
        ProfileModel pinned = open("arduboy");
        CONTROLS.assign(pinned,own.id,c);
        assertTrue(ProfilesManager.saveConfig(pinned));
        ProfileModel before = open("espboy");
        before.touchSize = 2;
        assertTrue(ProfilesManager.saveConfig(before));

        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchOpacity = 88;
        pad.touchGamepadMappings = new HashMap<>();
        pad.touchGamepadMappings.put("action_bottom",(int)'8');
        pad.extraTouchButtons = new ArrayList<>(Collections.singletonList(new ExtraTouchButton()));
        pad.buttonGeometry = new HashMap<>();
        pad.touchPlacements = new HashMap<>();
        for (int i = 0; i < 2; i++) {
            ButtonGeometry g = new ButtonGeometry();
            g.x = i == 0 ? -.12f : .09f;
            g.caption = "Eight";
            pad.buttonGeometry.put((i == 0 ? "tall:" : "wide:") + "1:action_bottom",g);
            TouchPlacement group = new TouchPlacement();
            group.x = i == 0 ? .25f : .75f;
            pad.touchPlacements.put((i == 0 ? "portrait:" : "landscape:") + "1:0",group);
        }
        byte[] file = TouchLayoutFile.encode(new TouchTemplate("ActionProfile",pad));
        TouchTemplate imported = TouchLayoutFile.decode(new ByteArrayInputStream(file));
        SharedProfiles.Entry entry = choose(c,imported);
        ProfileModel phone = open("java");
        assertEquals((Integer)(int)'8',phone.touchGamepadMappings.get("action_bottom"));
        assertEquals(1,phone.extraTouchButtons.size());
        assertEquals("Eight",phone.buttonGeometry.get("tall:1:action_bottom").caption);
        for (String engine : new String[]{"espboy","thumby_color"}) {
            ProfileModel game = open(engine);
            assertEquals((Integer)TouchDeck.GAMEPAD,game.touchLayout);
            assertEquals(88,game.touchOpacity);
            assertEquals((Integer)(-5),game.touchGamepadMappings.get("action_bottom"));
            assertEquals((Integer)(-7),game.touchGamepadMappings.get("action_right"));
            assertEquals((Integer)(int)'9',game.touchGamepadMappings.get("soft_right"));
            assertEquals((Integer)(engine.equals("espboy") ? (int)'7' : ControllerInput.UNBOUND),
                    game.touchGamepadMappings.get("soft_left"));
            if (engine.equals("thumby_color")) {
                assertEquals((Integer)(int)'*',game.touchGamepadMappings.get("action_left"));
                assertEquals((Integer)(int)'#',game.touchGamepadMappings.get("action_top"));
            } else assertEquals((Integer)ControllerInput.UNBOUND,game.touchGamepadMappings.get("action_left"));
            assertTrue(game.extraTouchButtons == null || game.extraTouchButtons.isEmpty());
            assertNull(game.buttonGeometry.get("wide:1:action_bottom").caption);
            assertEquals(-.12f,game.buttonGeometry.get("tall:1:action_bottom").x,0f);
            assertEquals(.09f,game.buttonGeometry.get("wide:1:action_bottom").x,0f);
            assertEquals(.25f,game.touchPlacements.get("portrait:1:0").x,0f);
            assertEquals(.75f,game.touchPlacements.get("landscape:1:0").x,0f);
            assertTrue(ProfilesManager.saveConfig(game));
            assertFalse(game.sharedOverrides.has("touchGamepadMappings"));
        }
        assertEquals(2,open("espboy").touchSize);
        ProfileModel local = open("espboy");
        local.touchOpacity = 45;
        assertTrue(ProfilesManager.saveConfig(local));
        entry.name = "Renamed";
        entry.values.addProperty("touchOpacity",62);
        CONTROLS.write(root,c);
        assertEquals(45,open("espboy").touchOpacity);
        assertEquals(62,open("thumby_color").touchOpacity);
        assertEquals(79,open("arduboy").touchOpacity);
        assertEquals(own.id,open("arduboy").sharedProfileId);
        local = open("espboy");
        CONTROLS.clear(local,"touchOpacity",c);
        assertEquals(62,local.touchOpacity);
        assertTrue(ProfilesManager.saveConfig(local));
        CONTROLS.selectTouchDefault(c,null,null);
        CONTROLS.write(root,c);
        assertEquals(79,open("espboy").touchOpacity);
        assertEquals(2,open("espboy").touchSize);
        assertEquals((Integer)TouchDeck.PHONE,open("thumby_color").touchLayout);
        assertEquals(2,CONTROLS.read(root).profiles.size());
    }

    @Test public void explicitGameCopySurvivesDefaultReplacementAndMergedCatalog() throws Exception {
        SharedProfiles.Catalog c = CONTROLS.read(root);
        ProfileModel pad = new ProfileModel();
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchOpacity = 50;
        choose(c,new TouchTemplate("First",pad));
        ProfileModel local = open("espboy");
        TouchTemplate.apply(ProfilesManager.copy(local),local);
        assertTrue(ProfilesManager.saveConfig(local));
        pad.touchLayout = TouchDeck.PHONE;
        pad.touchOpacity = 80;
        SharedProfiles.Entry second = choose(c,new TouchTemplate("Second",pad));
        assertEquals((Integer)TouchDeck.GAMEPAD,open("espboy").touchLayout);
        assertEquals(50,open("espboy").touchOpacity);
        assertEquals(80,open("thumby_color").touchOpacity);
        File existing = new File(root,"another");
        assertTrue(existing.mkdir());
        SharedProfiles.Catalog other = new SharedProfiles.Catalog();
        SharedProfiles.Entry own = CONTROLS.create(other,"First",CONTROLS.values(pad));
        CONTROLS.selectTouchDefault(other,own,"phone");
        CONTROLS.write(existing,other);
        CONTROLS.importCatalog(CONTROLS.read(root),existing);
        SharedProfiles.Catalog merged = CONTROLS.read(existing);
        assertEquals(own.id,merged.touchDefaultId);
        assertEquals(3,merged.profiles.size());
        assertEquals("phone",CONTROLS.find(merged,second.id).controlSet);
    }

    @Test public void nativeProfileUsesOnlyCommonRolesAndDeletionRestoresFallback() throws Exception {
        ProfileModel source = open("gp32");
        source.buttonGeometry = new HashMap<>();
        for (int code : new int[]{-5,'7'}) source.buttonGeometry.put(
                "wide:0:platform:gp32:platform:gp32:" + code,new ButtonGeometry());
        SharedProfiles.Catalog c = CONTROLS.read(root);
        SharedProfiles.Entry e = choose(c,new TouchTemplate("Buttons",source));
        ProfileModel target = open("thumby_color");
        assertEquals(Collections.singleton("wide:0:platform:thumby_color:platform:thumby_color:-5"),
                target.buttonGeometry.keySet());
        assertNull(open("java").buttonGeometry);
        c.profiles.remove(e);
        CONTROLS.write(root,c);
        assertNull(CONTROLS.read(root).touchDefaultId);
        assertNull(open("thumby_color").buttonGeometry);
    }

    @Test public void incompatibleKeypadKeepsNativeActionsAndCatalogRestorePreservesSelection() throws Exception {
        ProfileModel source = open("java");
        source.touchLayout = TouchDeck.SPLIT;
        source.touchOpacity = 76;
        SharedProfiles.Catalog c = CONTROLS.read(root);
        SharedProfiles.Entry entry = choose(c,new TouchTemplate("Split",source));
        ProfileModel nativeGame = open("espboy");
        assertEquals((Integer)TouchDeck.PHONE,nativeGame.touchLayout);
        assertFalse(nativeGame.forcePhoneKeypad);
        assertEquals(76,nativeGame.touchOpacity);
        assertEquals("Global default",CONTROLS.source(nativeGame,"touchLayout",c));
        assertEquals("Split",CONTROLS.source(nativeGame,"touchOpacity",c));
        assertEquals("Split",CONTROLS.source(open("java"),"touchLayout",c));
        File other = new File(root,"restored");
        assertTrue(other.mkdir());
        CONTROLS.importCatalog(CONTROLS.read(root),other);
        assertEquals(entry.id,CONTROLS.read(other).touchDefaultId);
        assertEquals("phone",CONTROLS.touchDefault(CONTROLS.read(other)).controlSet);
        assertEquals((Integer)TouchDeck.SPLIT,open("java").touchLayout);
    }

    private static ProfileModel pad(int opacity) {
        ProfileModel model = new ProfileModel();
        model.touchLayout = TouchDeck.GAMEPAD;
        model.touchVisibility = 0;
        model.touchOpacity = opacity;
        return model;
    }

    @Test public void clearingAndReselectingAnImportPreservesExplicitEmptyOverrides() throws Exception {
        SharedProfiles.Catalog catalog = CONTROLS.read(root);
        catalog.defaults.addProperty("touchOpacity", 68);
        catalog.defaults.addProperty("touchLayout", TouchDeck.PHONE);
        byte[] layout = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", pad(83)));
        SharedProfiles.Entry action = choose(catalog, TouchLayoutFile.decode(new ByteArrayInputStream(layout)));

        ProfileModel base = pad(59);
        base.touchGamepadMappings = new HashMap<>();
        base.touchGamepadMappings.put("action_bottom", (int)'3');
        base.extraTouchButtons = new ArrayList<>(Collections.singletonList(new ExtraTouchButton()));
        SharedProfiles.Entry personal = CONTROLS.create(catalog, "Personal", CONTROLS.values(base));
        personal.controlSet = "phone";
        CONTROLS.write(root, catalog);

        ProfileModel follower = open("gamebuino");
        assertTrue(follower.usesTouchDefault);
        assertEquals(83, follower.touchOpacity);
        follower.screenWidth = 176;
        follower.screenHeight = 208;
        assertTrue(ProfilesManager.saveConfig(follower));

        ProfileModel phone = open("java");
        CONTROLS.assign(phone, personal.id, catalog);
        phone.screenScaleRatio = 85;
        assertTrue(ProfilesManager.saveConfig(phone));
        assertEquals(1, phone.extraTouchButtons.size());
        assertEquals(Integer.valueOf('3'), phone.touchGamepadMappings.get("action_bottom"));

        // Copying an empty layout deliberately clears buttons, even if
        // its opacity initially happens to match the linked profile.
        GameEdits edit = new GameEdits(phone, ProfilesManager.copy(phone), () -> {});
        ProfileModel empty = pad(59);
        empty.touchGamepadMappings = new HashMap<>();
        TouchTemplate copy = new TouchTemplate("No extra keys", empty);
        TouchTemplate.apply(copy.draft(edit.draft), edit.draft);
        assertTrue(edit.save(GameEdits.Scope.PAGE, edit.draft));

        for (boolean reselect : new boolean[]{false, true}) {
            byte[] first = Files.readAllBytes(new File(follower.dir, "config.json").toPath());
            byte[] second = Files.readAllBytes(new File(phone.dir, "config.json").toPath());
            catalog = CONTROLS.read(root);
            action = CONTROLS.find(catalog, action.id);
            personal = CONTROLS.find(catalog, personal.id);
            if (reselect) {
                action.values.addProperty("touchOpacity", 91);
                personal.values.addProperty("touchOpacity", 77);
                personal.values.addProperty("VirtualKeyboardFeedback", true);
                personal.values.getAsJsonObject("touchGamepadMappings").addProperty("action_bottom", (int)'4');
            }
            CONTROLS.selectTouchDefault(catalog, reselect ? action : null, reselect ? "phone" : null);
            CONTROLS.write(root, catalog);
            assertArrayEquals(first, Files.readAllBytes(new File(follower.dir, "config.json").toPath()));
            assertArrayEquals(second, Files.readAllBytes(new File(phone.dir, "config.json").toPath()));

            follower = open("gamebuino");
            phone = open("java");
            assertEquals(reselect, follower.usesTouchDefault);
            assertEquals(Integer.valueOf(reselect ? TouchDeck.GAMEPAD : TouchDeck.PHONE), follower.touchLayout);
            assertEquals(reselect ? 91 : 68, follower.touchOpacity);
            assertEquals(176, follower.screenWidth);
            assertEquals(208, follower.screenHeight);
            assertEquals(reselect, follower.showFps);
            assertEquals(0, follower.sharedOverrides.size());
            assertEquals(personal.id, phone.sharedProfileId);
            assertFalse(phone.usesTouchDefault);
            assertEquals(59, phone.touchOpacity);
            assertEquals(85, phone.screenScaleRatio);
            assertNull(phone.extraTouchButtons);
            assertTrue(phone.sharedOverrides.get("extraTouchButtons").isJsonNull());
            assertTrue(phone.touchGamepadMappings.isEmpty());
            assertEquals(0, phone.sharedOverrides.getAsJsonObject("touchGamepadMappings").size());
            assertEquals(reselect, phone.vkFeedback);
            if (!reselect) {
                follower.showFps = true;
                assertTrue(ProfilesManager.saveConfig(follower));
                assertTrue(ProfilesManager.saveConfig(phone));
            }
        }
    }
}
