// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;
import ru.playsoftware.j2meloader.input.ControllerInput;

public final class SignalProbe implements Xna.Host {
    private static final int SEA = 0xff133d59, LIGHT = 0xffffd560, HULL = 0xff6aebd8;
    private final Path output;
    private final Xna game;
    private int frames, effects, rate;
    private Screen image;

    private SignalProbe(Path root, Path card) throws IOException {
        output = root;
        game = new Xna(card.resolve("game.xap").toFile(), this);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    @Override public boolean present(Screen screen) {
        check(screen.width == 800 && screen.height == 480, "Signal Dock back buffer");
        frames++;
        image = screen;
        return true;
    }

    @Override public boolean play(Xap.Sound sound) {
        rate = sound.rate;
        check(sound.samples.length == 1920, "effect duration");
        int peak = 0;
        for (short sample : sound.samples) peak = Math.max(peak, Math.abs(sample));
        check(peak > 6500 && peak <= 7000, "half-volume chime " + peak);
        effects++;
        return true;
    }

    private void tick() throws IOException {
        check(game.frame(), "guest frame " + frames);
        check(Long.getLong("abyssme.wp7.frames", -1) == frames, "shared FPS count");
    }

    private int pixel(int x, int y) { return image.pixels[image.width * y + x]; }

    private void score(int expected) {
        for (int i = 0; i < 6; i++) {
            check(pixel(484 + 38 * i, 40) == (i < expected ? LIGHT : SEA),
                    "lamp " + i + " after " + frames + " frames, expected " + expected);
        }
    }

    private void capture(String name) throws IOException {
        BufferedImage frame = new BufferedImage(800, 480, BufferedImage.TYPE_INT_RGB);
        frame.setRGB(0, 0, 800, 480, image.pixels, 0, 800);
        check(ImageIO.write(frame, "png", output.resolve(name + ".png").toFile()), "capture");
    }

    private void catchOne(int current) throws IOException {
        int before = effects;
        for (int i = 0; i < 32 && effects == before; i++) tick();
        check(effects == before + 1, "catch " + (current + 1));
        check(rate == (current == 5 ? 32000 : 16000), "normal or octave chime");
        score(current + 1);
    }

    private void first() throws IOException {
        game.resume();
        tick();
        score(0);
        check(pixel(400, 105) == -1 && pixel(200, 398) == HULL, "initial boat and falling signal");
        for (int i = 1; i < 38; i++) tick();
        check(pixel(300, 426) == 0xfffd5f51 && effects == 0, "miss");
        ControllerInput pad = Probe.controller(game, .2f, .25f);
        pad.axes(1, .8f, 0, 0, 0, 0, 0);
        tick();
        pad.axes(1, .75f, 0, 0, 0, 0, 0);
        tick();
        check(pixel(480, 396) == HULL && pixel(400, 396) != HULL, "drag away from center");
        pad.key(1, 96, true, false);
        tick();
        check(pixel(400, 396) == HULL, "second contact extends the boat");
        for (int i = 0; i < 12; i++) tick();
        capture("signal-drag");
        catchOne(0);
        pad.clear();
        tick();
        check(pixel(400, 396) != HULL, "button and stick released");
        game.pause();
        check(!game.frame() && Long.getLong("abyssme.wp7.frames", -1) == frames, "pause");
        game.resume();
        pad.key(1, 96, true, false);
        pad.key(1, 96, false, false);
        tick();
        check(pixel(160, 396) == HULL, "short mapped button");
        catchOne(1);
        capture("signal-saved");
        System.out.println("Signal Dock: miss, stick drag + button, release, pause and two catches in " + frames + " frames");
    }

    private void second() throws IOException {
        game.resume();
        tick();
        score(2);
        check(pixel(640, 105) == -1, "resumed lane");
        ControllerInput pad = Probe.controller(game, .8f, .25f);
        pad.key(2, 96, true, false);
        tick();
        pad.clear();
        catchOne(2);
        int[] targets = {280, 520, 400};
        for (int i = 0; i < targets.length; i++) {
            game.touches.event(5, 0, Touches.PRESSED, targets[i], 390);
            game.touches.event(5, 0, Touches.RELEASED, targets[i], 390);
            catchOne(3 + i);
        }
        check(pixel(400, 175) == 0xff9fe8dd, "clear banner");
        capture("signal-complete");
        game.touches.event(5, 0, Touches.PRESSED, 100, 240);
        tick();
        score(0);
        check(effects == 4 && pixel(400, 105) == -1, "replay");
        System.out.println("Signal Dock: cold progress 2 -> 6 -> replay, remap, taps and octave effect in " + frames + " frames");
    }

    public static void main(String[] args) throws IOException {
        Path root = Paths.get(args[0]);
        SignalProbe probe = new SignalProbe(root, args.length == 3 ? Paths.get(args[2]) : root.resolve("signal"));
        try {
            if ("first".equals(args[1])) probe.first();
            else if ("second".equals(args[1])) probe.second();
            else throw new IllegalArgumentException("Use first or second");
        } finally {
            probe.game.close();
        }
    }
}
