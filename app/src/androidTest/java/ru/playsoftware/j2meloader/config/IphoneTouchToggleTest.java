// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.view.MotionEvent;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.*;

import static android.view.MotionEvent.*;
import static javax.microedition.lcdui.Canvas.KEY_FIRE;
import static javax.microedition.lcdui.Canvas.KEY_RIGHT;
import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

/** Use the handheld MotionEvent route. Direct TouchDeck.up() skips final gesture cleanup. */
public final class IphoneTouchToggleTest {
    private static ProfileModel game(boolean localTouch) throws Exception {
        ProfileModel pad = new ProfileModel();
        pad.platformControls = PlatformControls.forEngine("gp32");
        pad.touchLayout = TouchDeck.GAMEPAD;
        pad.touchVisibility = DeviceControls.ALWAYS;
        ExtraTouchButton toggle = new ExtraTouchButton();
        toggle.id = "hold";
        toggle.shape = "round";
        toggle.toggle = true;
        toggle.code = KEY_RIGHT;
        ExtraTouchButton select = new ExtraTouchButton();
        select.id = "select";
        select.code = '7';
        select.portrait.x = .8f;
        pad.extraTouchButtons = new ArrayList<>(Arrays.asList(toggle, select));

        byte[] file = TouchLayoutFile.encode(new TouchTemplate("Pad", pad));
        TouchTemplate t = TouchLayoutFile.decode(new ByteArrayInputStream(file));
        SharedProfiles.Catalog c = new SharedProfiles.Catalog();
        SharedProfiles.Entry entry = CONTROLS.create(c, t.name, TouchTemplate.values(t.source));
        CONTROLS.selectTouchDefault(c, entry, t.controlSet);
        ProfileModel p = new ProfileModel();
        p.sharedSettings = true;
        p.platformControls = PlatformControls.forEngine("iphone");
        CONTROLS.assign(p, null, c);
        assertTrue(p.usesTouchDefault);
        assertEquals(DeviceControls.ALWAYS, p.getTouchVisibility());
        assertEquals(1, p.extraTouchButtons.size());
        assertEquals("hold", p.extraTouchButtons.get(0).id);
        assertTrue(p.extraTouchButtons.get(0).toggle);
        assertEquals(KEY_RIGHT, p.extraTouchButtons.get(0).code);
        if (localTouch) {
            p.extraTouchButtons.get(0).code = KEY_FIRE;
            CONTROLS.assign(p, null, c); // Capture the game edit and resolve the same base again.
            assertTrue(p.sharedOverrides.has("extraTouchButtons"));
            assertEquals(KEY_FIRE, p.extraTouchButtons.get(0).code);
            assertEquals(KEY_RIGHT, CONTROLS.editor(c, entry.id).extraTouchButtons.get(0).code);
        }
        return p;
    }

    private static void send(NativeTouchControls controls, int action, String slot) {
        for (TouchDeck.Key key : controls.deck.getKeys()) if (slot.equals(key.id)) {
            MotionEvent e = MotionEvent.obtain(0, 1, action, key.bounds.centerX(), key.bounds.centerY(), 0);
            try { assertTrue(controls.touch(e)); } finally { e.recycle(); }
            return;
        }
        fail("Missing " + slot);
    }

    private static void check(ProfileModel p, int held, String otherSlot, int other) {
        List<Integer> events = new ArrayList<>();
        NativeTouchControls controls = new NativeTouchControls(p, 1, 8, new ControllerInput.Sink() {
            public void press(int code) { events.add(code); }
            public void release(int code) { events.add(-code); }
            public void repeat(int code) {}
        }, () -> {}, () -> fail("Control fell through to game"), () -> {});
        controls.layout(360, 780);
        try {
            for (TouchDeck.Key key : controls.deck.getKeys()) {
                assertFalse(key.isLayoutSwitch());
                assertNotEquals("extra:select", key.id);
                assertNotEquals("action_right", key.id);
            }
            send(controls, ACTION_DOWN, "extra:hold");
            send(controls, ACTION_UP, "extra:hold");
            assertEquals("first tap must stay held", Arrays.asList(held), events);
            send(controls, ACTION_DOWN, otherSlot);
            send(controls, ACTION_UP, otherSlot);
            assertEquals(Arrays.asList(held, other, -other), events);
            send(controls, ACTION_DOWN, "extra:hold");
            send(controls, ACTION_UP, "extra:hold");
            assertEquals(Arrays.asList(held, other, -other, -held), events);

            events.clear();
            send(controls, ACTION_DOWN, "extra:hold");
            send(controls, ACTION_UP, "extra:hold");
            send(controls, ACTION_DOWN, otherSlot);
            send(controls, ACTION_CANCEL, otherSlot);
            assertEquals(4, events.size());
            assertEquals(Arrays.asList(held, other), events.subList(0, 2));
            assertTrue(events.contains(-held) && events.contains(-other));

            events.clear();
            send(controls, ACTION_DOWN, "extra:hold"); // Lost UP, then a fresh gesture.
            send(controls, ACTION_DOWN, otherSlot);
            send(controls, ACTION_UP, otherSlot);
            assertEquals(Arrays.asList(held, -held, other, -other), events);

            for (Runnable reset : Arrays.<Runnable>asList(
                    controls::cancel,
                    () -> controls.layout(780, 360),
                    () -> controls.deck.setEnabled(false))) {
                events.clear();
                send(controls, ACTION_DOWN, "extra:hold");
                send(controls, ACTION_UP, "extra:hold");
                assertEquals(Arrays.asList(held), events);
                reset.run();
                controls.cancel();
                assertEquals("release exactly once", Arrays.asList(held, -held), events);
            }
        } finally { controls.cancel(); }
    }

    @Test public void inheritedRightStaysHeldWhilePressingTouch() throws Exception {
        ProfileModel p = game(false);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> check(p, KEY_RIGHT, "action_bottom", KEY_FIRE));
    }

    @Test public void localTouchStaysHeldWhileMovingRight() throws Exception {
        ProfileModel p = game(true);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> check(p, KEY_FIRE, "right", KEY_RIGHT));
    }
}
