// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import ru.playsoftware.j2meloader.input.ControllerInput;

/** Read the prepared, local-only game's pixels and effect buffers through the real player scheduler. */
public final class PongProbe implements PlayerSession.Output {
    private static final long STEP = 28877700;
    private static final int RED = 0xffff5060, ORANGE = 0xffffac44, ACTIVE = 0xff64fedd, IDLE = 0xff63839d;
    private final List<Integer> lengths = new ArrayList<>();
    private final Path root;
    private final long initial = Long.getLong("abyssme.wp7.frames", 0);
    private PlayerSession session;
    private Screen screen;
    private int posts, live, ticks, peak;
    private long now = Long.MAX_VALUE - 5 * STEP;
    private boolean drop, original;

    private PongProbe(Path root) { this.root = root; }

    private static void check(boolean ok, String context) {
        if (!ok) throw new AssertionError(context);
    }

    @Override public boolean present(Screen image) {
        if (drop) return false;
        check(image.width == 800 && image.height == 480, "guest buffer");
        screen = image;
        posts++;
        return true;
    }

    @Override public PlayerSession.Voice start(Xap.Sound effect) {
        int samples = effect.samples.length;
        check(effect.rate == 16000 && samples > 0, "effect format");
        int amplitude = 0;
        for (short value : effect.samples) amplitude = Math.max(amplitude, Math.abs(value));
        check(amplitude > 11000 && amplitude <= 12000, "PCM peak");
        lengths.add(samples);
        peak = Math.max(peak, ++live);
        return new PlayerSession.Voice() {
            private final long end = now + samples * 62500L;
            private boolean released;
            public boolean finished() { return now - end >= 0; }
            public void release() {
                check(!released, "double release");
                released = true;
                live--;
            }
        };
    }

    private void advance(int steps) throws IOException {
        int previous = posts;
        now += STEP * steps;
        session.advance(now);
        ticks += Math.max(1, steps);
        check(posts == previous + (drop ? 0 : 1), "post count at " + ticks);
        check(Long.getLong("abyssme.wp7.frames", 0) == initial + posts, "FPS at " + ticks);
        check(session.delayMillis(now) == 29, "next callback at " + ticks);
    }

    private void touch(int state, int x, int y) {
        session.game.touches.event(4, 0, state, x, y);
    }

    private void pixel(int x, int y, int expected) {
        int actual = screen.pixels[y * 800 + x];
        check(actual == expected, "tick " + ticks + " at " + x + "," + y +
                " expected " + Integer.toHexString(expected) + " got " + Integer.toHexString(actual));
    }

    private void paddle(int x, int y, int color) {
        pixel(x, y - 1, 0xff000000);
        pixel(x, y, color);
        pixel(x + 19, y + 99, color);
        pixel(x, y + 100, 0xff000000);
    }

    private void arrow(int x, int y, boolean down, int color) {
        // The generated 36 x 24 triangles in compat.py at PongTwo's 9/10 scale.
        // Map pixel centers with integer arithmetic, including a transparent margin.
        for (int dy = -1; dy <= 22; dy++) {
            int row = Math.floorDiv(10 * dy + 5, 9);
            int i = down ? 19 - row : row - 4;
            for (int dx = -1; dx <= 34; dx++) {
                int column = Math.floorDiv(10 * dx + 5, 9);
                boolean covered = i >= 0 && i < 16 && column >= 17 - i && column <= 18 + i;
                pixel(x + dx, y + dy, covered ? color : 0xff000000);
            }
        }
    }

    private void arrows(boolean pressed) {
        arrow(45, 50, false, IDLE);
        arrow(45, 420, true, pressed ? ACTIVE : IDLE);
        arrow(750, 45, false, pressed ? ACTIVE : IDLE);
        arrow(750, 420, true, IDLE);
    }

    private void capture(String name) throws IOException {
        BufferedImage image = new BufferedImage(800, 480, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 800, 480, screen.pixels, 0, 800);
        String suffix = (original ? "original-" : "") + name + ".png";
        check(ImageIO.write(image, "png", root.resolve(suffix).toFile()), "capture");
    }

    private void menu() {
        if (original) {
            pixel(140, 90, 0xfffaebd7); // Centered title
            pixel(154, 284, 0xfffaebd7);
            pixel(150, 320, 0xfffaebd7); // Second line of the left label
            pixel(420, 302, 0xfffaebd7);
        } else pixel(120, 325, 0xfffaebd7);
    }

    private void rally(boolean late) throws IOException {
        String suffix = late ? "-late" : "-regular";
        touch(Touches.PRESSED, 590, 270);
        advance(1);
        if (original) pixel(420, 302, 0xff8b0000);
        touch(Touches.RELEASED, 590, 270);
        advance(1);
        menu();
        check(lengths.isEmpty(), "one tap stays on menu");
        touch(Touches.PRESSED, 590, 270);
        advance(1);
        touch(Touches.RELEASED, 590, 270);
        pixel(401, 261, -1);
        check(live == 1 && lengths.get(0) == 32000, "opening effect");
        ControllerInput controller = Probe.controller(session.game, .125f, .94f);
        controller.key(1, 96, true, false);
        touch(Touches.PRESSED, 760, 60);
        for (int move = 1; move <= 12; move++) {
            if (late && move % 4 != 0) continue;
            advance(late ? 4 : 1);
            paddle(100, 240 + 5 * move, RED);
            paddle(650, 240 - 5 * move, ORANGE);
            pixel(401 - 4 * move, 261 + 4 * move, -1);
        }
        if (original) arrows(true);
        else {
            pixel(62, 434, ACTIVE);
            pixel(767, 56, ACTIVE);
        }
        capture("controls" + suffix);
        controller.clear();
        session.game.touches.cancel(4);
        for (int move = 13; move <= 65; move++) advance(1);
        paddle(100, 300, RED);
        paddle(650, 180, ORANGE);
        check(lengths.size() == 1 && live == 1, "no early collision");
        advance(1);
        pixel(137, 381, -1);
        if (original) arrows(false);
        check(lengths.size() == 2 && lengths.get(1) == 1600 && live == 2, "overlapping hit");
        capture("collision" + suffix);
        advance(1);
        // The original chooses a random vertical direction and a horizontal speed of 7 to 12.
        if (original) {
            pixel(120, 373, 0xff000000);
            pixel(146, 373, -1);
        } else pixel(160, 379, -1);
        check(live == 2, "both voices still active");
        for (int i = 0; i < 3; i++) advance(1);
        check(live == 0, "both effects have finished");
        drop = true;
        advance(1);
        drop = false;
        touch(Touches.PRESSED, 50, 40);
        session.pause();
        now += 10000000000L;
        int before = posts;
        session.advance(now);
        check(posts == before, "pause");
        session.resume(now);
        advance(0);
        paddle(100, 300, RED);
        paddle(650, 180, ORANGE);
        check(Long.getLong("abyssme.wp7.frames", 0) == initial + posts, "resume FPS");
    }

    private void solo() throws IOException {
        touch(Touches.PRESSED, 220, 270);
        for (int i = 0; i < 35; i++) advance(1);
        check(lengths.isEmpty(), "hold threshold");
        advance(1);
        check(lengths.size() == 1, "held to select solo");
        touch(Touches.MOVED, 70, 60);
        advance(1);
        paddle(100, 233, RED);
        // Two independent direction checks cancel out on the first four-pixel move.
        paddle(650, 240, ORANGE);
        touch(Touches.RELEASED, 70, 60);
        advance(1);
        paddle(650, 248, ORANGE);
        for (int i = 3; i <= 71; i++) advance(1);
        check(lengths.size() == 2 && lengths.get(1) == 4800, "miss effect");
        if (original) pixel(562, 125, 0xffffff00);
        else pixel(615, 32, 0xffffff00);
        pixel(401, 261, -1);
        capture("solo-score");
        int moves = 71;
        while (moves < 2000 && (original ? screen.pixels[222 * 800 + 272] != 0xfffaebd7 :
                screen.pixels[0] == 0xff000000)) {
            advance(1);
            moves++;
        }
        if (original) {
            pixel(272, 222, 0xfffaebd7);
            int last = lengths.get(lengths.size() - 1);
            check(last == 6400 || last == 8000, "winner effect");
            check(lengths.get(lengths.size() - 2) == (last == 6400 ? 4800 : 3200), "last point");
            int points = 0;
            for (int length : lengths) if (length == (last == 6400 ? 4800 : 3200)) points++;
            check(points == 10, "winner score");
            // The game subtracts 20 along with half the winner label's measured width.
            pixel(last == 6400 ? 212 : 296, 272, 0xfffaebd7);
        } else {
            pixel(0, 0, 0xff0c1828);
            pixel(120, 325, 0xff0c1828);
        }
        capture("solo-end");
        touch(Touches.PRESSED, 400, 240);
        advance(1);
        touch(Touches.RELEASED, 400, 240);
        advance(1);
        touch(Touches.PRESSED, 400, 240);
        advance(1);
        touch(Touches.RELEASED, 400, 240);
        advance(1);
        menu();
        capture("solo-menu");
        System.out.println("Solo round ended after " + moves + " play ticks and returned to the menu");
    }

    private boolean highlighted(int left) {
        for (int y = 125; y < 167; y += 6)
            for (int x = left; x < left + 30; x += 6)
                if (screen.pixels[y * 800 + x] == 0xffffff00) return true;
        return false;
    }

    /** Continue the two-player rally after resume. Each point highlights the scoring side except the last. */
    private void finishDuel() throws IOException {
        int red = 0, orange = 0;
        while (ticks < 2000) {
            int before = lengths.size();
            advance(1);
            if (before == lengths.size() || lengths.get(before) == 1600) continue;
            check(lengths.get(before) == 3200 || lengths.get(before) == 4800, "duel point effect");
            if (screen.pixels[222 * 800 + 272] == 0xfffaebd7) {
                boolean redWon = screen.pixels[272 * 800 + 296] == 0xfffaebd7 &&
                        screen.pixels[272 * 800 + 264] == 0xff000000;
                pixel(redWon ? 296 : 264, 272, 0xfffaebd7);
                if (redWon) red++;
                else orange++;
                break;
            }
            boolean left = highlighted(200);
            check(left != highlighted(550), "one highlighted score");
            if (left) red++;
            else orange++;
            check(red < 10 && orange < 10, "missed duel ending");
        }
        check(Math.max(red, orange) == 10, "duel winner");
        capture("duel-end");
        touch(Touches.PRESSED, 400, 240);
        for (int i = 0; i < 36; i++) advance(1);
        touch(Touches.RELEASED, 400, 240);
        advance(1);
        menu();
        capture("duel-menu");
        System.out.println("Two players finished " + red + " to " + orange + " and returned to the menu");
    }

    private void run(String mode) throws IOException {
        original = mode.startsWith("original");
        Path file = root.resolve(original ? "original/game.xap" : "adapted/game.xap");
        try (PlayerSession player = new PlayerSession(file.toFile(), this)) {
            session = player;
            check(player.game.interval * 100 == STEP, "custom period");
            player.advance(now);
            check(posts == 0, "initial pause");
            player.resume(now);
            advance(0);
            player.advance(now + STEP - 1);
            check(posts == 1 && player.delayMillis(now + STEP - 1) == 1, "early wake");
            menu();
            if (original) capture("menu");
            if (mode.endsWith("solo")) solo();
            else rally(mode.endsWith("late"));
            if (mode.equals("original-duel")) finishDuel();
        }
        check(live == 0 && !Files.exists(file.resolveSibling("portable-settings.bin")), "clean shutdown");
        System.out.println(mode + " ticks=" + ticks + " posted=" + posts + " effects=" + lengths +
                " peak voices=" + peak + " live=" + live);
    }

    public static void main(String[] args) throws IOException {
        Path root = Paths.get(args[0]);
        PongProbe probe = new PongProbe(root);
        check(args[1].matches("original(-late|-solo|-duel)?|solo|late|regular"), "mode");
        probe.run(args[1]);
    }
}
