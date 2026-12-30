// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

/** Desktop JNI check using the freestanding input.exe and an empty game home. */
public final class OspInputTest {
    // Count short waits because the host may suspend the entire JVM for cooling.
    private static final int MAX_WAITS = 1000;
    private final OspPlayer player = new OspPlayer();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();

    private void frames(int count) throws Exception {
        // Allow one frame already in flight when the UI submitted the events.
        long target = player.presented() + count + 1;
        for (int i = 0; player.presented() < target; ++i) {
            if (failure.get() != null) throw new AssertionError(failure.get());
            if (i >= MAX_WAITS) throw new AssertionError("Missing guest frame " + target);
            Thread.sleep(10);
        }
    }

    private void exercise() throws Exception {
        player.pause(false);
        frames(1);
        if (!player.canType()) throw new AssertionError("Expected the input fixture");

        // Submit each burst between polls, even on a slow or preempted worker.
        synchronized (player) {
            player.touch(true, false, 11, 12);
            player.touch(true, true, 13, 14);
            player.touch(false, true, 13, 14);
            player.pause(true);
            player.text("Y");
            player.pause(false);
        }
        frames(5);

        synchronized (player) {
            player.touch(true, false, 21, 22);
            player.touch(true, true, 23, 24);
            player.touch(true, true, 25, 26);
        }
        frames(2);
        synchronized (player) {
            // HandheldActivity releases the pen before pausing the core.
            player.touch(true, true, 27, 28);
            player.touch(false, true, 27, 28);
            player.text("A");
            player.pause(true);
            player.pause(false);
            player.pause(true);
            player.pause(false);
            // Stale motion and a late lift must not create a second release.
            player.touch(true, true, 29, 30);
            player.touch(false, true, 29, 30);
        }
        frames(6);

        player.touch(true, false, 31, 32);
        frames(1);
        player.pause(true); // No matching release from the host.
        long paused = player.presented();
        player.text("B");
        player.touch(true, false, 41, 42);
        player.touch(false, true, 41, 42);
        Thread.sleep(80);
        if (player.presented() > paused + 1) throw new AssertionError("Player kept running on pause");
        player.pause(false);
        frames(5);
    }

    private void run(File binary, Path work) throws Exception {
        File res = Files.createDirectory(work.resolve("Res")).toFile();
        Path home = Files.createDirectory(work.resolve("home"));
        Thread worker = new Thread(() -> {
            try { player.play(binary, res, home.toFile()); }
            catch (Throwable e) { failure.set(e); }
        });
        worker.start();
        try {
            exercise();
        } finally {
            player.close();
            for (int i = 0; i < MAX_WAITS && worker.isAlive(); ++i) worker.join(10);
        }
        if (worker.isAlive()) throw new AssertionError("Player did not close");
        if (failure.get() != null) throw new AssertionError(failure.get());
        String expected = "+ 121 0\n- 121 0\n"
                + "D 21 22\nM 25 26\nU 25 26\n+ 97 0\n- 97 0\n"
                + "D 31 32\nU 31 32\n+ 98 0\n- 98 0\nD 41 42\nU 41 42\n";
        String actual = Files.readString(home.resolve("events.txt"));
        if (!expected.equals(actual)) throw new AssertionError("Guest received\n" + actual);
        System.out.println("OSP pause and return passed with 13 guest callbacks");
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Supply input.exe and a new run directory");
        new OspInputTest().run(new File(args[0]), Files.createDirectory(Path.of(args[1])));
    }
}
