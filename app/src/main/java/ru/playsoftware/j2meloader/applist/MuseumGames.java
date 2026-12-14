// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.text.format.Formatter;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.ui.MenuAlertBuilder;

/** Lazy Games tab. Only the signed catalogue can supply a downloadable edition. */
final class MuseumGames implements DefaultLifecycleObserver {
    private final AppCompatActivity host;
    private final MuseumGallery view;
    private final int shelf;
    private final ArchiveDownloads downloads;
    private final AppRepository repository;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable changed = this::render;
    private final Map<String, AppItem> installed = new LinkedHashMap<>();
    private ArchiveCatalogue catalogue;
    private List<AppItem> local, external;
    private String requested;
    private boolean resumed, verifying;
    private boolean visible = true;
    private int generation;

    void visible(boolean show) {
        visible = show;
        if (!show) {
            requested = null;
            generation++;
        } else if (resumed) load();
    }

    MuseumGames(AppCompatActivity host, MuseumGallery view, int shelf) {
        this.host = host;
        this.view = view;
        this.shelf = shelf;
        downloads = ArchiveDownloads.get(host, host.getSharedPreferences(ArchiveActivity.class.getName(), Context.MODE_PRIVATE));
        repository = new ViewModelProvider(host).get(AppListModel.class).getAppRepository();
        repository.observeApps(host, items -> { local = items; index(); });
        host.getSupportFragmentManager().setFragmentResultListener("handheld-installed", host, (k, result) -> load());
        host.getLifecycle().addObserver(this);
    }

    @Override public void onResume(LifecycleOwner owner) {
        resumed = true;
        downloads.observe(changed);
        if (visible) load();
    }
    @Override public void onPause(LifecycleOwner owner) {
        resumed = false;
        generation++;
        downloads.detach(changed);
    }
    @Override public void onDestroy(LifecycleOwner owner) { worker.shutdownNow(); }

    private void load() {
        worker.execute(() -> {
            List<AppItem> games = new ArrayList<>();
            try {
                ArchiveCatalogue data = new ArchiveCatalogue(host);
                if (LibraryNavigation.usesExternalLibrary(shelf)) games.addAll(ExternalLibrary.readPlatform(host, shelf));
                host.runOnUiThread(() -> {
                    if (host.isDestroyed()) return;
                    catalogue = data;
                    external = games;
                    index();
                });
            } catch (Exception failure) {
                android.util.Log.w("MuseumGames", "Cannot read games", failure);
                host.runOnUiThread(() -> {
                    if (resumed) view.games(new JSONArray(), host.getString(R.string.archive_check_failed));
                });
            }
        });
    }

    private void index() {
        if (external == null || local == null) return;
        installed.clear();
        view.clearGameLinks();
        for (List<AppItem> source : Arrays.asList(local, external)) for (AppItem item : source) {
            if (LibraryQuery.platform(item) != shelf || !GameShortcuts.launchable(host,item,shelf)) continue;
            String hash = item.getSourceHash();
            installed.putIfAbsent(hash == null || hash.isEmpty() ? "path:" + item.getPath() : hash, item);
        }
        render();
    }

    private void render() {
        if (!visible || !resumed || catalogue == null || local == null || host.isFinishing()) return;
        JSONArray rows = new JSONArray();
        Set<String> shown = new HashSet<>();
        try {
            for (JSONObject game : catalogue.games) {
                String key = game.optString("sha256");
                if (game.optInt("platform") == shelf && shown.add(key)) row(rows, key, game, installed.get(key));
            }
            for (Map.Entry<String,AppItem> entry : installed.entrySet()) {
                if (shown.add(entry.getKey())) row(rows, entry.getKey(), null, entry.getValue());
            }
            view.games(rows, host.getString(LibraryNavigation.available(shelf) ?
                    R.string.museum_games_soon : R.string.archive_engine_unavailable));
        } catch (JSONException e) { android.util.Log.e("MuseumGames", "Cannot render", e); }
    }

    private void row(JSONArray rows, String key, JSONObject game, AppItem owned) throws JSONException {
        String id = "item-" + UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String title = game != null ? game.optString("title") : owned.getTitle();
        String detail = game != null ? Formatter.formatShortFileSize(host,game.optLong("size")) + " · " +
                game.optString("license") : owned.getVersion();
        int art = game != null ? ArchiveActivity.gameArtwork(host,game,shelf) : PlatformGridView.stickerResource(host,shelf);
        if (game == null) view.gameIcon(id, owned);
        view.route(id, () -> {
            if (game != null) {
                android.content.Intent editionIntent = ArchiveActivity.intent(host, "games").putExtra("edition", game.optString("id"));
                if (host.getIntent().hasExtra(ArchiveActivity.MUSEUM_TAB)) {
                    editionIntent.putExtra(ArchiveActivity.MUSEUM_TAB, R.string.abyss_archive);
                    host.startActivityForResult(editionIntent, PlatformHistoryActivity.EDITION);
                } else host.startActivity(editionIntent);
            }
            else new MenuAlertBuilder(host).setTitle(title).setMessage(detail)
                    .setPositiveButton(R.string.play,(d,w) -> play(key)).setNegativeButton(android.R.string.cancel,null).show();
        });
        String label = host.getString(R.string.play);
        boolean enabled = LibraryNavigation.available(shelf);
        if (!enabled) label = host.getString(R.string.archive_engine_unavailable);
        else if (owned == null) {
            ArchiveDownloads.Item item = downloads.find("game:" + key);
            if (item == null) {
                enabled = catalogue.bundled(game) || host.getSystemService(ConnectivityManager.class).getActiveNetwork() != null;
                label = host.getString(enabled ? R.string.inline_get : R.string.inline_offline);
            } else {
                switch (item.state) {
                    case RUNNING: label = (item.done * 100 / Math.max(1,item.size)) + "%  Ⅱ"; break;
                    case WAITING: label = host.getString(R.string.download_waiting); break;
                    case PAUSED: label = host.getString(R.string.native_resume); break;
                    case FAILED: label = host.getString(R.string.system_retry); break;
                    case READY:
                        label = host.getString(R.string.install);
                        if (key.equals(requested) && !verifying) verify(item);
                        enabled = !verifying;
                        break;
                    case REMOVING: label = host.getString(R.string.system_remove); enabled = false; break;
                    default: label = host.getString(R.string.download_queued);
                }
                if (key.equals(requested) && (item.state == ArchiveDownloads.State.FAILED ||
                        item.state == ArchiveDownloads.State.REMOVING || item.state == ArchiveDownloads.State.PAUSED)) requested = null;
            }
        }
        boolean actionable = enabled;
        view.route("action-" + id, () -> {
            if (!actionable || !resumed) return;
            if (installed.containsKey(key)) play(key);
            else if (game != null) transfer(key, game);
        });
        rows.put(new JSONObject().put("id",id).put("title",title).put("detail",detail)
                .put("cover",view.cover(game)).put("icon",game == null).put("art",view.image(art)).put("label",label).put("enabled",enabled));
    }

    private void play(String key) {
        AppItem item = installed.get(key);
        if (resumed && item != null) ArchiveActivity.playOwned(host,repository,item);
    }

    private void transfer(String key, JSONObject game) {
        ArchiveDownloads.Item item = downloads.find("game:" + key);
        if (item != null) switch (item.state) {
            case QUEUED: case RUNNING: case WAITING:
                new MenuAlertBuilder(host).setTitle(item.title)
                        .setPositiveButton(R.string.archive_pause,(d,w) -> downloads.pause(item))
                        .setNeutralButton(R.string.download_remove,(d,w) -> downloads.remove(item))
                        .setNegativeButton(android.R.string.cancel,null).show();
                return;
            case REMOVING: return;
            default: break;
        }
        if (verifying || !visible) return;
        requested = key;
        downloads.enqueue(game, ArchiveDownloads.Kind.GAME);
        render();
    }

    private void verify(ArchiveDownloads.Item item) {
        final int session = generation;
        verifying = true;
        requested = null;
        worker.execute(() -> {
            try {
                File file = ArchiveActivity.verifiedFile(host, downloads, item);
                host.runOnUiThread(() -> {
                    verifying = false;
                    if (!resumed || host.getSupportFragmentManager().isStateSaved()) return;
                    render();
                    if (visible && session == generation && !installed.containsKey(item.digest)) AdditionalGames.install(host,host.getSupportFragmentManager(),
                            Uri.fromFile(file),false,false,shelf);
                });
            } catch (Exception failure) {
                host.runOnUiThread(() -> {
                    verifying = false;
                    if (resumed) {
                        render();
                        Toast.makeText(host,R.string.archive_download_again,Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }
}
