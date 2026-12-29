// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Host only. Use the generated directory from dispatch.cpp and the JNI frontend. */
public final class JniSession {
    private static final int[] pixels = new int[160 * 160];

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long start = System.nanoTime();
        do {
            if (condition.getAsBoolean()) return;
            Thread.sleep(3);
        } while (System.nanoTime() - start < 2_000_000_000L);
        throw new AssertionError("Timed out, error=" + PocketCore.error());
    }

    private static int color(int b) {
        return 0xff000000 | ((b >> 5) * 255 + 3) / 7 << 16
                | (((b >> 2) & 7) * 255 + 3) / 7 << 8 | (b & 3) * 85;
    }

    private static void panel(int x, int y, boolean second) throws InterruptedException {
        await(() -> PocketCore.frame(pixels) && pixels[4] == color(x) && (second || pixels[5] == color(y)));
        assert PocketCore.error() == null && !PocketCore.exited();
    }

    private static void session(Path root, boolean second, boolean create) throws Exception {
        String driver = second ? "leapster2" : "leapster";
        Path dir = root.resolve("jni-" + driver);
        Path slot = dir.resolve("slot.pocketstate");
        Path old = dir.resolve("slot.gamekingstate");
        String saves = dir.toString();
        if (create) {
            Files.createDirectory(dir);
            Files.writeString(old, "private marker");
        }
        assert PocketCore.start(root.resolve(driver + ".portable").toString(), saves);
        try {
            assert !PocketCore.frame(pixels) && !PocketCore.checkpoint(root.toString(), true);
            if (create) {
                assert !PocketCore.checkpoint(saves, false);
                PocketCore.pen(0x509f);
                PocketCore.button(4, true);
                PocketCore.button(8, true);
                PocketCore.pause(false);
                panel(254, 80 * 2032 / 159 >> 3, second);
                boolean moved = false;
                for (int y = 1; y < 80; ++y) {
                    int p = y * 160 + 75;
                    if (pixels[p] == color(3) && pixels[p + 1] == color(3)) moved = true;
                }
                assert moved;
                PocketCore.button(4, false);
                PocketCore.button(8, false);
                PocketCore.pen(0x9f00);
                panel(0, 254, second);
                PocketCore.pause(true);
                assert PocketCore.checkpoint(saves, true);
            } else {
                byte[] before = Files.readAllBytes(slot);
                assert PocketCore.checkpoint(saves, false) && PocketCore.checkpoint(saves, true);
                assert Arrays.equals(before, Files.readAllBytes(slot));
                // A saved contact is released if the new session has no active pen.
                PocketCore.pause(false);
                panel(second ? 255 : 123, 123, second);
                PocketCore.pen(0x9f9f);
                PocketCore.pen(-1);
                PocketCore.pen(0x009f);
                panel(254, 254, second);
                panel(second ? 255 : 123, 123, second);
                panel(254, 0, second);
                PocketCore.pen(0x9fa0);
                panel(second ? 255 : 123, 123, second);
                PocketCore.pause(true);
                assert PocketCore.checkpoint(saves, false);
            }
            PocketCore.frame(pixels);
            assert !PocketCore.frame(pixels);
        } finally {
            PocketCore.stop();
        }
        assert !PocketCore.frame(pixels) && PocketCore.error() == null;
        assert Files.size(slot) == (second ? 17004464 : 2324400);
        assert Files.readString(old).equals("private marker");
        System.out.println("PASS JNI " + driver + (create ? " create" : " restore"));
    }

    private static void fault(Path root) throws Exception {
        Path dir = root.resolve("jni-leapster");
        Path slot = dir.resolve("slot.pocketstate");
        byte[] before = Files.readAllBytes(slot);
        assert PocketCore.start(root.resolve("fault.portable").toString(), dir.toString());
        try {
            PocketCore.pause(false);
            await(() -> PocketCore.error() != null);
            assert PocketCore.error().equals(
                    "Leapster stopped at byte 0x80000000 (unsupported opcode, instruction 0x5abcdeff).");
            assert !PocketCore.frame(pixels) && !PocketCore.checkpoint(dir.toString(), true);
        } finally {
            PocketCore.stop();
        }
        assert PocketCore.error() == null && Arrays.equals(before, Files.readAllBytes(slot));
        System.out.println("PASS JNI fault, no output or slot replacement");
    }

    public static void main(String[] args) throws Exception {
        if (!JniSession.class.desiredAssertionStatus() || args.length != 2 || !args[0].matches("create|restore"))
            throw new IllegalArgumentException("Run with -ea and create|restore <generated directory>");
        Path root = Path.of(args[1]).toAbsolutePath();
        session(root, false, args[0].equals("create"));
        fault(root);
        session(root, true, args[0].equals("create"));
    }
}
