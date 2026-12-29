// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Run each half in a new JVM against the output of test-vsmile.cpp. */
public final class JniSession {
    private static final int[] pixels = new int[320 * 240];

    private static int sprite(int color) throws InterruptedException {
        long start = System.nanoTime();
        do {
            assert PocketCore.error() == null : PocketCore.error();
            if (PocketCore.frame(pixels)) {
                for (int x = 0; x < 320; ++x)
                    if (pixels[125 * 320 + x] == color) return x;
            }
            Thread.sleep(3);
        } while (System.nanoTime() - start < 3000000000L);
        throw new AssertionError("No sprite of the requested color");
    }

    public static void main(String[] args) throws Exception {
        if (!JniSession.class.desiredAssertionStatus() || args.length != 2 ||
                !(args[0].equals("create") || args[0].equals("restore")))
            throw new IllegalArgumentException("Run with -ea and create|restore <machine test directory>");
        boolean create = args[0].equals("create");
        Path root = Path.of(args[1]).toAbsolutePath();
        Path saves = root.resolve("jni");
        Path legacy = saves.resolve("slot.gamekingstate");
        Path slot = saves.resolve("slot.pocketstate");
        if (create) {
            Files.createDirectory(saves);
            Files.writeString(legacy, "previous core");
        }
        String dir = saves.toString();
        assert PocketCore.start(root.resolve("vsmile.portable").toString(), dir);
        try {
            assert !PocketCore.frame(pixels);
            assert !PocketCore.checkpoint(root.toString(), true);
            if (create) {
                assert !PocketCore.checkpoint(dir, false);
                PocketCore.pause(false);
                assert sprite(0xffffffff) == 156;
                assert sprite(0xffffffff) == 156;
            } else {
                byte[] before = Files.readAllBytes(slot);
                assert before.length == 32984 && PocketCore.checkpoint(dir, false);
                assert PocketCore.checkpoint(dir, true);
                assert Arrays.equals(before, Files.readAllBytes(slot));
                assert !PocketCore.frame(pixels);
            }
            PocketCore.button(0, true);
            PocketCore.button(7, true);
            PocketCore.button(8, true);
            PocketCore.pause(false);
            int x = sprite(0xffff0000);
            for (int i = 0; i < 4 && x == 156; ++i) x = sprite(0xffff0000);
            assert x > 156;
            PocketCore.pause(true);
            if (create) assert PocketCore.checkpoint(dir, true);
            else assert PocketCore.checkpoint(dir, false);
            PocketCore.frame(pixels);
            assert !PocketCore.frame(pixels);
            PocketCore.button(0, false);
            PocketCore.button(7, false);
            PocketCore.button(8, false);
            PocketCore.pause(false);
            assert sprite(0xffffffff) > 156;
            assert !PocketCore.exited() && PocketCore.error() == null;
        } finally {
            PocketCore.stop();
        }
        assert !PocketCore.frame(pixels);
        assert Files.readString(legacy).equals("previous core");
        System.out.println("PASS JNI " + args[0] + " with motion, press, release, pause and separate slots");
    }
}
