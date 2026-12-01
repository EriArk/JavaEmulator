package ru.playsoftware.j2meloader.mophun;

import android.graphics.RectF;
import android.view.MotionEvent;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import org.junit.Test;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.NativeTouchControls;
import ru.playsoftware.j2meloader.input.TouchDeck;
import wolphun.Screen;
import static org.junit.Assert.*;

public class MophunTouchTest {
    @Test public void sharedLegacyKeypadReachesGuestAndKeepsSecondFingerHeld() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Screen screen = new Screen(101,80,1);
            ProfileModel p = profile(0);
            ru.playsoftware.j2meloader.input.LegacyKeypadEditor.select(p);
            java.util.Arrays.fill(p.legacyKeypad.visible, false);
            p.legacyKeypad.visible[4] = true; p.legacyKeypad.origins[4] = -1;
            p.legacyKeypad.modes[4] = javax.microedition.lcdui.keyboard.RectSnap.INT_NORTHWEST;
            NativeTouchControls controls = new NativeTouchControls(p,1,8,new MophunInput(() -> screen).newSource(),
                    () -> {}, () -> {}, () -> {});
            controls.deck.attachKeypadHost(new android.view.View(InstrumentationRegistry.getInstrumentation().getTargetContext()), () -> {});
            for (int[] size : new int[][]{{360,640},{640,360}}) {
                controls.layout(size[0],size[1]);
                assertTrue(controls.deck.down(0, 10, 10)); assertTrue(screen.keypadPressed('5'));
                assertTrue(controls.deck.down(1, 10, 10)); controls.deck.up(0); assertTrue(screen.keypadPressed('5'));
                controls.deck.up(1); assertFalse(screen.keypadPressed('5'));
                assertFalse(controls.deck.down(0, size[0]-1, size[1]-1));
                controls.cancel();
            }
        });
    }
    @Test public void remappedGamepadReachesNativeKeypadAndButtonMask() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Screen screen = new Screen(101,80,1);
            ProfileModel profile = profile(TouchDeck.GAMEPAD);
            profile.touchGamepadMappings = ru.playsoftware.j2meloader.input.TouchMappings.template(true);
            profile.touchGamepadMappings.put("down_left",55);
            NativeTouchControls controls = new NativeTouchControls(profile,1,8,
                    new MophunInput(() -> screen).newSource(), () -> {}, () -> fail("Guest key opened menu"), () -> {});
            for (int[] size : new int[][]{{360,640},{640,360}}) {
                controls.layout(size[0],size[1]);
                at(controls,MotionEvent.ACTION_DOWN,"\u2191");
                assertTrue(screen.keypadPressed('2')); assertEquals(Screen.UP,screen.getButtons());
                controls.cancel(); assertFalse(screen.keypadPressed('2'));
                at(controls,MotionEvent.ACTION_DOWN,"\u2199");
                assertTrue(screen.keypadPressed('7')); assertEquals(Screen.DOWN | Screen.LEFT,screen.getButtons());
                controls.cancel(); assertEquals(0,screen.getButtons());
            }
        });
    }
    private ProfileModel profile(int layout) {
        ProfileModel result = new ProfileModel(new File("touch-test"));
        result.touchLayout = layout;
        return result;
    }
    private TouchDeck.Key key(NativeTouchControls controls, String label) {
        for (TouchDeck.Key key : controls.deck.getKeys()) if (key.label.equals(label)) return key;
        throw new AssertionError(label);
    }
    private void event(NativeTouchControls controls, int action, int[] ids, float... xy) {
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i = 0; i < ids.length; i++) {
            props[i] = new MotionEvent.PointerProperties(); props[i].id = ids[i];
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords(); coords[i].x = xy[2*i]; coords[i].y = xy[2*i+1];
            coords[i].pressure = 1; coords[i].size = 1;
        }
        MotionEvent e = MotionEvent.obtain(0, 1, action, ids.length, props, coords, 0, 0, 1, 1, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        try { controls.touch(e); } finally { e.recycle(); }
    }
    private void at(NativeTouchControls controls, int action, String label) {
        RectF r = key(controls, label).bounds;
        event(controls, action, new int[]{0}, r.centerX(), r.centerY());
    }

    @Test public void independentRightStickReachesMophunAndKeepsLeftHeld() {
        Screen screen = new Screen(101,80,1);
        android.util.SparseIntArray map = new android.util.SparseIntArray();
        map.put(ControllerInput.STICK_LEFT, -3); map.put(ControllerInput.RIGHT_STICK_UP, '5');
        ControllerInput input = new ControllerInput(map::get, new MophunInput(() -> screen));
        input.axes(1,-1,0,0,0,0,0,0,-1);
        assertEquals(Screen.LEFT | Screen.FIRE, screen.getButtons()); assertTrue(screen.keypadPressed('5'));
        input.axes(1,-1,0,0,0,0,0,0,0);
        assertEquals(Screen.LEFT, screen.getButtons()); assertFalse(screen.keypadPressed('5'));
        input.removeDevice(1); assertEquals(0,screen.getButtons());
    }

    @Test public void touchAndPhysicalSourcesDoNotReleaseEachOther() {
        Screen screen = new Screen(101, 80, 1);
        MophunInput input = new MophunInput(() -> screen);
        ControllerInput.Sink touch = input.newSource();
        input.press('5'); touch.press('5'); touch.release('5');
        assertTrue(screen.keypadPressed('5'));
        assertEquals(Screen.FIRE, screen.getButtons());
        touch.press('5'); input.release('5');
        assertTrue(screen.keypadPressed('5'));
        touch.release('5');
        assertFalse(screen.keypadPressed('5'));
        assertEquals(0, screen.getButtons());
        input.press(-3); touch.press('7'); input.release(-3);
        assertEquals(Screen.LEFT | Screen.DOWN, screen.getButtons());
        touch.release('7');
        assertEquals(0, screen.getButtons());
    }

    @Test public void multiTouchSlideAndCancelReachMophunWithoutOpeningMenu() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Screen screen = new Screen(101, 80, 1);
            int[] menu = {0};
            int[] feedback = {0};
            ProfileModel profile = profile(TouchDeck.GAMEPAD); profile.vkFeedback = true;
            NativeTouchControls controls = new NativeTouchControls(profile, 1, 8,
                    new MophunInput(() -> screen).newSource(), () -> {}, () -> menu[0]++, () -> feedback[0]++);
            controls.layout(360, 640);
            RectF left = key(controls, "\u2190").bounds, fire = key(controls, "5").bounds;
            RectF diagonal = key(controls, "\u2199").bounds;
            at(controls, MotionEvent.ACTION_DOWN, "\u2190");
            event(controls, MotionEvent.ACTION_POINTER_DOWN | (1 << 8), new int[]{0,7},
                    left.centerX(), left.centerY(), fire.centerX(), fire.centerY());
            assertEquals(Screen.LEFT | Screen.FIRE, screen.getButtons());
            event(controls, MotionEvent.ACTION_MOVE, new int[]{0,7},
                    diagonal.centerX(), diagonal.centerY(), fire.centerX(), fire.centerY());
            assertEquals(Screen.LEFT | Screen.DOWN | Screen.FIRE, screen.getButtons());
            event(controls, MotionEvent.ACTION_POINTER_UP | (1 << 8), new int[]{0,7},
                    diagonal.centerX(), diagonal.centerY(), fire.centerX(), fire.centerY());
            assertEquals(Screen.LEFT | Screen.DOWN, screen.getButtons());
            event(controls, MotionEvent.ACTION_CANCEL, new int[]{0}, 0, 0);
            assertEquals(0, screen.getButtons());
            assertFalse(screen.keypadPressed('5'));
            assertEquals(0, menu[0]);
            assertEquals("Left, fire and one diagonal pulse", 3, feedback[0]);
        });
    }

    @Test public void rotationAndNumberToggleReleaseKeysAndReserveImageArea() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Screen screen = new Screen(101,80,1);
            ProfileModel profile = profile(TouchDeck.GAMEPAD);
            NativeTouchControls controls = new NativeTouchControls(profile, 1, 8,
                    new MophunInput(() -> screen).newSource(), () -> {}, () -> fail("Unexpected menu"), () -> {});
            controls.layout(360,640);
            at(controls, MotionEvent.ACTION_DOWN, "5");
            controls.layout(640,360);
            assertEquals(0, screen.getButtons());
            assertFalse(screen.keypadPressed('5'));
            at(controls, MotionEvent.ACTION_DOWN, "123");
            at(controls, MotionEvent.ACTION_UP, "Actions");
            for (String digit : new String[]{"1","2","3","4","5","6","7","8","9","*","0","#"}) {
                at(controls, MotionEvent.ACTION_DOWN, digit);
                assertTrue(screen.keypadPressed(digit.charAt(0)));
                at(controls, MotionEvent.ACTION_UP, digit);
                assertFalse(screen.keypadPressed(digit.charAt(0)));
                assertEquals(0, screen.getButtons());
            }
            for (int layout : new int[]{TouchDeck.PHONE, TouchDeck.GAMEPAD}) {
                profile.touchLayout = layout;
                for (int[] size : new int[][]{{360,640},{640,360},{320,480},{480,320}}) {
                    controls.layout(size[0],size[1]);
                    for (TouchDeck.Key key : controls.deck.getKeys())
                        assertFalse(RectF.intersects(controls.gameArea(),key.bounds));
                }
            }
            controls.cancel();
        });
    }

    @Test public void gameTapOpensMenuButControlSlideAndMultitouchDoNot() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            int[] taps = {0};
            Screen screen = new Screen(101,80,1);
            NativeTouchControls controls = new NativeTouchControls(profile(TouchDeck.PHONE), 1, 8,
                    new MophunInput(() -> screen).newSource(), () -> {}, () -> taps[0]++, () -> {});
            controls.layout(360,640);
            RectF area = controls.gameArea();
            float x = area.centerX(), y = area.centerY();
            at(controls, MotionEvent.ACTION_DOWN, "5");
            event(controls, MotionEvent.ACTION_MOVE, new int[]{0}, x,y);
            event(controls, MotionEvent.ACTION_UP, new int[]{0}, x,y);
            assertEquals(0,taps[0]);
            event(controls, MotionEvent.ACTION_DOWN, new int[]{0}, x,y);
            event(controls, MotionEvent.ACTION_POINTER_DOWN | (1 << 8), new int[]{0,1}, x,y,x+10,y);
            event(controls, MotionEvent.ACTION_POINTER_UP | (1 << 8), new int[]{0,1}, x,y,x+10,y);
            event(controls, MotionEvent.ACTION_UP, new int[]{0}, x,y);
            assertEquals(0,taps[0]);
            event(controls, MotionEvent.ACTION_DOWN, new int[]{0}, x,y);
            event(controls, MotionEvent.ACTION_UP, new int[]{0}, x,y);
            assertEquals(1,taps[0]);
        });
    }
}
