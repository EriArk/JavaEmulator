// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import ru.playsoftware.j2meloader.R;

/** Process-owned transfers. Persist user intent; the signed feed supplies the actual download URL. */
final class ArchiveDownloads {
    enum Kind { GAME, UPDATE, EXHIBIT }
    enum State { QUEUED, RUNNING, WAITING, PAUSED, FAILED, READY, REMOVING }
    static final class Item {
        final String key, digest, name, title;
        final long size;
        final Kind kind;
        volatile State state;
        volatile String error;
        volatile long done;
        int generation;

        Item(Kind kind, String digest, String name, String title, long size, State state) {
            this.kind = kind;
            this.digest = digest;
            this.name = name;
            this.title = title;
            this.size = size;
            this.state = state;
            key = (kind.name().toLowerCase(java.util.Locale.ROOT) + ":") + digest;
        }
        File folder(Context app) {
            return new File(app.getFilesDir(), "archive/" + (kind == Kind.UPDATE ? "updates/" : kind == Kind.EXHIBIT ? "museum/" : "packages/") + digest);
        }
        File file(Context app) { return new File(folder(app), name); }
        File partial(Context app) { return new File(folder(app), name + ".part"); }
    }

    private static ArchiveDownloads instance;
    static synchronized ArchiveDownloads get(Context context, SharedPreferences settings) {
        if (instance == null) instance = new ArchiveDownloads(context.getApplicationContext(), settings);
        return instance;
    }

    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.Set<Runnable> observers = new java.util.LinkedHashSet<>();
    private boolean posted;
    synchronized void observe(Runnable listener) { observers.add(listener); }
    synchronized void detach(Runnable listener) { observers.remove(listener); }
    private synchronized void changed() {
        if (posted || observers.isEmpty()) return;
        posted = true;
        main.postDelayed(() -> {
            List<Runnable> visible;
            synchronized (this) { posted = false; visible = new ArrayList<>(observers); }
            for (Runnable listener : visible) listener.run();
        }, 200);
    }

    private final Context app;
    private final SharedPreferences store, settings;
    private final ConnectivityManager network;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LinkedHashMap<String, Item> items = new LinkedHashMap<>();

    private ArchiveDownloads(Context context, SharedPreferences settings) {
        app = context;
        this.settings = settings;
        network = app.getSystemService(ConnectivityManager.class);
        store = app.getSharedPreferences("archive-downloads", Context.MODE_PRIVATE);
        restore();
        network.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) { networkChanged(); }
            @Override public void onLost(Network n) { networkChanged(); }
        });
    }

    private void restore() {
        try {
            JSONArray saved = new JSONArray(store.getString("items", "[]"));
            for (int i = 0; i < saved.length(); i++) {
                JSONObject row = saved.getJSONObject(i);
                String hash = row.getString("hash"), name = row.getString("file");
                if (!hash.matches("[a-f0-9]{64}") || !name.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*")) continue;
                Item item = new Item(row.has("kind") ? Kind.valueOf(row.getString("kind")) :
                        row.optBoolean("update") ? Kind.UPDATE : Kind.GAME, hash, name, row.getString("title"),
                        row.getLong("size"), State.valueOf(row.getString("state")));
                item.error = row.optString("error");
                item.done = item.partial(app).length();
                if (item.state == State.READY && item.file(app).isFile()) item.done = item.size;
                else if (item.state == State.READY) item.state = State.PAUSED;
                items.put(item.key, item);
            }
        } catch (IllegalArgumentException | JSONException e) { Log.w("Archive", "Invalid saved download", e); }
        synchronized (this) {
            for (Item item : items.values()) {
                if (item.state == State.REMOVING) worker.execute(() -> finishRemove(item));
                else if (item.state == State.RUNNING || item.state == State.QUEUED || item.state == State.WAITING) schedule(item);
            }
        }
    }

    private void persist() {
        JSONArray rows = new JSONArray();
        try {
            for (Item item : items.values()) rows.put(new JSONObject().put("hash", item.digest)
                    .put("file", item.name).put("title", item.title).put("kind", item.kind.name())
                    .put("size", item.size).put("state", item.state.name()).put("error", item.error));
        } catch (JSONException e) { throw new IllegalStateException(e); }
        store.edit().putString("items", rows.toString()).apply();
        changed();
    }

    synchronized List<Item> list(String requestedKey) {
        // The installer clears its pending key on handoff. Keep this separate view order
        // throughout the screen lifetime, without changing the persisted transfer order.
        List<Item> visible = new ArrayList<>(items.values());
        java.util.Collections.reverse(visible);
        Item target = items.get(requestedKey);
        if (target != null) {
            visible.remove(target);
            visible.add(0, target);
        }
        return visible;
    }
    synchronized Item find(String key) { return items.get(key); }

    synchronized void offerMuseum(JSONObject record) {
        Item old = items.get("exhibit:" + record.optString("sha256"));
        if (old == null || old.state != State.PAUSED) enqueue(record, Kind.EXHIBIT);
    }

    synchronized Item enqueue(JSONObject record, Kind kind) {
        String hash = record.optString("sha256");
        Item item = items.get((kind.name().toLowerCase(java.util.Locale.ROOT) + ":") + hash);
        if (item == null) {
            item = new Item(kind, hash, kind == Kind.UPDATE ? "update.apk" : kind == Kind.EXHIBIT ? MuseumNote.FILE : record.optString("file"),
                    kind == Kind.UPDATE ? "AbyssME " + record.optString("version") : record.optString("title"),
                    record.optLong("size"), State.QUEUED);
            items.put(item.key, item);
        } else if (item.state != State.PAUSED && item.state != State.FAILED
                && !(item.state == State.READY && (!item.file(app).isFile()
                || kind == Kind.EXHIBIT && !MuseumContent.installed(app, record)))) return item;
        schedule(item);
        return item;
    }

    private void schedule(Item item) {
        item.state = State.QUEUED;
        item.error = null;
        int attempt = ++item.generation;
        persist();
        worker.execute(() -> run(item, attempt));
    }

    synchronized void invalidate(Item item) {
        if (items.get(item.key) != item || item.state != State.READY) return;
        item.state = State.FAILED;
        item.error = app.getString(R.string.archive_download_again);
        persist();
    }
    synchronized void resume(Item item) {
        if (items.get(item.key) == item && (item.state == State.PAUSED || item.state == State.FAILED
                || item.state == State.WAITING)) schedule(item);
    }
    synchronized void pause(Item item) {
        if (item.state == State.RUNNING || item.state == State.QUEUED || item.state == State.WAITING) {
            item.generation++;
            item.state = State.PAUSED;
            persist();
        }
    }
    synchronized void remove(Item item) {
        if (items.get(item.key) != item || item.state == State.REMOVING) return;
        item.generation++;
        item.state = State.REMOVING;
        persist();
        worker.execute(() -> finishRemove(item));
    }
    private synchronized void finishRemove(Item item) {
        try {
            Files.deleteIfExists(item.partial(app).toPath());
            Files.deleteIfExists(item.file(app).toPath());
            items.remove(item.key);
        } catch (IOException e) {
            item.error = e.getLocalizedMessage();
            item.state = State.FAILED;
        }
        persist();
    }

    private boolean networkAllowed() {
        return network.getActiveNetwork() != null &&
                (!settings.getBoolean("unmetered", true) || !network.isActiveNetworkMetered());
    }
    private Boolean online;
    synchronized void networkChanged() {
        boolean connected = network.getActiveNetwork() != null;
        if (online == null || online != connected) {
            online = connected;
            changed();
        }
        if (networkAllowed()) for (Item item : items.values()) if (item.state == State.WAITING) schedule(item);
    }

    private void run(Item item, int attempt) {
        synchronized (this) {
            if (item.generation != attempt) return;
            item.state = State.RUNNING;
            persist();
        }
        boolean needsNetwork = false;
        try {
            ArchiveCatalogue catalogue = new ArchiveCatalogue(app);
            JSONObject record = record(catalogue, item);
            if (record == null || (item.kind == Kind.UPDATE && (!"fdroid".equals(ru.playsoftware.j2meloader.BuildConfig.FLAVOR)
                    || !ArchiveUpdates.matches(app, record)
                    || record.optLong("versionCode") <= app.getPackageManager().getPackageInfo(app.getPackageName(), 0).getLongVersionCode())))
                throw new IOException(app.getString(R.string.download_unavailable));
            boolean remote = item.kind != Kind.GAME || !catalogue.bundled(record);
            needsNetwork = remote;
            long[] nextCheck = {0};
            ArchiveTransfer.Progress progress = (done, total) -> {
                synchronized (this) {
                    if (item.generation != attempt) return false;
                    item.done = done;
                    changed();
                    if (remote && SystemClock.elapsedRealtime() >= nextCheck[0]) {
                        nextCheck[0] = SystemClock.elapsedRealtime() + 500;
                        if (!networkAllowed()) {
                            item.state = State.WAITING;
                            persist();
                            return false;
                        }
                    }
                    return true;
                }
            };
            if (item.kind != Kind.GAME) {
                File file = ArchiveTransfer.fetch(item.folder(app), item.name, record, progress);
                if (item.kind == Kind.EXHIBIT) MuseumContent.validate(app, file, record.getString("id"));
            }
            else catalogue.prepare(app, record, progress);
            synchronized (this) {
                if (item.generation != attempt) return;
                if (item.kind == Kind.EXHIBIT) {
                    // A refresh can supersede an item while its transfer is in flight.
                    synchronized (ArchiveFeed.class) {
                        if (record(new ArchiveCatalogue(app), item) == null)
                            throw new IOException(app.getString(R.string.download_unavailable));
                        MuseumContent.activate(app, record);
                    }
                }
                item.done = item.size;
                item.state = State.READY;
                persist();
            }
        } catch (CancellationException ignored) {
            synchronized (this) {
                if (item.state == State.PAUSED || item.state == State.WAITING) {
                    item.done = item.partial(app).length();
                    changed();
                }
            }
        } catch (Exception e) {
            synchronized (this) {
                if (item.generation != attempt) return;
                boolean offline = needsNetwork && e instanceof IOException && !networkAllowed();
                item.error = offline ? null : e.getLocalizedMessage();
                item.state = offline ? State.WAITING : State.FAILED;
                persist();
            }
        }
    }
    static JSONObject record(ArchiveCatalogue catalogue, Item item) {
        for (JSONObject record : item.kind == Kind.UPDATE ? catalogue.updates : item.kind == Kind.EXHIBIT ? catalogue.museum : catalogue.games)
            if (record.optString("sha256").equals(item.digest) && (item.kind != Kind.GAME || item.name.equals(record.optString("file")))) return record;
        return null;
    }
}
