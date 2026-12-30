// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** Compare queued taps with separate updates and genuinely overlapping contacts in two cached games. */
public final class TouchOrderProbe implements PlayerSession.Output {
    private Screen screen;
    private int posts, sounds, samples;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    @Override public boolean present(Screen image) {
        check(image.width == 800 && image.height == 480, "guest buffer");
        screen = image;
        posts++;
        return true;
    }

    @Override public PlayerSession.Voice start(Xap.Sound sound) {
        check(sound.rate == 16000, "effect rate");
        sounds++;
        samples = sound.samples.length;
        return new PlayerSession.Voice() {
            public boolean finished() { return false; }
            public void release() {}
        };
    }

    private int pixel(int x, int y) { return screen.pixels[y * screen.width + x]; }

    private int[] pong(Path file, boolean queued) throws IOException {
        final long step = 28877700L;
        try (PlayerSession player = new PlayerSession(file.toFile(), this)) {
            check(player.game.interval * 100 == step, "PongTwo period");
            player.resume(0);
            player.advance(0);
            check(pixel(420, 302) == 0xfffaebd7, "multiplayer label");
            Touches t = player.game.touches;
            t.event(4, 0, Touches.PRESSED, 590, 270);
            if (!queued) player.advance(step);
            t.event(4, 0, Touches.RELEASED, 590, 270);
            t.event(4, 0, Touches.PRESSED, 590, 270);
            if (!queued) player.advance(2 * step);
            t.event(4, 0, Touches.RELEASED, 590, 270);
            if (!queued) player.advance(3 * step);
            player.advance(4 * step);
            t.event(4, 0, Touches.PRESSED, 760, 60);
            player.advance(5 * step);
            check(posts == (queued ? 3 : 6), "PongTwo posts");
            System.out.printf("PongTwo queued=%s posts=%d effects=%d samples=%d right(650,235)=%08x%n",
                    queued, posts, sounds, samples, pixel(650, 235));
            return screen.pixels.clone();
        }
    }

    private boolean signal(Path file, boolean overlap) throws IOException {
        final long step = 33333300L;
        try (PlayerSession player = new PlayerSession(file.toFile(), this)) {
            check(player.game.interval * 100 == step, "Signal Dock period");
            player.resume(0);
            for (int i = 0; i < 28; i++) player.advance(i * step);
            check(sounds == 0 && pixel(484, 40) == 0xff133d59, "empty score");
            Touches t = player.game.touches;
            t.event(4, 0, Touches.PRESSED, 480, 390);
            if (!overlap) t.event(4, 0, Touches.RELEASED, 480, 390);
            t.event(4, overlap ? 1 : 0, Touches.PRESSED, 480, 390);
            player.advance(28 * step);
            check(posts == 29, "Signal Dock posts");
        }
        int width = 0;
        for (int x = 0; x < 800; x++) if (pixel(x, 396) == 0xff6aebd8) width++;
        Settings save = new Settings(file.getParent().toFile());
        Object caught = save.contains("caught") ? save.get("caught") : null;
        System.out.printf("Signal Dock overlap=%s width=%d effects=%d samples=%d saved=%s%n",
                overlap, width, sounds, samples, caught);
        return width == (overlap ? 212 : 96) && sounds == (overlap ? 1 : 0) &&
                samples == (overlap ? 1920 : 0) && pixel(484, 40) == (overlap ? 0xffffd560 : 0xff133d59) &&
                (overlap ? Integer.valueOf(1).equals(caught) : caught == null);
    }

    public static void main(String[] args) throws IOException {
        Path inputs = Paths.get(args[0]), out = Files.createDirectory(Paths.get(args[1]));
        Path pong = Files.copy(inputs.resolve("PongTwo.xap"), out.resolve("game.xap"));
        TouchOrderProbe control = new TouchOrderProbe(), queued = new TouchOrderProbe();
        int[] reference = control.pong(pong, false);
        check(control.sounds == 1 && control.samples == 32000 && control.pixel(650, 235) == 0xffffac44 &&
                control.pixel(650, 234) == 0xff000000, "separate updates must start two-player mode");
        boolean same = Arrays.equals(reference, queued.pong(pong, true));
        System.out.println("PongTwo identical final pixels=" + same);
        boolean ok = same && queued.sounds == 1 && queued.samples == 32000;
        for (boolean overlap : new boolean[]{false, true}) {
            Path card = Files.createDirectory(out.resolve(overlap ? "overlap" : "successive"));
            Path file = Files.copy(inputs.resolve("SignalDock.xap"), card.resolve("game.xap"));
            ok &= new TouchOrderProbe().signal(file, overlap);
        }
        check(ok, "touch order changed gameplay");
    }
}
