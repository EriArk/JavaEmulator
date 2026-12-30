// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.FutureTask;

/** Linux JNI check for a paused close followed by a guest finishing its own worker. */
public final class OspStorageTest {
    private static final int MAX_WAITS = 1000;
    private final OspPlayer player = new OspPlayer();
    private final int[] pixels = new int[OspArchive.WIDTH * OspArchive.HEIGHT];

    private void awaitColor(int color, FutureTask<Void> session) throws Exception {
        for (int i = 0; i < MAX_WAITS; ++i) {
            if (player.read(pixels) && pixels[0] == color) return;
            if (session.isDone()) {
                session.get();
                break;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Missing level color " + Integer.toHexString(color));
    }

    private void tap() {
        player.touch(true, false, 120, 100);
        player.touch(false, true, 120, 100);
    }

    private void play(File binary, File res, Path home, boolean finish) throws Exception {
        Path slot = home.resolve("progress.bin");
        FutureTask<Void> session = new FutureTask<>(() -> {
            player.play(binary, res, home.toFile());
            return null;
        });
        Thread worker = new Thread(session);
        worker.start();
        try {
            player.pause(false);
            if (!finish) {
                awaitColor(0xffff0000, session);
                player.pause(true);
                long paused = player.presented();
                tap();
                Thread.sleep(80);
                if (player.presented() > paused + 1 || Files.exists(slot))
                    throw new AssertionError("Unexpected progress while paused");
                player.pause(false);
                awaitColor(0xff00ff00, session);
                player.pause(true);
                player.close();
            } else {
                awaitColor(0xff00ff00, session);
                tap();
                awaitColor(0xff0000ff, session);
                tap();
            }
            for (int i = 0; i < MAX_WAITS && worker.isAlive(); ++i) worker.join(10);
            if (worker.isAlive()) throw new AssertionError("Player did not stop");
            session.get();
        } finally {
            player.close();
        }
        byte[] actual = Files.readAllBytes(slot);
        byte[] expected = finish ? new byte[]{3, 2} : new byte[]{1, 1};
        if (!Arrays.equals(expected, actual) || Files.exists(home.resolve("progress.tmp")))
            throw new AssertionError("Unexpected checkpoint " + Arrays.toString(actual));
        System.out.println("Saved level " + actual[0] + ", termination count " + actual[1]);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Supply storage.exe and a new run directory");
        File binary = new File(args[0]);
        Path root = Files.createDirectory(Path.of(args[1]));
        File res = Files.createDirectory(root.resolve("Res")).toFile();
        Path home = Files.createDirectory(root.resolve("home"));
        new OspStorageTest().play(binary, res, home, false);
        new OspStorageTest().play(binary, res, home, true);
    }
}
