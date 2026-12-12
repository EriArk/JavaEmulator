package ru.playsoftware.j2meloader.input;

import android.view.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import java.io.File;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.handheld.GuestTouchEvents;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ControllerZoneGestureTest {
    @Test public void manualFingerButtonAndStickAreOneAndroidGesture() {
        android.app.Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        ins.runOnMainSync(() -> {
            List<String> phases = new ArrayList<>();
            View guest = new View(ins.getTargetContext()) {
                @Override public boolean onTouchEvent(MotionEvent e) {
                    int index = e.getActionIndex();
                    phases.add(e.getActionMasked()+"/"+e.getPointerCount()+"/"+e.getPointerId(index));
                    assertTrue(e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN));
                    return true;
                }
            };
            GuestTouchEvents contacts = new GuestTouchEvents();
            contacts.send(guest,32,0,60,30);
            contacts.send(guest,2,0,12,80);
            contacts.send(guest,33,0,40,80);
            contacts.send(guest,32,2,70,30);
            contacts.send(guest,2,1,12,80);
            contacts.send(guest,33,1,40,80);
            contacts.send(guest,32,1,70,30);
            assertEquals(Arrays.asList("0/1/0","5/2/1","5/3/2","2/3/1","6/3/1","6/2/2","1/1/0"),phases);
        });
    }

    @Test public void savedDpadProducesOneContinuousTouchAcrossTurns() throws Exception {
        android.app.Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        File folder = Files.createTempDirectory(ins.getTargetContext().getCacheDir().toPath(), "stick").toFile();
        try {
            ProfileModel draft = new ProfileModel(folder);
            draft.controllerTouchZones = new HashMap<>();
            draft.controllerTouchZones.put(KeyEvent.KEYCODE_DPAD_UP, new float[]{.1f,.1f,.1f});
            draft.controllerTouchZones.put(ControllerZones.DPAD_STICK, new float[]{.25f,.5f,.2f});
            assertTrue(ProfilesManager.saveConfig(draft));
            ProfileModel game = ProfilesManager.loadConfig(folder);
            assertNotNull(game);
            assertTrue(game.controllerTouchZones.containsKey(KeyEvent.KEYCODE_DPAD_UP));
            ins.runOnMainSync(() -> {
                List<String> events = new ArrayList<>();
                View guest = new View(ins.getTargetContext()) {
                    @Override public boolean onTouchEvent(MotionEvent e) {
                        assertTrue(e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN));
                        assertEquals(1, e.getPointerCount());
                        events.add(e.getActionMasked() + "/" + (int)e.getX() + "/" + (int)e.getY());
                        return true;
                    }
                };
                GuestTouchEvents touches = new GuestTouchEvents();
                ControllerInput pad = new ControllerInput(key -> key, new ControllerInput.Sink() {
                    public void press(int key) { fail("Unexpected key press"); }
                    public void repeat(int key) { fail("Unexpected key repeat"); }
                    public void release(int key) { fail("Unexpected key release"); }
                });
                pad.touchZones(new ControllerZones(() -> game.controllerTouchZones, new ControllerZones.Surface() {
                    public int width() { return 201; }
                    public int height() { return 101; }
                    public int contacts() { return 2; }
                    public void pointer(int slot, int action, int x, int y) {
                        touches.send(guest, 32 + slot, action, x, y);
                    }
                }));
                pad.key(1, KeyEvent.KEYCODE_DPAD_UP, true, false);
                pad.key(1, KeyEvent.KEYCODE_DPAD_RIGHT, true, false);
                pad.key(1, KeyEvent.KEYCODE_DPAD_UP, false, false);
                pad.key(1, KeyEvent.KEYCODE_DPAD_RIGHT, false, false);
                assertEquals(Arrays.asList("0/50/50", "2/50/30", "2/64/36", "2/70/50", "1/70/50"), events);
            });
        } finally {
            for (File child : Objects.requireNonNull(folder.listFiles())) child.delete();
            folder.delete();
        }
    }
}
