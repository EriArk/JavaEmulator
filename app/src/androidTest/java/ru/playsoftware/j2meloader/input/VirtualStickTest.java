// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.graphics.RectF;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import ru.playsoftware.j2meloader.config.ProfileModel;
import static org.junit.Assert.*;

public class VirtualStickTest {
    @Test public void eightSectorsWithRadialAndAngularHysteresis() {
        VirtualStick s = new VirtualStick();
        assertFalse(s.sample(.2f, 0, .24f));
        assertTrue(s.sample(1, 0, .24f));
        assertFalse(s.sample(.21f, 0, .24f));
        assertFalse(s.sample(1, .44f, .24f));
        for (int sector = 1; sector < 8; sector++) {
            double a = sector * Math.PI / 4;
            assertTrue(s.sample((float)Math.cos(a), (float)Math.sin(a), .24f));
            assertEquals(sector, s.sector);
        }
        s.sample(0, -3, .24f);
        assertEquals(-1f, s.y, .001f);
        assertTrue(s.sample(0, 0, .24f));
        assertEquals(-1, s.sector);
    }

    private static RectF key(TouchDeck deck, String id) {
        for (TouchDeck.Key key : deck.getKeys()) if (id.equals(key.id)) return key.bounds;
        throw new AssertionError(id);
    }

    @Test public void capturedSticksShareGuestKeysWithActionButtonAndReleaseOnRotation() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel p = new ProfileModel();
            p.touchLayout = TouchDeck.GAMEPAD;
            p.touchRightStick = true;
            p.vkFeedback = true;
            p.touchGamepadMappings = new HashMap<>();
            p.touchGamepadMappings.put("right", 53);
            p.touchGamepadMappings.put("stick2/left", 53);
            p.touchGamepadMappings.put("stick2/down_left", 52);
            List<String> events = new ArrayList<>();
            TouchDeck deck = new TouchDeck(p, 1, new TouchDeck.Sink() {
                public void press(int k) { events.add("+" + k); }
                public void release(int k) { events.add("-" + k); }
                public void repeat(int k) { events.add("repeat"); }
                public void feedback() { events.add("pulse"); }
                public void invalidate() { }
            });
            deck.layout(360, 640);
            assertNotNull(key(deck, "right"));
            assertNotNull(key(deck, "stick:right"));
            p.touchLeftStick = true;
            deck.layout(360, 640);
            RectF l = key(deck, "stick:left"), r = key(deck, "stick:right"), b = key(deck, "action_right");
            assertFalse(RectF.intersects(r, b));
            assertTrue(deck.down(1, l.centerX(), l.centerY()));
            assertTrue(events.isEmpty());
            deck.move(1, 2000, l.centerY());
            deck.down(2, r.left + 1, r.centerY());
            deck.down(3, b.centerX(), b.centerY());
            deck.down(4, r.left + 1, r.centerY());
            deck.move(4, r.centerX(), r.bottom);
            assertEquals(Arrays.asList("+53","pulse","pulse","pulse"), events);
            deck.up(1); deck.up(3); deck.up(4);
            deck.move(2, r.left - 10, r.bottom + 10);
            assertEquals(Arrays.asList("+53","pulse","pulse","pulse","-53","+52","pulse"), events);
            deck.layout(640, 360);
            assertEquals("-52", events.get(events.size()-1));
            assertFalse(deck.move(2, 0, 0));
            p.vkFeedback = false;
            events.clear();
            l = key(deck, "stick:left");
            deck.down(7, l.right - 1, l.centerY());
            deck.cancel();
            assertEquals(Arrays.asList("+53","-53"), events);
        });
    }

    @Test public void independentProportionalPairsRestorePhysicalValuesOnReleaseAndCancel() {
        ProfileModel p = new ProfileModel();
        p.platformControls = PlatformControls.forEngine("zeebo");
        p.touchLayout = TouchDeck.GAMEPAD;
        p.touchLeftStick = p.touchRightStick = true;
        p.touchGamepadMappings = new HashMap<>();
        p.touchGamepadMappings.put("stick:left/analog", 1);
        p.touchGamepadMappings.put("stick:right/analog", 1);
        float[] axes = new float[4];
        VirtualAxes source = new VirtualAxes((lx, ly, rx, ry) -> {
            axes[0] = lx; axes[1] = ly; axes[2] = rx; axes[3] = ry;
        });
        TouchDeck deck = new TouchDeck(p, 1, new TouchDeck.Sink() {
            public void press(int k) { fail("Native stick sent digital key"); }
            public void release(int k) { fail("Unexpected digital release"); }
            public void repeat(int k) { fail("Unexpected repeat"); }
            public void feedback() {}
            public void invalidate() {}
        });
        deck.setAxes(source);
        deck.layout(640, 360);
        source.physical(.1f, .2f, .3f, .4f);
        RectF left = key(deck, "stick:left"), right = key(deck, "stick:right");
        deck.down(1, left.centerX() + left.width() / 4, left.centerY());
        deck.down(2, right.centerX(), right.centerY() - right.height() / 3);
        assertArrayEquals(new float[]{.5f, 0, 0, -2f/3}, axes, .001f);
        source.physical(-.2f, .1f, .7f, -.8f);
        deck.up(1);
        assertArrayEquals(new float[]{-.2f, .1f, 0, -2f/3}, axes, .001f);
        deck.cancel();
        assertArrayEquals(new float[]{-.2f, .1f, .7f, -.8f}, axes, .001f);
    }

    @Test public void rightBindingsAreIndependentAndExplicitUnboundWins() {
        HashMap<String,Integer> map = TouchMappings.template(true);
        for (String dir : VirtualStick.DIRECTIONS) {
            assertArrayEquals(new int[0], TouchMappings.resolve(map, "stick2/" + dir));
            map.put("stick2/" + dir, 55);
            assertArrayEquals(new int[]{55}, TouchMappings.resolve(map, "stick2/" + dir));
            map.remove("stick2/" + dir);
        }
        map.put("stick2/down", 56);
        map.put("stick2/right", 54);
        assertArrayEquals(new int[]{56,54}, TouchMappings.resolve(map, "stick2/down_right"));
        map.put("stick2/down_right", ControllerInput.UNBOUND);
        assertArrayEquals(new int[0], TouchMappings.resolve(map, "stick2/down_right"));
        assertArrayEquals(new int[]{50}, TouchMappings.resolve(map, "up"));
        ProfileModel old = new com.google.gson.Gson().fromJson("{}", ProfileModel.class);
        assertFalse(old.touchRightStick || old.touchLeftStick);
        old.touchLeftStick = old.touchRightStick = true;
        old.touchGamepadMappings = map;
        old.touchRightDeadZone = 35;
        ProfileModel copy = new ProfileModel();
        TouchLayoutEditor.copyLayout(old, copy);
        assertTrue(copy.touchRightStick && copy.touchLeftStick);
        assertEquals(map, copy.touchGamepadMappings);
        assertEquals(35, copy.touchRightDeadZone);
    }
}
