package ru.playsoftware.j2meloader.input;

import android.view.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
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
}
