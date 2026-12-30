/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.mre;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** One launch per activity. The process has just one native MRE session. */
final class MreStartup {
    interface Result {
        void complete(File saves, boolean previousState, String error);
    }

    // UI submissions are ordered: detach queues the old stop before a replacement
    // can start. Never hold a lock across native code or wait for it on the UI.
    private static final Executor CORE = new ThreadPoolExecutor(0, 1, 1, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> new Thread(task, "MRE session"));
    private final Executor ui;
    private final Runnable stop;
    private volatile Result owner;
    private boolean running; // CORE only

    MreStartup(Executor ui, Runnable stop, Result owner) {
        this.ui = ui;
        this.stop = stop;
        this.owner = owner;
    }

    void start(File original, boolean portable, Predicate<File> open) {
        CORE.execute(() -> {
            if (owner == null) return;
            try {
                File saves = MreStorage.prepare(original, portable);
                boolean previous = portable && new File(original, "slot.mrestate").isFile()
                        && !new File(saves, "slot.mrestate").isFile();
                if (owner == null) return;
                running = open.test(saves);
                if (!running) throw new IOException("Could not start the MediaTek MRE game.");
                ui.execute(() -> {
                    if (owner != null) owner.complete(saves, previous, null);
                });
            } catch (IOException | RuntimeException | LinkageError e) {
                ui.execute(() -> {
                    if (owner != null) owner.complete(null, false, e.toString());
                });
            }
        });
    }

    void checkpoint(BooleanSupplier action, Consumer<Boolean> done) {
        if (owner == null) return;
        CORE.execute(() -> {
            boolean ok = running && action.getAsBoolean();
            ui.execute(() -> {
                if (owner != null) done.accept(ok);
            });
        });
    }

    void detach() {
        if (owner == null) return;
        owner = null;
        CORE.execute(() -> {
            if (running) stop.run();
        });
    }
}
