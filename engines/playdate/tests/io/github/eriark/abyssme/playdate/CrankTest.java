/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

import org.junit.Test;
import ru.playsoftware.j2meloader.input.RotaryGesture;
import static org.junit.Assert.*;

public class CrankTest {
    @Test public void shouldersUseRealTimeAcrossFramesAndStopOnRelease() {
        for (int frames : new int[]{1, 30, 120}) {
            Crank crank = new Crank();
            crank.shoulder(true,true,0);
            float total = 0;
            for (int i=1; i<=frames; i++) total += crank.consume(i*1_000_000_000L/frames);
            crank.shoulder(false,true,1_000_000_000L);
            assertEquals(0, crank.consume(2_000_000_000L), .001);
            crank.shoulder(true,false,2_000_000_000L);
            crank.shoulder(false,false,2_500_000_000L);
            assertEquals(-90, crank.consume(5_000_000_000L), .001);
            assertEquals(180, total, .001);
            assertEquals(90, crank.angle, .01);
        }
    }

    @Test public void circlesWrapReverseAndIgnoreCenterAndParkedStick() {
        RotaryGesture g = new RotaryGesture();
        assertEquals(0, g.sample(1,0), 0);
        assertEquals(90, g.sample(0,1), .001);
        assertEquals(90, g.sample(-1,0), .001);
        assertEquals(90, g.sample(0,-1), .001);
        assertEquals(90, g.sample(1,0), .001);
        assertEquals(-90, g.sample(0,-1), .001);
        assertEquals(0, g.sample(0,-1), 0);
        assertEquals(0, g.sample(.01f,.03f), 0);
        assertEquals(0, g.sample(0,1), 0);
    }
}
