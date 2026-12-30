// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.io.File;
import java.io.IOException;

/** Compare motion from Update with the clock seen by Draw across rate changes. */
public final class StepChangeProbe implements PlayerSession.Output {
    private int posts, pixel;

    @Override public boolean present(Screen screen) {
        posts++;
        pixel = screen.pixels[0];
        return true;
    }

    @Override public PlayerSession.Voice start(Xap.Sound effect) {
        throw new AssertionError("Unexpected sound");
    }

    private void tick(PlayerSession session, long ms, int total, int elapsed, int next) throws IOException {
        int before = posts;
        long now = ms * 1000000;
        session.advance(now);
        if (posts != before + 1 || session.delayMillis(now) != next)
            throw new AssertionError("Unexpected post count or deadline at " + ms + " ms");
        int expected = 0xff000000 | total << 16 | total << 8 | elapsed;
        if (pixel != expected)
            throw new AssertionError("At " + ms + " ms expected distance/total/elapsed " +
                    total + "/" + total + "/" + elapsed + ", got " + (pixel >> 16 & 255) +
                    "/" + (pixel >> 8 & 255) + "/" + (pixel & 255));
    }

    private void run(File game) throws IOException {
        try (PlayerSession session = new PlayerSession(game, this)) {
            Touches touches = session.game.touches;
            session.resume(0);
            tick(session, 0, 20, 20, 20);
            touches.event(1, 0, Touches.PRESSED, 10, 10);
            tick(session, 80, 40, 20, 50); // The first of four due steps changes the rate.
            touches.event(1, 0, Touches.RELEASED, 10, 10);
            session.advance(129000000);
            if (posts != 2) throw new AssertionError("Posted before the new deadline");
            tick(session, 130, 90, 50, 50);
            touches.event(1, 0, Touches.PRESSED, 10, 10);
            tick(session, 180, 140, 50, 20);
            touches.event(1, 0, Touches.RELEASED, 10, 10);
            tick(session, 240, 200, 20, 20); // Three updates, one post.
        }
    }

    public static void main(String[] args) throws IOException {
        new StepChangeProbe().run(new File(args[0]));
        System.out.println("StepChange passed: 7 updates, 5 posts, 200 units in 200 ms");
    }
}
