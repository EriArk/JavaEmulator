// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.graphics.RectF;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.*;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

/** Generated profiles exercise geometry and hit testing without a game or a guest runtime. */
public final class TouchGapsTest implements TouchDeck.Sink {
    private static final Gson JSON = new Gson();
    private static final String LEFT = "soft_left", RIGHT = "soft_right", SWITCH = "literal:10000";
    private static final float DX = 115 * 640f / 345, DY = 640f / 345;
    private final ArrayList<Integer> events = new ArrayList<>();
    public void press(int key) { events.add(key); }
    public void release(int key) { events.add(-key); }
    public void repeat(int key) { fail(); }
    public void feedback() {}
    public void invalidate() {}

    private TouchDeck deck(ProfileModel profile, float density, int width, int height) {
        TouchDeck deck = new TouchDeck(profile, density, this);
        deck.layout(width, height);
        return deck;
    }

    private static TouchDeck.Key key(TouchDeck deck, String id) {
        for (TouchDeck.Key key : deck.getKeys()) if (key.id.equals(id)) return key;
        throw new AssertionError(id);
    }

    private static RectF bounds(TouchDeck deck, String id) { return key(deck, id).bounds; }

    private ProfileModel moved(float dx, float dy) {
        ProfileModel profile = new ProfileModel();
        profile.touchLayout = TouchDeck.GAMEPAD;
        TouchDeck source = deck(profile, 1.25f, 640, 640);
        source.moveButton(LEFT, dx, dy);
        return profile;
    }

    private static String save(ProfileModel profile) {
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry entry = CONTROLS.create(catalog, "Gap", CONTROLS.values(profile));
        CONTROLS.selectTouchDefault(catalog, entry, "phone");
        return JSON.toJson(catalog);
    }

    private static ProfileModel load(String catalog, String engine) {
        ProfileModel target = new ProfileModel();
        target.sharedSettings = true;
        if (!"java".equals(engine)) {
            target.platformControls = PlatformControls.forEngine(engine);
            assertNotNull(target.platformControls);
        }
        CONTROLS.assign(target, null, JSON.fromJson(catalog, SharedProfiles.Catalog.class));
        assertTrue(target.usesTouchDefault);
        return target;
    }

    private void tap(TouchDeck deck, String id, float x, int... codes) {
        assertArrayEquals(codes, key(deck, id).codes);
        events.clear();
        assertTrue(deck.down(1, x, bounds(deck, id).centerY()));
        assertTrue(deck.up(1));
        if (codes.length == 0) assertTrue(events.isEmpty());
        else assertEquals(Arrays.asList(codes[0], -codes[0]), events);
    }

    @Test public void squareGapSurvivesSharingBeforeAndAfterBoardAdaptation() throws Exception {
        ProfileModel phone = moved(DX, DY);
        ProfileModel color = load(save(phone), "thumby_color");
        for (ProfileModel source : new ProfileModel[]{color, phone}) {
            byte[] bytes = TouchLayoutFile.encode(new TouchTemplate("Square", source));
            TouchTemplate restored = TouchLayoutFile.decode(new ByteArrayInputStream(bytes));
            SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
            SharedProfiles.Entry copy = CONTROLS.create(catalog, restored.name, CONTROLS.layoutValues(restored.source));
            CONTROLS.selectTouchDefault(catalog, copy, restored.controlSet);

            ProfileModel esp = load(JSON.toJson(catalog), "espboy");
            TouchDeck narrow = deck(esp, 1.5f, 540, 960);
            RectF l = bounds(narrow, LEFT), r = bounds(narrow, RIGHT);
            assertEquals(restored.controlSet, r.right, l.left, 0);
            assertEquals(318f, l.right, 0);
            tap(narrow, RIGHT, r.right - 1, '9');
            tap(narrow, LEFT, l.left, '7');
            tap(narrow, LEFT, l.right - 1, '7');
            for (TouchDeck.Key key : narrow.getKeys()) assertNotEquals(SWITCH, key.id);
            assertTrue(esp.sharedOverrides.keySet().isEmpty());
            assertArrayEquals(bytes, TouchLayoutFile.encode(restored));
        }
    }

    @Test public void squareToPhone() {
        String catalog = save(moved(DX, DY));
        for (String engine : new String[]{"java", "espboy", "thumby_color"}) {
            ProfileModel profile = load(catalog, engine);
            String saved = CONTROLS.values(profile).toString();
            // The editor retains the full row, including unassigned slots on the boards.
            TouchDeck phone = TouchDeck.forEditor(profile, 1.5f, this);
            phone.layout(540, 846);
            RectF l = bounds(phone, LEFT), r = bounds(phone, RIGHT), digits = bounds(phone, SWITCH);
            System.out.println(engine + " R " + r.left + ".." + r.right + " L " + l.left + ".." + l.right
                    + " 123 " + digits.left + ".." + digits.right);
            assertEquals(222, r.right, 0);
            assertEquals(318, digits.left, 0);
            assertEquals(r.right, l.left, 0);
            assertEquals(digits.left, l.right, 0);
            assertEquals(480 + DY * 846 / 640, l.top, .001f);
            assertEquals(72, l.height(), .001f);
            tap(phone, RIGHT, r.right - 1, "java".equals(engine) ? -7 : '9');
            int[] leftCodes = "thumby_color".equals(engine) ? new int[0]
                    : new int[]{"java".equals(engine) ? -6 : '7'};
            tap(phone, LEFT, l.left, leftCodes);
            tap(phone, LEFT, l.right - 1, leftCodes);
            assertTrue(phone.down(2, digits.left, digits.centerY()));
            assertTrue(phone.up(2));
            assertNotNull(key(phone, "literal:50"));
            phone.moveButton(LEFT, 0, 0);
            assertEquals(l.left, bounds(phone, LEFT).left, 0);

            TouchDeck game = deck(profile, 1.5f, 540, 846);
            tap(game, RIGHT, r.right - 1, "java".equals(engine) ? -7 : '9');
            if (leftCodes.length == 0) {
                assertFalse(game.containsKey(l.left, l.centerY()));
                assertFalse(game.down(1, l.right - 1, l.centerY()));
            } else {
                assertEquals(l.left, bounds(game, LEFT).left, 0);
                assertEquals(l.right, bounds(game, LEFT).right, 0);
                tap(game, LEFT, l.left, leftCodes);
                tap(game, LEFT, l.right - 1, leftCodes);
            }
            if ("java".equals(engine)) {
                assertTrue(game.down(2, digits.left, digits.centerY()));
                assertTrue(game.up(2));
                assertNotNull(key(game, "literal:50"));
            } else {
                assertFalse(game.containsKey(digits.left, digits.centerY()));
                assertFalse(game.down(2, digits.centerX(), digits.centerY()));
            }
            assertEquals(saved, CONTROLS.values(profile).toString());
            CONTROLS.capture(profile);
            assertTrue(profile.sharedOverrides.entrySet().isEmpty());
        }
    }

    @Test public void keepFullWidthAndMoveOnlyAsFarAsNeeded() {
        TouchDeck phone = deck(moved(DX, DY), 1.5f, 576, 846);
        assertEquals(222, bounds(phone, LEFT).left, 0);
        assertEquals(330, bounds(phone, LEFT).right, 0);
        phone.layout(660, 846);
        assertEquals(6 + DX * 660 / 640, bounds(phone, LEFT).left, .001f);
        phone = deck(moved(321, 0), 1.5f, 580, 846);
        assertEquals(250, bounds(phone, LEFT).left, 0);
        assertEquals(358, bounds(phone, LEFT).right, 0);
    }

    @Test public void sourceAndOtherOrientationStayExact() {
        ProfileModel profile = load(save(moved(DX, DY)), "java");
        TouchDeck square = deck(profile, 1.25f, 640, 640);
        RectF l = bounds(square, LEFT);
        assertEquals(5 + DX, l.left, .001f);
        assertEquals(90, l.width(), 0);
        assertTrue(bounds(square, RIGHT).right < l.left && l.right < bounds(square, SWITCH).left);
        TouchDeck phone = deck(profile, 1.5f, 540, 846);
        phone.layout(846, 540);
        assertEquals(6, bounds(phone, LEFT).left, 0);
        phone.moveButton(LEFT, 16, 0);
        assertEquals(22, bounds(phone, LEFT).left, .001f);
        phone.layout(540, 846);
        assertEquals(222, bounds(phone, LEFT).left, 0);
        assertEquals(l.left, bounds(deck(profile, 1.25f, 640, 640), LEFT).left, 0);
    }

    @Test public void oldProfilesKeepTheirOffsets() {
        SharedProfiles.Catalog catalog = JSON.fromJson(save(moved(DX, DY)), SharedProfiles.Catalog.class);
        JsonObject button = catalog.profiles.get(0).values.getAsJsonObject("buttonGeometry")
                .getAsJsonObject("tall:1:" + LEFT);
        button.remove("gapAspect");
        assertEquals(7, button.size());
        ProfileModel old = load(JSON.toJson(catalog), "java");
        assertFalse(save(old).contains("gapAspect"));
        assertEquals(6 + DX * 540 / 640, bounds(deck(old, 1.5f, 540, 846), LEFT).left, .001f);
    }

    @Test public void gameOverrideSurvivesApplyingTheDefaultAgain() {
        String catalog = save(moved(DX, DY));
        ProfileModel game = load(catalog, "java");
        TouchDeck phone = deck(game, 1.5f, 540, 846);
        phone.moveButton(LEFT, -75, 0);
        CONTROLS.capture(game);
        assertTrue(game.sharedOverrides.has("buttonGeometry"));
        assertFalse(game.sharedOverrides.toString().contains("gapAspect"));
        SharedProfiles.Catalog saved = JSON.fromJson(catalog, SharedProfiles.Catalog.class);
        CONTROLS.assign(game, null, saved);
        assertEquals(195, bounds(deck(game, 1.5f, 540, 846), LEFT).centerX(), .001f);
        CONTROLS.clear(game, "buttonGeometry", saved);
        assertEquals(270, bounds(deck(game, 1.5f, 540, 846), LEFT).centerX(), .001f);
    }

    @Test public void captureBeforeResolveKeepsOldSnapshot() {
        // Exactly representable offsets isolate missing fields from float round trips.
        ProfileModel p = moved(160, 0);
        p.sharedSettings = true;
        p.sharedOverrides = new JsonObject();
        p.sharedSnapshot = CONTROLS.values(p);
        p.sharedSnapshot.getAsJsonObject("buttonGeometry").getAsJsonObject("tall:1:" + LEFT).remove("gapAspect");
        p = JSON.fromJson(JSON.toJson(p), ProfileModel.class);
        SharedProfiles.Entry saved = new SharedProfiles.Entry(), current = new SharedProfiles.Entry();
        saved.values = p.sharedSnapshot;
        current.values = CONTROLS.values(p);
        CONTROLS.capture(p);
        assertTrue("sameDefinition=" + saved.sameDefinition(current) + ", overrides=" + p.sharedOverrides,
                saved.sameDefinition(current) && !p.sharedOverrides.has("buttonGeometry"));
    }

    @Test public void explicitOverlapAndDragRemainFree() {
        String overlapping = save(moved(160, 0));
        assertFalse(overlapping.contains("gapAspect"));
        TouchDeck phone = deck(load(overlapping, "java"), 1.4f, 640, 846);
        assertEquals(216, bounds(phone, LEFT).centerX(), .001f);
        TouchDeck square = deck(moved(DX, DY), 1.25f, 640, 640);
        square.moveButton(LEFT, -50, 0);
        assertEquals(5 + DX - 50, bounds(square, LEFT).left, .001f);
        phone = deck(moved(DX, DY), 1.5f, 540, 846);
        float center = bounds(phone, LEFT).centerX();
        phone.moveButton(LEFT, -3, 0);
        assertEquals(center - 3, bounds(phone, LEFT).centerX(), .001f);
        phone.moveButton(LEFT, -2, 0);
        assertEquals(center - 5, bounds(phone, LEFT).centerX(), .001f);
    }

    @Test public void overridesAndObstaclesTakePriority() {
        ProfileModel profile = moved(DX, DY);
        TouchDeck phone = deck(profile, 1.5f, 540, 846);
        float raw = 60 + DX * 540 / 640;
        phone.geometry(LEFT).width = 1.1f;
        phone.layout(540, 846);
        assertEquals(raw, bounds(phone, LEFT).centerX(), .001f);
        assertEquals(118.8f, bounds(phone, LEFT).width(), .001f);
        phone.geometry(LEFT).width = 1;
        phone.moveButton(RIGHT, 3, 0);
        assertEquals(225, bounds(phone, RIGHT).right, .001f);
        assertEquals(raw, bounds(phone, LEFT).centerX(), .001f);
        phone.resetGeometry(RIGHT);
        phone.geometry(SWITCH).hidden = true;
        phone.layout(540, 846);
        assertEquals(raw, bounds(phone, LEFT).centerX(), .001f);
        phone.resetGeometry(SWITCH);
        ExtraTouchButton extra = new ExtraTouchButton();
        extra.portrait.x = .5f;
        extra.portrait.y = .65f;
        profile.extraTouchButtons = new ArrayList<>(Collections.singletonList(extra));
        phone.layout(540, 846);
        assertEquals(raw, bounds(phone, LEFT).centerX(), .001f);
        profile.extraTouchButtons = null;
        phone.layout(510, 846);
        assertEquals(60 + DX * 510 / 640, bounds(phone, LEFT).centerX(), .001f);
        phone.placement(1).scale = .9f;
        phone.layout(540, 846);
        assertEquals(raw, bounds(phone, LEFT).centerX(), .001f);
    }
}
