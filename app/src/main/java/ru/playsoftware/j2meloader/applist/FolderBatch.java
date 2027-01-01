// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.StringRes;
import androidx.annotation.WorkerThread;

import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.appsdb.FolderCatalog;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.FolderPreview;
import ru.playsoftware.j2meloader.catalog.GameFolderIndexer;
import ru.playsoftware.j2meloader.catalog.LibraryImporter;
import ru.playsoftware.j2meloader.config.Config;
import ru.woesss.j2me.installer.FolderInstaller;

/** A scan never approves replacement, a platform choice, or a game launch. */
final class FolderBatch {
    enum State { NEW, PRESENT, DIRECT, INSTALLED, REVIEW, FAILED }

    static final class Item {
        final FolderPreview source;
        final AppItem card;
        State state;
        boolean duplicate;
        @StringRes int reason;

        Item(FolderPreview source, AppItem card) {
            this.source = source;
            this.card = card;
        }

        void review(@StringRes int why) {
            state = State.REVIEW;
            reason = why;
        }

        boolean canInstall() { return state == State.NEW || state == State.FAILED; }
        boolean needsReview() { return state == State.REVIEW || state == State.FAILED; }

        private void platform(int code, State success) {
            switch (code) {
                case FolderPlatforms.OK: state = success; break;
                case FolderPlatforms.ALREADY: state = State.PRESENT; break;
                case FolderPlatforms.DIRECT: state = State.DIRECT; break;
                case FolderPlatforms.MISSING: review(R.string.folders_system_file); break;
                case FolderPlatforms.UNAVAILABLE: review(R.string.archive_engine_unavailable); break;
                default: review(R.string.folders_manual);
            }
        }

        private boolean mophun() {
            return source.kind == FolderPreview.Kind.MPN || source.archiveEntry != null
                    && source.archiveEntry.toLowerCase(Locale.ROOT).endsWith(".mpn");
        }

        void classify(Application app, FolderPlatforms platforms, boolean installed) {
            if (installed) {
                if (source.kind == FolderPreview.Kind.NATIVE && platforms.check(source) == FolderPlatforms.MISSING)
                    review(R.string.folders_system_file);
                else state = State.PRESENT;
                return;
            }
            switch (source.reason) {
                case AMBIGUOUS: review(R.string.folders_ambiguous); return;
                case MISSING_JAR: review(R.string.folders_dependency); return;
                case CONFLICT: review(R.string.folders_mismatch); return;
                case CORRUPT: review(R.string.folders_invalid); return;
                case UNREADABLE: review(R.string.folders_unreadable_file); return;
                case LIMIT: review(R.string.folders_too_large); return;
                case UNSUPPORTED: review(R.string.folders_manual); return;
                case NONE: break;
            }
            switch (source.kind) {
                case NATIVE:
                    platform(platforms.check(source), State.NEW);
                    return;
                case JAD:
                    review(R.string.folders_dependency);
                    return;
                case JAM:
                    review(source.jarUri == null ? R.string.folders_dependency : R.string.folders_manual);
                    return;
                case ZIP:
                case SEVEN_Z:
                    if (source.archiveEntry == null) {
                        review(R.string.folders_manual);
                        return;
                    }
                    break;
                default: break;
            }
            if (mophun() && AdditionalGames.get(app) == null) review(R.string.archive_engine_unavailable);
            else state = State.NEW;
        }

        private void javaGame(FolderInstaller.Result result) {
            switch (result.status) {
                case INSTALLED: state = State.INSTALLED; return;
                case SKIPPED: state = State.PRESENT; return;
                case REVIEW: break;
            }
            switch (result.reason) {
                case ARCHIVE: review(R.string.folders_ambiguous); break;
                case DESCRIPTOR: review(R.string.folders_mismatch); break;
                case DEPENDENCY: review(R.string.folders_dependency); break;
                case DUPLICATE:
                    duplicate = true;
                    review(R.string.installer_already_present);
                    break;
                case CONFLICT: review(R.string.folders_conflict); break;
                case INVALID: review(R.string.folders_invalid); break;
                default: review(R.string.folders_manual);
            }
        }

        private void install(Application app, AppRepository repository, FolderPlatforms platforms) {
            boolean consent = duplicate;
            duplicate = false;
            reason = 0;
            try {
                // The card may have been installed, forgotten or re-associated since selection.
                synchronized (LibraryImporter.class) {
                    AppItem now = repository.get(card.getId());
                    if (now == null || !card.getSourceKey().equals(now.getSourceKey())) {
                        review(R.string.folders_conflict);
                        return;
                    }
                    if ("ready".equals(now.getPreparationState())) {
                        state = State.PRESENT;
                        return;
                    }
                    if (!"indexed".equals(now.getPreparationState())) {
                        review(R.string.folders_conflict);
                        return;
                    }
                    if (source.kind == FolderPreview.Kind.NATIVE) {
                        platform(platforms.install(app, source), State.INSTALLED);
                    } else if (mophun()) {
                        AdditionalGames.installFolderGame(app, source.uri, source.displayName, source.archiveEntry);
                        state = State.INSTALLED;
                    } else {
                        javaGame(consent ? FolderInstaller.installSeparately(app, repository, source.uri,
                                source.jadUri, card.getId()) : FolderInstaller.install(app, repository,
                                source.uri, source.jadUri));
                    }
                }
            } catch (AdditionalGames.FolderReviewException choice) {
                review(R.string.folders_manual);
            } catch (Exception error) {
                state = State.FAILED;
                reason = failure(error);
            }
        }

        @StringRes private static int failure(Exception error) {
            for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                if (cause instanceof FileNotFoundException || cause instanceof SecurityException)
                    return R.string.folders_unreadable_file;
                if (cause instanceof android.database.sqlite.SQLiteFullException ||
                        (cause instanceof android.system.ErrnoException &&
                                ((android.system.ErrnoException) cause).errno == android.system.OsConstants.ENOSPC))
                    return R.string.folders_no_space;
            }
            return R.string.setup_install_error;
        }
    }

    interface Progress { void installing(int current, int total, String title); }

    final List<Item> items = new ArrayList<>();
    final List<Item> retry = new ArrayList<>();
    final int unreadable;
    final boolean limited;
    private final FolderPlatforms platforms;
    private final String workDir;
    private final Uri folder;
    boolean changedShelves;

    @WorkerThread
    static FolderBatch scan(Application app, AppRepository repository, Uri folder, String name,
                            GameFolderIndexer.Progress progress) throws java.io.IOException {
        String dir = Config.getEmulatorDir();
        FolderCatalog catalog = repository.folders();
        GameFolderIndexer.Result scan = GameFolderIndexer.scan(app, folder, progress);
        FolderPlatforms platforms = FolderPlatforms.inspect(app, scan.previews.values());
        if (!dir.equals(Config.getEmulatorDir())) throw new IllegalStateException("Storage changed");
        Set<String> installed = catalog.index(folder, name, scan, platforms.installed());
        return new FolderBatch(app, folder, dir, scan, platforms, installed);
    }

    private FolderBatch(Application app, Uri folder, String dir, GameFolderIndexer.Result scan,
                        FolderPlatforms platforms, Set<String> installed) {
        this.folder = folder;
        this.platforms = platforms;
        workDir = dir;
        unreadable = scan.skippedFolders;
        limited = scan.limited;
        for (AppItem card : scan.games) {
            Item item = new Item(scan.previews.get(card.getSourceKey()), card);
            item.classify(app, platforms, installed.contains(card.getSourceKey()));
            items.add(item);
        }
        Collections.sort(items, (left, right) ->
                left.card.getTitle().compareToIgnoreCase(right.card.getTitle()));
    }

    int count(State state) {
        int count = 0;
        for (Item item : items) if (item.state == state) count++;
        return count;
    }

    List<Item> list(boolean attention) {
        List<Item> result = new ArrayList<>();
        for (Item item : items) if (attention ? item.needsReview() : item.canInstall()) result.add(item);
        return result;
    }

    /** A stop affects the next item. Finish the installer's atomic commit or cleanup first. */
    @WorkerThread
    void install(Application app, AppRepository repository, List<Item> selected, BooleanSupplier stop,
                 Progress progress) {
        runQueue(selected, retry, stop, (item, current, total) -> {
            if (!workDir.equals(Config.getEmulatorDir())
                    || !repository.folders().folders().contains(folder.toString()))
                throw new IllegalStateException("Library changed");
            progress.installing(current, total, item.card.getTitle());
            item.install(app, repository, platforms);
            if (item.source.kind == FolderPreview.Kind.NATIVE && item.state != State.FAILED)
                changedShelves = true;
        });
    }

    interface Attempt { void install(Item item, int current, int total); }

    static void runQueue(List<Item> selected, List<Item> retry, BooleanSupplier stop, Attempt attempt) {
        Set<Item> queue = new LinkedHashSet<>(selected);
        queue.removeIf(item -> !item.canInstall());
        int current = 0;
        for (Item item : queue) {
            if (stop.getAsBoolean()) break;
            attempt.install(item, ++current, queue.size());
        }

        // A single retry from Review or a new selection can leave earlier work outstanding.
        // Keep the original order and only retry games the player has already selected.
        Set<Item> pending = new LinkedHashSet<>(retry);
        pending.addAll(queue);
        retry.clear();
        for (Item item : pending) if (item.canInstall()) retry.add(item);
    }
}
