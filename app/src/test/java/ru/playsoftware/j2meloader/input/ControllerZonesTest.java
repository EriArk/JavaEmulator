package ru.playsoftware.j2meloader.input;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ControllerZonesTest {
    private final List<String> events = new ArrayList<>();
    private final Map<Integer,float[]> bindings = new HashMap<>();
    private int capacity = 2;
    private final ControllerInput pad = new ControllerInput(key -> 5, new ControllerInput.Sink() {
        public void press(int k) { events.add("key down"); }
        public void release(int k) { events.add("key up"); }
        public void repeat(int k) { events.add("repeat"); }
    });
    public ControllerZonesTest() {
        pad.touchZones(new ControllerZones(() -> bindings,new ControllerZones.Surface() {
            public int width() { return 201; }
            public int height() { return 101; }
            public int contacts() { return capacity; }
            public void pointer(int slot,int action,int x,int y) { events.add(slot+"/"+action+"@"+x+","+y); }
        }));
    }
    private void bind(int source) { bindings.put(source,new float[]{.5f,.5f,.25f}); }
    private void expect(String... expected) { assertEquals(Arrays.asList(expected),events); events.clear(); }

    @Test public void mappingPriorityFollowsDpadComponentsAndStickOwnership() {
        bind(19);
        assertTrue(ControllerZones.overrides(bindings, ControllerInput.DPAD_UL));
        assertTrue(ControllerZones.overrides(bindings, ControllerInput.DPAD_UR));
        assertFalse(ControllerZones.overrides(bindings, ControllerInput.DPAD_DL));
        bind(ControllerZones.DPAD_STICK);
        assertTrue(ControllerZones.overrides(bindings, ControllerInput.DPAD_DL));
        assertTrue(ControllerZones.overrides(bindings, 22));
        bind(ControllerZones.RIGHT_STICK);
        assertTrue(ControllerZones.overrides(bindings, ControllerInput.RIGHT_STICK_DR));
        assertFalse(ControllerZones.overrides(bindings, ControllerInput.STICK_DR));
        bindings.put(96, new float[]{.5f, Float.NaN, .1f});
        assertFalse(ControllerZones.overrides(bindings, 96));
        assertFalse(ControllerZones.overrides(null, 96));
    }

    @Test public void faceButtonsHoldAndUnboundButtonsStillUseGuestKeys() {
        bind(96); pad.key(1,96,true,false); pad.key(1,96,true,true);
        pad.key(2,96,true,false); pad.removeDevice(1); expect("0/0@100,50");
        pad.key(2,96,false,false); expect("0/1@100,50");
        pad.key(1,97,true,false); pad.clear(); expect("key down","key up");
    }
    @Test public void mappedHatAndDigitalDpadShareOneTouch() {
        bind(19); pad.key(1,19,true,false); pad.axes(1,0,0,0,-1,0,0);
        pad.key(1,19,false,false); expect("0/0@100,50");
        pad.axes(1,0,0,0,0,0,0); expect("0/1@100,50");
    }
    @Test public void bothSticksUseIndependentContactsAndCircularReach() {
        bind(ControllerZones.LEFT_STICK); bind(ControllerZones.RIGHT_STICK);
        pad.axes(1,1,0,0,0,0,0,0,-1);
        expect("0/0@100,50","0/2@125,50","1/0@100,50","1/2@100,25");
        pad.axes(2,0,0,0,0,0,0,0,0); expect();
        pad.axes(1,.1f,0,0,0,0,0,1,1);
        expect("0/1@125,50","1/2@118,68");
        pad.removeDevice(1); expect("1/1@118,68");
    }
    @Test public void singleStylusAndPauseDoNotReleaseAnotherInput() {
        capacity=1; bind(96); bind(97); pad.key(1,96,true,false);
        pad.key(1,97,true,false); pad.key(1,97,false,false); expect("0/0@100,50");
        bindings.clear(); pad.clear(); expect("0/1@100,50");
    }
    @Test public void deadzoneAndScreenEdges() {
        bindings.put(ControllerZones.RIGHT_STICK,new float[]{1,0,.5f});
        pad.axes(1,0,0,0,0,0,0,.1f,0); expect();
        pad.axes(1,0,0,0,0,0,0,1,-1); expect("0/0@200,0");
        pad.clear(); expect("0/1@200,0");
    }

    @Test public void dpadSimulatesOneCircularStickWithoutReplacingSavedButtonZones() {
        bind(19); bind(ControllerZones.DPAD_STICK);
        for(int code=19;code<=22;code++) assertTrue(pad.hasTouchButton(code));
        pad.key(1,19,true,false);
        pad.key(1,19,true,true);
        pad.key(1,22,true,false);
        pad.key(1,19,false,false);
        pad.key(1,22,false,false);
        expect("0/0@100,50","0/2@100,25","0/2@118,32","0/2@125,50","0/1@125,50");
        bindings.remove(ControllerZones.DPAD_STICK);
        pad.key(1,19,true,false); pad.key(1,19,false,false);
        expect("0/0@100,50","0/1@100,50");
    }

    @Test public void duplicateHatAndKeysDoNotLiftAndDeviceRemovalReleasesOnlyItsSources() {
        bind(ControllerZones.DPAD_STICK); bind(96);
        pad.axes(1,0,0,-1,0,0,0);
        pad.key(1,21,true,false);
        pad.key(2,96,true,false);
        pad.axes(1,0,0,0,0,0,0);
        pad.key(2,20,true,false);
        pad.removeDevice(1);
        expect("0/0@100,50","0/2@75,50","1/0@100,50","0/2@100,75");
        pad.key(2,20,false,false);
        pad.clear();
        expect("0/1@100,75","1/1@100,50");
    }

    @Test public void stickModeDoesNotStealAnalogContactOrLeaveAnActiveDragOnPause() {
        bind(ControllerZones.DPAD_STICK); bind(ControllerZones.LEFT_STICK);
        pad.axes(3,1,0,0,1,0,0);
        pad.key(3,19,true,false);
        expect("0/0@100,50","0/2@125,50","1/0@100,50","1/2@100,75","1/1@100,75");
        pad.axes(3,0,0,0,0,0,0);
        pad.clear();
        expect("0/1@125,50","0/0@100,50","0/2@100,25","0/1@100,25");
    }
}
