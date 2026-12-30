// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.ControllerZones;

/** Host-only black box checks. The board is read from the rendered lanterns. */
public final class Probe implements Xna.Host {
    private final Path root;
    private int submitted, sounds;
    private boolean drop;
    private Screen last;

    private Probe(Path root) { this.root = root; }

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }

    @Override public boolean present(Screen screen) {
        if (drop) return false;
        check(screen.width == 800 && screen.height == 480, "back buffer");
        last = screen;
        submitted++;
        return true;
    }

    @Override public boolean play(Xap.Sound sound) {
        check(sound.rate == 16000 && sound.samples.length == 1920, "chime format");
        int peak = 0;
        for (short value : sound.samples) peak = Math.max(peak, Math.abs(value));
        check(peak > 13000 && peak <= 14000, "non-silent PCM");
        sounds++;
        return true;
    }

    private void board(int expected) {
        int mask = 0;
        for (int i = 0; i < 15; i++) {
            int x = 160 + (i % 5) * 120, y = 106 + (i / 5) * 120;
            int pixel = last.pixels[x + y * last.width];
            if (pixel == 0xfffff9cc) mask |= 1 << i;
            else check(pixel == 0xff0b233b, "unrecognized lamp at " + i + " color " + Integer.toHexString(pixel));
        }
        check(mask == expected, "board " + Integer.toHexString(mask) + " expected " + Integer.toHexString(expected));
    }

    private void capture(String name, int width, int height) throws IOException {
        Screen.Rect fit = Screen.fit(width, height, last.width, last.height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < fit.height; y++) {
            int row = y * last.height / fit.height * last.width;
            for (int x = 0; x < fit.width; x++)
                image.setRGB(fit.x + x, fit.y + y, last.pixels[row + x * last.width / fit.width]);
        }
        check(Math.abs(Screen.coordinate(fit.width / 2f, fit.width, last.width) - 400) < 1 &&
                Math.abs(Screen.coordinate(fit.height / 2f, fit.height, last.height) - 240) < 1, "touch scaling");
        check(ImageIO.write(image, "png", root.resolve(name + ".png").toFile()), "PNG capture");
    }

    private Xna open(String card) throws IOException {
        return new Xna(root.resolve(card).resolve("game.xap").toFile(), this);
    }

    private static void tap(Xna game, int x, int y) {
        game.touches.event(3, 0, Touches.PRESSED, x, y);
        game.touches.event(3, 0, Touches.RELEASED, x, y);
    }

    /** Use the app's actual button and stick mapper. Only the Android event transport is replaced. */
    static ControllerInput controller(Xna game, float x, float y) {
        Map<Integer, float[]> bindings = new HashMap<>();
        bindings.put(ControllerZones.LEFT_STICK, new float[]{.5f, .5f, .22f});
        bindings.put(96, new float[]{x, y, 0});
        ControllerInput input = new ControllerInput(key -> key == 97 ? 1 : 0, new ControllerInput.Sink() {
            public void press(int key) { game.touches.event(0, 32, Touches.PRESSED, 400, 240); }
            public void release(int key) { game.touches.event(0, 32, Touches.RELEASED, 400, 240); }
            public void repeat(int key) {}
        });
        input.touchZones(new ControllerZones(() -> bindings, new ControllerZones.Surface() {
            public int width() { return 360; }
            public int height() { return 216; }
            public int contacts() { return 8; }
            public void pointer(int slot, int action, int px, int py) {
                int state = action == ControllerZones.DOWN ? Touches.PRESSED :
                        action == ControllerZones.UP ? Touches.RELEASED : Touches.MOVED;
                game.touches.event(0, slot, state, Screen.coordinate(px, width(), 800),
                        Screen.coordinate(py, height(), 480));
            }
        }));
        return input;
    }

    private void first() throws IOException {
        Path card = root.resolve("play");
        check(!Settings.hasOnlyWprData(card.toFile()), "new card");
        Files.createDirectories(card.resolve("saved"));
        check(!Settings.hasOnlyWprData(card.toFile()), "empty WPR directory");
        Files.write(card.resolve("saved/existing"), new byte[]{9, 3, 7});
        check(Settings.hasOnlyWprData(card.toFile()), "WPR data needs a choice");
        Files.write(card.resolve("card.properties"), new byte[]{4, 1});
        try (Xna game = open("play")) {
            check(!game.frame(), "inactive game");
            game.resume();
            check(game.interval == 333333, "guest interval");
            for (int i = 0; i < 30; i++) check(game.frame(), "frame " + i);
            check(submitted == 30 && Long.getLong("abyssme.wp7.frames", -1) == 30L, "FPS source");
            board(0x73e7);
            capture("board", 800, 480);
            capture("phone", 360, 800);
            capture("square", 720, 720);
            capture("landscape", 960, 540);
            drop = true;
            check(!game.frame() && Long.getLong("abyssme.wp7.frames", -1) == 30L, "unposted frame");
            drop = false;
            ControllerInput pad = controller(game, .2f, .25f);
            pad.axes(1, 1, 0, 0, 0, 0, 0);
            check(game.frame() && sounds == 1, "stick center");
            board(0x6223);
            pad.axes(1, -1, 0, 0, 0, 0, 0);
            check(game.frame() && sounds == 1, "held press");
            board(0x6223);
            pad.key(1, 96, true, false);
            check(game.frame() && sounds == 2, "second contact");
            board(0x6200);
            pad.clear();
            check(game.frame() && sounds == 2, "release");
            check(Files.isRegularFile(card.resolve("portable-settings.bin")), "explicit settings save");
            check(!Settings.hasOnlyWprData(card.toFile()), "portable progress takes precedence");
            tap(game, 640, 360);
            game.pause();
            check(!game.frame() && Long.getLong("abyssme.wp7.frames", -1) == 34L, "pause");
            game.resume();
            check(game.frame() && sounds == 2, "resume without stale tap");
            board(0x6200);
        }
        check(submitted == 35 && Long.getLong("abyssme.wp7.frames", -1) == 35L, "presentation count");
        System.out.println("play: board 73e7 -> 6223 -> 6200, 35 submitted, 1 dropped, 2 PCM effects, pause/resume OK");
    }

    private void restore() throws IOException {
        Path card = root.resolve("play"), save = card.resolve("portable-settings.bin");
        check(Arrays.equals(Files.readAllBytes(card.resolve("saved/existing")), new byte[]{9, 3, 7}), "WPR save");
        check(Arrays.equals(Files.readAllBytes(card.resolve("card.properties")), new byte[]{4, 1}), "library metadata");
        Path copy = root.resolve("copy");
        Files.createDirectory(copy);
        Files.copy(save, copy.resolve("portable-settings.bin"));
        Files.copy(card.resolve("game.xap"), copy.resolve("game.xap"));
        try (Xna game = open("play")) {
            game.resume();
            check(game.frame(), "cold frame");
            board(0x6200);
            ControllerInput pad = controller(game, .8f, .75f);
            pad.key(1, 96, true, false);
            pad.key(1, 96, false, false);
            check(game.frame() && sounds == 1, "short tap");
            check(last.pixels[400 + 190 * 800] == 0xff9fe8dd, "puzzle clear banner");
            capture("solved", 800, 480);
            check(game.frame() && sounds == 1, "release did not reset");
            pad.key(1, 97, true, false);
            pad.key(1, 97, false, false);
            check(game.frame() && sounds == 2, "replay");
            board(0x73e7);
        }
        try (Xna game = open("copy")) {
            game.resume();
            game.frame();
            board(0x6200);
        }
        try (Xna game = open("separators")) {
            game.resume();
            game.frame();
            board(0x73e7);
        }
        try (Xna game = open("pause-save")) {
            game.resume();
            tap(game, 400, 240);
            game.frame();
            board(0x6223);
            check(!Files.exists(root.resolve("pause-save/portable-settings.bin")), "unsaved until pause");
            game.pause();
        }
        try (Xna game = open("pause-save")) {
            game.resume();
            game.frame();
            board(0x6223);
        }
        System.out.println("restore: fresh JVM 6200 -> clear -> replay, independent copy and pause save OK");
        Path staged = root.resolve("unsupported/portable-settings.bin");
        Files.copy(save, staged);
        reject("unsupported", "SuppressDraw");
        check(Arrays.equals(Files.readAllBytes(save), Files.readAllBytes(staged)), "failed tick kept previous save");
        reject("loop", "instruction limit");
        reject("wrong-entry", "entry class not found");
        reject("silverlight", "managed Windows Phone XNA");
        reject("compressed", "uncompressed");
        reject("wrong-type", "does not match Content.Load");
        Path invalid = root.resolve("copy/portable-settings.bin");
        Files.write(invalid, new byte[]{1, 2, 3, 4});
        reject("copy", "save format");
        check(Arrays.equals(Files.readAllBytes(invalid), new byte[]{1, 2, 3, 4}), "unknown save unchanged");
        check(Long.getLong("abyssme.wp7.frames", -1) == submitted, "failed frames did not advance FPS");
        System.out.println("limits: unsupported call, loop, wrong entry, Silverlight, compressed XNB, wrong type, unknown save OK");
        clock();
    }

    private void clock() throws IOException {
        Xna.Host portrait = new Xna.Host() {
            public boolean present(Screen screen) {
                check(screen.width == 480 && screen.height == 800, "portrait back buffer");
                last = screen;
                submitted++;
                return true;
            }
            public boolean play(Xap.Sound sound) { throw new AssertionError("clock sound"); }
        };
        try (Xna game = new Xna(root.resolve("clock/game.xap").toFile(), portrait)) {
            game.resume();
            check(game.frame() && last.pixels[0] == 0xff501e46, "first clock tick");
            check(game.frame() && last.pixels[479] == 0xffa01e46, "second clock tick");
            check(!game.frame() && game.exited && !game.frame(), "guest exit");
            check(Long.getLong("abyssme.wp7.frames", -1) == submitted, "exit did not post a frame");
        }
        System.out.println("clock: portrait 480x800, two timed colors and guest exit OK");
    }

    private void reject(String card, String message) throws IOException {
        int before = submitted;
        try (Xna game = open(card)) {
            game.resume();
            tap(game, 400, 240);
            game.frame();
            throw new AssertionError("accepted " + card);
        } catch (IOException | IllegalArgumentException e) {
            check(e.getMessage().contains(message), card + " failed for a different reason: " + e);
            check(submitted == before, "unexpected submission");
        }
    }

    private static void contacts() {
        Touches fingers = new Touches();
        fingers.event(0, 0, Touches.PRESSED, 1, 2);
        fingers.event(0, 0, Touches.MOVED, 10, 20);
        fingers.event(5, 0, Touches.PRESSED, 4, 6);
        Touches.Contact[] a = fingers.snapshot();
        check(a.length == 2 && a[0].id != a[1].id && a[0].position.x == 1 && a[1].state == 2, "contacts");
        fingers.cancel(5);
        Touches.Contact[] b = fingers.snapshot();
        check(b[0].id == a[0].id && b[0].position.y == 20 && b[0].state == 1 && b[1].state == 3, "drag and cancel");
        check(fingers.snapshot().length == 1, "cancel only one device");
        fingers.clear();
        check(fingers.snapshot().length == 0, "clear");
        fingers.event(0, 0, Touches.PRESSED, 400, 240);
        fingers.cancel(0);
        check(fingers.snapshot().length == 0, "no press from a cancelled pending contact");
    }

    public static void main(String[] args) throws IOException {
        Probe probe = new Probe(Paths.get(args[0]));
        contacts();
        if ("play".equals(args[1])) probe.first();
        else if ("restore".equals(args[1])) probe.restore();
        else throw new IllegalArgumentException("Use play or restore");
    }
}
