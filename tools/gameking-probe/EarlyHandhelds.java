// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

// Host JNI check. Each invocation creates new directories. A second JVM can
// read the first JVM's generated checkpoints without writing to their paths.
public final class EarlyHandhelds {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static int[] next(int size, int[] different) throws InterruptedException {
        int[] pixels = new int[size];
        for (int i = 0; i < 400; i++) {
            if (PocketCore.frame(pixels) && !Arrays.equals(pixels, different)) return pixels;
            Thread.sleep(5);
        }
        throw new AssertionError("Missing video transition");
    }

    private static void exercise(Path images, Path output, Path prior, String driver,
                                 int size, int action) throws Exception {
        Path dir = Files.createDirectory(output.resolve(driver));
        Path command = dir.resolve("run.portable");
        Path legacy = dir.resolve("slot.gamekingstate");
        byte[] marker = {12, 30, 16, 1};
        Files.write(legacy, marker);
        Files.writeString(command, driver + "\n" + images.resolve(driver + ".bios") + "\n"
                + images.resolve(driver + ".cart") + "\n");
        Path slot = dir.resolve("slot.pocketstate");
        String path = dir.toString();
        int[] pixels = new int[size];
        check(PocketCore.start(command.toString(), path), "start " + driver);
        try {
            check(!PocketCore.start(command.toString(), path), "second start");
            check(!PocketCore.frame(pixels), "frame before resume");
            check(!PocketCore.checkpoint(output.toString(), true), "foreign directory");
            if (prior != null) {
                byte[] original = Files.readAllBytes(prior.resolve(driver).resolve(slot.getFileName()));
                Files.write(slot, original);
                check(PocketCore.checkpoint(path, false), "cold load");
                check(!PocketCore.frame(pixels), "cold load produced a frame");
                check(PocketCore.checkpoint(path, true), "cold resave");
                check(Arrays.equals(original, Files.readAllBytes(slot)), "cold bytes");
            }
            PocketCore.speed(125);
            PocketCore.pause(false);
            int[] idle = next(size, null);
            PocketCore.button(7, true);
            PocketCore.button(action, true);
            int[] held = next(size, idle);
            PocketCore.pause(true);
            check(PocketCore.checkpoint(path, true), "save while held");
            byte[] good = Files.readAllBytes(slot);
            PocketCore.button(action, false);
            PocketCore.button(7, false);
            PocketCore.pause(false);
            check(Arrays.equals(idle, next(size, held)), "release");
            // Leave a completed frame pending while paused. A rejected slot
            // and a mismatched destination must both preserve that delivery.
            Thread.sleep(80);
            PocketCore.pause(true);
            byte[] bad = good.clone();
            bad[bad.length - 1] ^= 1;
            Files.write(slot, bad);
            check(!PocketCore.checkpoint(path, false), "bad slot accepted");
            check(Arrays.equals(bad, Files.readAllBytes(slot)), "bad slot replaced");
            check(!PocketCore.frame(new int[size - 1]), "short buffer");
            check(PocketCore.frame(pixels) && Arrays.equals(pixels, idle), "pending frame lost");
            check(!PocketCore.frame(pixels), "frame counted twice");
            Files.write(slot, good);
            PocketCore.pause(false);
            Thread.sleep(80);
            PocketCore.pause(true);
            check(PocketCore.checkpoint(path, false), "load while paused");
            check(!PocketCore.frame(pixels), "stale delivery after load");
            check(!PocketCore.exited() && PocketCore.error() == null, "unexpected exit");
            PocketCore.pause(false);
            check(Arrays.equals(idle, next(size, null)), "stuck key after load");
            // Stop with another delivery pending.
            Thread.sleep(60);
        } finally {
            PocketCore.stop();
        }
        check(!PocketCore.frame(pixels), "delivery after stop");
        check(!PocketCore.checkpoint(path, true), "save after stop");
        check(Arrays.equals(marker, Files.readAllBytes(legacy)), "legacy slot modified");
        check(!Files.exists(dir.resolve("slot.pocketstate.tmp")), "temporary slot left behind");
        System.out.println("PASS " + driver + " " + Files.size(slot) + " bytes, "
                + (prior == null ? "new session" : "cold restore"));
    }

    public static void main(String[] args) throws Exception {
        Path images = Path.of(args[0]).toRealPath();
        Path output = Files.createDirectory(Path.of(args[1]).toAbsolutePath());
        Path prior = args.length == 3 ? Path.of(args[2]).toRealPath() : null;
        exercise(images, output, prior, "gameking", 48 * 32, 8);
        exercise(images, output, prior, "gamekin3", 160 * 160, 8);
        exercise(images, output, prior, "gmaster", 61 * 64, 0);
        exercise(images, output, prior, "gamepock", 75 * 64, 8);
    }
}
