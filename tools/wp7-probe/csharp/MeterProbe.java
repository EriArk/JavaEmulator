// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Deterministic time, voice exhaustion, failed audio and pause saves with an original compiled guest. */
public final class MeterProbe implements PlayerSession.Output {
    private final PlayerSession session;
    private final Path save;
    private int posts, pixel, live, opened, closed;
    private boolean decline, completeFirst;

    private MeterProbe(Path root) throws IOException {
        save = root.resolve("portable-settings.bin");
        session = new PlayerSession(root.resolve("game.xap").toFile(), this);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    @Override public boolean present(Screen image) {
        check(image.width == 80 && image.height == 48, "meter size");
        posts++;
        pixel = image.pixels[0];
        return true;
    }

    @Override public PlayerSession.Voice start(Xap.Sound effect) {
        check(effect.rate == 16000 && effect.samples.length == 32000, "two second PCM");
        if (decline) return null;
        check(++live <= 16, "phone sound limit");
        int id = ++opened;
        return new PlayerSession.Voice() {
            private boolean released;
            public boolean finished() { return id == 1 && completeFirst; }
            public void release() {
                check(!released, "released twice");
                released = true;
                live--;
                closed++;
            }
        };
    }

    private void tick(long ms, int ticks, int effects, boolean played) throws IOException {
        int before = posts;
        session.advance(ms * 1000000);
        check(posts == before + 1 && posts == Long.getLong("abyssme.wp7.frames", 0), "presentation at " + ms);
        int expected = 0xff000000 | ticks << 16 | effects << 8 | (played ? 255 : 0);
        check(pixel == expected, "at " + ms + " expected " + Integer.toHexString(expected) +
                " got " + Integer.toHexString(pixel));
    }

    private void savedBeat(int expected) throws IOException {
        Settings saved = new Settings(save.getParent().toFile());
        check(Integer.valueOf(expected).equals(saved.get("beat")), "saved beat " + expected);
    }

    private void first() throws IOException {
        check(!Files.exists(save), "use a fresh card");
        session.resume(0);
        for (int i = 0; i < 16; i++) tick(i * 20, i + 1, i + 1, true);
        tick(320, 17, 16, false);
        check(live == 16 && closed == 0, "a full mixer must not steal an effect");
        completeFirst = true;
        decline = true;
        tick(340, 18, 16, false);
        check(live == 15 && closed == 1, "failed output must leave its slot free");
        decline = false;
        tick(360, 19, 17, true);
        tick(1383, 23, 17, false);
        check(session.delayMillis(1383000000L) == 17, "late callback kept its phase");
        session.game.touches.event(1, 0, Touches.PRESSED, 10, 20);
        tick(1460, 24, 17, false);
        check(session.delayMillis(1460000000L) == 50, "new interval took effect");
        check(!Files.exists(save), "no explicit save");
        session.pause();
        check(Files.isRegularFile(save) && closed == 17 && live == 0, "pause save and release");
        savedBeat(24);
        session.advance(10000000000L);
        check(posts == 21 && opened == 17, "paused output");
        session.resume(10000000000L);
        tick(10000, 25, 18, true);
        check(session.delayMillis(10000000000L) == 50, "pause cleared the held touch");
        System.out.println("Meter capacity, decline, reuse, bounded catch-up, interval change and pause passed");
    }

    private void second() throws IOException {
        savedBeat(25);
        session.resume(0);
        tick(0, 26, 1, true);
        session.game.touches.event(1, 0, Touches.PRESSED, 70, 20);
        session.advance(80000000);
        session.advance(100000000);
        check(session.game.exited && posts == 1 && Long.getLong("abyssme.wp7.frames", 0) == 1, "exit in backlog");
        check(opened == 2, "no further updates after exit");
        savedBeat(27);
        System.out.println("Meter resumed at beat 26 and exited during catch-up");
    }

    public static void main(String[] args) throws IOException {
        MeterProbe probe = new MeterProbe(Paths.get(args[0]));
        try {
            if ("first".equals(args[1])) probe.first();
            else if ("second".equals(args[1])) probe.second();
            else throw new IllegalArgumentException("Use first or second");
        } finally { probe.session.close(); }
        probe.session.resume(0);
        probe.session.advance(0);
        probe.session.close();
        check(probe.closed == probe.opened && probe.live == 0, "close released all voices");
    }
}
