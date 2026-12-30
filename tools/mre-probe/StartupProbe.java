/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.mre;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** JVM only. Hold native work and UI delivery independently, without sleeps. */
public final class StartupProbe {
    private static final Thread UI = Thread.currentThread();
    private static final BlockingQueue<Runnable> messages = new LinkedBlockingQueue<>();
    private static Session live;
    private static int opens, stops;

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    private static void await(CountDownLatch latch) {
        try { check(latch.await(60, TimeUnit.SECONDS), "worker did not reach barrier"); }
        catch (InterruptedException e) { throw new AssertionError(e); }
    }

    private static Runnable posted() throws InterruptedException {
        Runnable result = messages.poll(60, TimeUnit.SECONDS);
        check(result != null, "missing UI delivery");
        return result;
    }

    private static final class Gate {
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        boolean block() {
            check(Thread.currentThread() != UI, "blocked the UI");
            entered.countDown();
            await(release);
            return true;
        }
    }

    private static final class Session {
        final CountDownLatch stopped = new CountDownLatch(1);
        final MreStartup startup = new MreStartup(messages::add, this::stop, this::complete);
        Gate closing;
        File saves;
        String error;
        boolean previous, delivered;

        void start(File root, boolean portable, BooleanSupplier open) {
            startup.start(root, portable, directory -> {
                check(Thread.currentThread() != UI && live == null, "overlapping or UI start");
                check(directory.equals(portable ? new File(root, "portable") : root), "drive path");
                check(new File(directory, "fs/e").isDirectory(), "unprepared drives");
                opens++;
                if (!open.getAsBoolean()) return false;
                live = this;
                return true;
            });
        }

        void complete(File directory, boolean legacy, String failure) {
            check(Thread.currentThread() == UI && !delivered, "duplicate or off-thread result");
            delivered = true;
            saves = directory;
            previous = legacy;
            error = failure;
        }

        void stop() {
            check(Thread.currentThread() != UI && live == this, "stopped the wrong core");
            if (closing != null) closing.block();
            live = null;
            stops++;
            stopped.countDown();
        }

        void close() {
            startup.detach();
            startup.detach();
            await(stopped);
        }
    }

    private static void failure(File root, BooleanSupplier open, String expected) throws Exception {
        Session s = new Session();
        s.start(root, true, open);
        posted().run();
        check(s.delivered && s.saves == null && s.error.contains(expected), expected);
        s.startup.detach();
    }

    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            System.exit(1);
        });
        Path path = Files.createTempDirectory(Path.of(args[0]), "drives-");
        File root = path.toFile();
        Files.createFile(path.resolve("slot.mrestate"));
        Session original = new Session();
        original.start(root, false, () -> true);
        posted().run();
        check(root.equals(original.saves) && !original.previous && original.error == null, "private");
        original.startup.checkpoint(() -> live == original && Thread.currentThread() != UI,
                ok -> check(ok && Thread.currentThread() == UI, "checkpoint"));
        posted().run();
        original.close();

        Gate opening = new Gate();
        Session abandoned = new Session();
        abandoned.start(root, true, opening::block);
        await(opening.entered);
        abandoned.startup.detach();
        opening.release.countDown();
        await(abandoned.stopped); // No UI dispatch or replacement required to stop.
        while (!messages.isEmpty()) messages.remove().run();
        check(!abandoned.delivered && live == null, "orphan after detach");

        Gate pending = new Gate();
        Session old = new Session(), skipped = new Session(), next = new Session();
        old.start(root, true, pending::block);
        await(pending.entered);
        old.startup.detach();
        skipped.start(root, true, () -> { throw new AssertionError("started obsolete request"); });
        skipped.startup.detach();
        next.start(root, true, () -> true);
        pending.release.countDown();
        await(old.stopped);
        while (!next.delivered) posted().run();
        check(live == next && !old.delivered && !skipped.delivered && next.previous, "replacement");
        Files.createFile(next.saves.toPath().resolve("slot.mrestate"));

        Gate saving = new Gate();
        next.startup.checkpoint(saving::block, ok -> { throw new AssertionError("late save UI"); });
        await(saving.entered);
        next.startup.detach();
        Session queued = new Session();
        queued.start(root, true, () -> true);
        saving.release.countDown();
        await(next.stopped);
        posted().run(); // Detached checkpoint result.
        Runnable stale = posted(); // Successful start, UI has not attached yet.
        queued.closing = new Gate();
        queued.startup.detach();
        await(queued.closing.entered);
        Session replacement = new Session();
        replacement.start(root, true, () -> true);
        queued.closing.release.countDown();
        posted().run();
        stale.run();
        queued.startup.detach();
        check(live == replacement && !queued.delivered && replacement.saves != null
                && !replacement.previous, "late start result or stale stop");
        replacement.close();

        failure(root, () -> false, "Could not start the MediaTek MRE game.");
        failure(root, () -> { throw new UnsatisfiedLinkError("missing library"); }, "missing library");
        failure(root, () -> { throw new IllegalStateException("assets"); }, "assets");
        failure(path.resolve("slot.mrestate").toFile(),
                () -> { throw new AssertionError("invalid storage opened"); }, "slot.mrestate");
        Session failed = new Session(), retry = new Session();
        failed.start(root, true, () -> false);
        Runnable lateError = posted();
        failed.startup.detach();
        retry.start(root, true, () -> true);
        posted().run();
        lateError.run();
        check(!failed.delivered && retry.saves != null && live == retry, "stale error");
        retry.close();
        check(live == null && opens == 11 && stops == 7 && messages.isEmpty(), "unbalanced sessions");
        System.out.println("PASS MRE startup: 11 opens, 7 successes, 7 stops, no stale results");
    }
}
