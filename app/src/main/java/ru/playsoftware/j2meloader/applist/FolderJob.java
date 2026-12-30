// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Application;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.appsdb.FolderCatalog;

/** Retained only for the lifetime of the folder dialog. No Activity or view on the worker. */
public final class FolderJob extends ViewModel {
    enum Page { LIST, SOURCE, SCAN, CHOOSE, REVIEW, ITEM, RESULTS, CONFIRM, ERROR }
    enum Work { LIST, SCAN, INSTALL, COUNT, REMOVE }

    private interface Task { Page run() throws Exception; }

    final MutableLiveData<Page> display = new MutableLiveData<>();
    final Set<FolderBatch.Item> selected = new LinkedHashSet<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Application app;
    private AppRepository repository;
    private Thread worker;
    private volatile boolean cleared;
    private long lastUpdate;
    volatile boolean stopping;
    Work work;
    Page page = Page.LIST;
    List<FolderSource> sources;
    FolderSource source;
    FolderBatch batch;
    FolderBatch.Item item;
    int pageIndex;
    int removalCount;
    String status = "";
    boolean notifyLibrary;
    boolean notifySettings;
    boolean countsChanged;
    boolean wrongFolder;
    boolean requestedInstall;
    boolean results;

    void start(Application application, AppRepository repo, boolean restored, boolean picking) {
        if (app != null) return;
        app = application;
        repository = repo;
        if (picking) {
            sources = java.util.Collections.emptyList();
            show(Page.LIST);
        } else if (restored) {
            status = app.getString(R.string.folders_interrupted);
            show(Page.ERROR);
        } else list();
    }

    void show(Page next) {
        page = next;
        display.setValue(page);
    }

    void list() {
        list(null, false);
    }

    void list(Uri reopen, boolean mismatch) {
        if (work != null) return;
        wrongFolder = mismatch;
        if (reopen != null && source != null && source.uri.equals(reopen)) {
            show(Page.SOURCE);
            return;
        }
        source = null;
        batch = null;
        item = null;
        selected.clear();
        results = false;
        run(Work.LIST, () -> {
            sources = FolderSource.readAll(app, repository.folders());
            if (reopen == null) return Page.LIST;
            // The process may have been recreated while DocumentsUI was open.
            for (FolderSource entry : sources) {
                if (entry.uri.equals(reopen)) {
                    source = entry;
                    return Page.SOURCE;
                }
            }
            wrongFolder = false;
            return Page.LIST;
        });
    }

    void scan(Uri uri, boolean install) {
        if (work != null) return;
        requestedInstall = install;
        results = false;
        batch = null;
        item = null;
        selected.clear();
        pageIndex = 0;
        run(Work.SCAN, () -> {
            source = FolderSource.read(app, repository.folders(), uri);
            batch = FolderBatch.scan(app, repository, uri, source.name, (checked, found, name) -> {
                if (updateDue()) progress(app.getString(R.string.folders_scan_progress, checked, found), name);
            });
            notifySettings = true;
            return Page.SCAN;
        });
    }

    void separateCopy() {
        if (work != null || item == null || !item.duplicate) return;
        item.state = FolderBatch.State.NEW;
        install(java.util.Collections.singletonList(item));
    }

    void install(List<FolderBatch.Item> games) {
        if (work != null || games.isEmpty()) return;
        List<FolderBatch.Item> selection = new ArrayList<>(games);
        selected.clear();
        pageIndex = 0;
        run(Work.INSTALL, () -> {
            batch.install(app, repository, selection, () -> stopping, (index, total, name) -> {
                if (index == 1 || index == total || updateDue())
                    progress(app.getString(R.string.folders_progress, index, total), name);
            });
            notifyLibrary |= batch.changedShelves;
            results = true;
            return Page.RESULTS;
        });
    }

    void remove(boolean confirmed) {
        if (work != null) return;
        String key = source.uri.toString();
        run(confirmed ? Work.REMOVE : Work.COUNT, () -> {
            FolderCatalog catalog = repository.folders();
            Set<String> installed = FolderPlatforms.installedForRemoval(app, catalog.placeholders(key));
            if (confirmed && catalog.remove(key, removalCount, installed)) {
                notifySettings = true;
                sources = FolderSource.readAll(app, catalog);
                source = null;
                batch = null;
                return Page.LIST;
            }
            countsChanged = confirmed;
            removalCount = catalog.removalCount(key, installed);
            return Page.CONFIRM;
        });
    }

    private boolean updateDue() {
        long now = SystemClock.uptimeMillis();
        if (now - lastUpdate < 180) return false;
        lastUpdate = now;
        return true;
    }

    private void progress(String message, String name) {
        Thread owner = Thread.currentThread();
        main.post(() -> {
            if (cleared || stopping || worker != owner) return;
            status = name.isEmpty() ? message : message + "\n" + name;
            display.setValue(page);
        });
    }

    private void run(Work operation, Task task) {
        work = operation;
        stopping = false;
        status = "";
        lastUpdate = 0;
        worker = new Thread(() -> {
            try {
                Page next = task.run();
                main.post(() -> finish(next, ""));
            } catch (Exception error) {
                if (cleared) return;
                String reason = error instanceof java.io.IOException && operation == Work.SCAN
                        ? error.getMessage() : null;
                main.post(() -> finish(Page.ERROR, reason == null
                        ? app.getString(R.string.folders_interrupted) : reason));
            }
        }, "library-folders");
        display.setValue(page);
        worker.start();
    }

    private void finish(Page next, String message) {
        if (cleared) return;
        boolean cancelled = stopping && work != Work.INSTALL && work != Work.REMOVE;
        work = null;
        worker = null;
        status = message;
        if (cancelled && next == Page.ERROR) list();
        else if (cancelled && next == Page.CONFIRM) show(Page.SOURCE);
        else show(next);
    }

    void stop() {
        if (work == null || stopping || work == Work.REMOVE) return;
        stopping = true;
        if (work != Work.INSTALL) worker.interrupt();
        display.setValue(page);
    }

    @Override protected void onCleared() {
        cleared = stopping = true;
        if (worker != null && work != Work.INSTALL && work != Work.REMOVE) worker.interrupt();
        main.removeCallbacksAndMessages(null);
    }
}
