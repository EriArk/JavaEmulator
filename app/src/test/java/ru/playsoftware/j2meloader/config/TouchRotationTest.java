// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import java.util.HashMap;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.ButtonGeometry;
import ru.playsoftware.j2meloader.input.PlatformControls;
import ru.playsoftware.j2meloader.input.TouchDeck;
import ru.playsoftware.j2meloader.input.TouchPlacement;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

public class TouchRotationTest {
    private static ProfileModel wipi() {
        ProfileModel p = new ProfileModel();
        p.platformControls = PlatformControls.forEngine("wipi");
        p.touchLayout = TouchDeck.PHONE;
        p.buttonGeometry = new HashMap<>();
        p.touchPlacements = new HashMap<>();
        return p;
    }

    @Test public void phoneFollowsNativeKeypadWidthsButKeepsItsOwnGroupPositions() {
        ProfileModel source = wipi();
        String five = "0:platform:wipi:platform:wipi:53";
        source.buttonGeometry.computeIfAbsent("tall:" + five, k -> new ButtonGeometry()).width = .8f;
        source.buttonGeometry.computeIfAbsent("wide:" + five, k -> new ButtonGeometry()).width = 1.2f;
        source.touchPlacements.computeIfAbsent("portrait:platform:0", k -> new TouchPlacement()).scale = .8f;
        source.touchPlacements.computeIfAbsent("landscape:platform:1", k -> new TouchPlacement()).scale = .9f;
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry entry = CONTROLS.create(catalog, "ActionProfile", TouchTemplate.values(source));
        CONTROLS.selectTouchDefault(catalog, entry, "wipi");
        ProfileModel phone = new ProfileModel();
        phone.sharedSettings = true;
        CONTROLS.assign(phone, null, catalog);
        assertTrue(phone.buttonGeometry.containsKey("tall:0:literal:53"));
        assertEquals(.8f, phone.buttonGeometry.get("tall:0:literal:53").width, 0);
        assertEquals(1.2f, phone.buttonGeometry.get("wide:0:literal:53").width, 0);
        assertEquals(.8f, phone.touchPlacements.get("portrait:0:0").scale, 0);
        assertEquals(.9f, phone.touchPlacements.get("landscape:0:1").scale, 0);

        phone.touchPlacements.get("portrait:0:0").scale = .72f;
        CONTROLS.capture(phone);
        source.buttonGeometry.get("wide:" + five).width = .75f;
        source.touchPlacements.get("landscape:platform:1").scale = .77f;
        entry.values = TouchTemplate.values(source);
        CONTROLS.assign(phone, null, catalog);
        assertEquals(.75f, phone.buttonGeometry.get("wide:0:literal:53").width, 0);
        // A game overrides the whole placement field, including the other orientation.
        assertEquals(.9f, phone.touchPlacements.get("landscape:0:1").scale, 0);
        assertEquals(1, phone.sharedOverrides.size());
        CONTROLS.selectTouchDefault(catalog, null, null);
        CONTROLS.assign(phone, null, catalog);
        assertNull(phone.buttonGeometry);
        assertEquals(.72f, phone.touchPlacements.get("portrait:0:0").scale, 0);
        assertEquals(TouchTemplate.values(source), entry.values);
    }

    @Test public void droppedNativeActionDoesNotRelabelOrHideThePhoneKey() {
        ProfileModel source = wipi();
        String prefix = "wide:0:platform:wipi:platform:wipi:";
        ButtonGeometry changed = new ButtonGeometry(), unchanged = new ButtonGeometry();
        changed.caption = "Seven";
        changed.hidden = true;
        changed.width = 1.2f;
        unchanged.caption = "Six";
        source.buttonGeometry.put(prefix + (int) '5', changed);
        source.buttonGeometry.put(prefix + (int) '6', unchanged);
        source.platformTouchMappings = new HashMap<>();
        source.platformTouchMappings.put("platform:wipi:53", (int) '7');
        TouchTemplate template = new TouchTemplate("ActionProfile", source);
        ProfileModel phone = new ProfileModel();
        CONTROLS.applyValues(phone, template.defaultsFor(phone));

        ButtonGeometry five = phone.buttonGeometry.get("wide:0:literal:53");
        assertEquals(1.2f, five.width, 0);
        assertNull(five.caption);
        assertFalse(five.hidden);
        assertEquals("Six", phone.buttonGeometry.get("wide:0:literal:54").caption);
        ProfileModel nativePhone = wipi();
        CONTROLS.applyValues(nativePhone, template.defaultsFor(nativePhone));
        assertEquals("Seven", nativePhone.buttonGeometry.get(prefix + 53).caption);
        assertTrue(nativePhone.buttonGeometry.get(prefix + 53).hidden);
    }

    @Test public void onlySharedKeypadPositionsCrossToThePhone() {
        ProfileModel source = wipi();
        source.touchKeypadOverlay = true;
        source.touchPlacements.put("landscape:platform:1:overlay", new TouchPlacement());
        source.buttonGeometry.put("wide:0:platform:wipi:literal:-1:-3", new ButtonGeometry());
        source.buttonGeometry.put("wide:0:platform:wipi:platform:wipi:-8", new ButtonGeometry());
        source.platformTouchMappings = new HashMap<>();
        source.platformTouchMappings.put("platform:wipi:53", (int) '7');
        ProfileModel phone = new ProfileModel();
        phone.touchLayout = TouchDeck.PHONE;
        phone.buttonGeometry = new HashMap<>();
        phone.buttonGeometry.put("tall:0:literal:53", new ButtonGeometry());
        phone.touchPlacements = new HashMap<>();
        phone.touchPlacements.put("landscape:0:1", new TouchPlacement());
        TouchTemplate template = new TouchTemplate("ActionProfile", source);
        CONTROLS.applyValues(phone, template.defaultsFor(phone));

        assertEquals(2, phone.buttonGeometry.size());
        assertTrue(phone.buttonGeometry.containsKey("wide:0:literal:-1:-3"));
        assertTrue(phone.buttonGeometry.containsKey("tall:0:literal:53"));
        assertTrue(phone.touchPlacements.containsKey("landscape:0:1:overlay"));
        assertTrue(phone.touchPlacements.containsKey("landscape:0:1"));
        assertNull(phone.platformTouchMappings);
        assertTrue(phone.touchGamepadMappings.isEmpty());
    }

    @Test public void nativePhoneFollowsBothWidthsAfterResettingOnlyTheGameGeometry() {
        ProfileModel source = wipi();
        String five = "0:platform:wipi:platform:wipi:53";
        source.buttonGeometry.computeIfAbsent("tall:" + five, k -> new ButtonGeometry()).width = .8f;
        source.buttonGeometry.computeIfAbsent("wide:" + five, k -> new ButtonGeometry()).width = 1.2f;
        source.buttonGeometry.put("wide:0:platform:wipi:literal:-1:-3", new ButtonGeometry());
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry entry = CONTROLS.create(catalog, "ActionProfile", TouchTemplate.values(source));
        CONTROLS.selectTouchDefault(catalog, entry, "wipi");
        ProfileModel game = new ProfileModel();
        game.sharedSettings = true;
        game.platformControls = PlatformControls.forEngine("gnex");
        CONTROLS.assign(game, null, catalog);
        String target = "0:platform:gnex:platform:gnex:53";
        assertTrue(game.buttonGeometry.containsKey("tall:" + target));
        assertEquals(.8f, game.buttonGeometry.get("tall:" + target).width, 0);
        assertEquals(1.2f, game.buttonGeometry.get("wide:" + target).width, 0);
        assertTrue(game.buttonGeometry.containsKey("wide:0:platform:gnex:literal:-1:-3"));

        game.buttonGeometry.get("wide:" + target).width = .7f;
        game.touchOpacity = 65;
        CONTROLS.capture(game);
        source.buttonGeometry.get("wide:" + five).width = 1.1f;
        entry.values = TouchTemplate.values(source);
        CONTROLS.assign(game, null, catalog);
        assertEquals(.7f, game.buttonGeometry.get("wide:" + target).width, 0);
        CONTROLS.clear(game, "buttonGeometry", catalog);
        assertEquals(1.1f, game.buttonGeometry.get("wide:" + target).width, 0);
        assertEquals(.8f, game.buttonGeometry.get("tall:" + target).width, 0);
        assertEquals(65, game.touchOpacity);
        assertEquals(1, game.sharedOverrides.size());
    }

    @Test public void nativePhoneKeepsItsOwnActionsAndSpecialKeys() {
        ProfileModel source = wipi();
        String from = "tall:0:platform:wipi:platform:wipi:";
        ButtonGeometry changed = new ButtonGeometry();
        changed.caption = "Seven";
        changed.hidden = true;
        changed.width = .8f;
        source.buttonGeometry.put(from + 53, changed);
        source.buttonGeometry.computeIfAbsent(from + 54, k -> new ButtonGeometry()).caption = "Six";
        source.buttonGeometry.computeIfAbsent(from + 55, k -> new ButtonGeometry()).caption = "Seven";
        source.buttonGeometry.put(from + "-10", new ButtonGeometry());
        source.platformTouchMappings = new HashMap<>();
        source.platformTouchMappings.put("platform:wipi:53", (int) '7');
        TouchTemplate template = new TouchTemplate("ActionProfile", source);
        ProfileModel target = new ProfileModel();
        target.platformControls = PlatformControls.forEngine("brew");
        String to = "tall:0:platform:keypad:platform:keypad:";
        target.buttonGeometry = new HashMap<>();
        target.buttonGeometry.computeIfAbsent(to + "-8", k -> new ButtonGeometry()).width = 1.3f;
        target.platformTouchMappings = new HashMap<>();
        target.platformTouchMappings.put("platform:keypad:55", (int) '9');
        // A manual copy still starts with the target keypad's standard actions.
        assertFalse(template.draft(target).platformTouchMappings.containsKey("platform:keypad:55"));
        CONTROLS.applyValues(target, template.defaultsFor(target));

        assertTrue(target.buttonGeometry.containsKey(to + 53));
        assertEquals(.8f, target.buttonGeometry.get(to + 53).width, 0);
        assertNull(target.buttonGeometry.get(to + 53).caption);
        assertFalse(target.buttonGeometry.get(to + 53).hidden);
        assertEquals("Six", target.buttonGeometry.get(to + 54).caption);
        assertNull(target.buttonGeometry.get(to + 55).caption);
        assertEquals(Integer.valueOf('9'), target.platformTouchMappings.get("platform:keypad:55"));
        assertEquals(1, target.platformTouchMappings.size());
        assertFalse(target.buttonGeometry.containsKey(to + "-10"));
        assertEquals(1.3f, target.buttonGeometry.get(to + "-8").width, 0);
        assertTrue(template.source.buttonGeometry.get(from + 53).hidden);
        assertEquals("Seven", template.source.buttonGeometry.get(from + 53).caption);
    }
}
