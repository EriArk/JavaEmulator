// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.appsdb;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.annotation.WorkerThread;
import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CancellationException;

import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.FolderPreview;
import ru.playsoftware.j2meloader.catalog.GameFolderIndexer;
import ru.playsoftware.j2meloader.catalog.LibraryImporter;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** A document can be reached through several unrelated SAF tree grants. */
public final class FolderCatalog {
    private static final String ROOTS = "pref_game_folders";
    private static final String NAME = "game_folder_name:";
    private static final String INDEXED = "indexed", DETACHED = "detached";
    private final SharedPreferences preferences;
    private final AppDatabase database;

    public FolderCatalog(Context context, AppDatabase database) {
        preferences = PreferenceManager.getDefaultSharedPreferences(context);
        this.database = database;
    }

    public static boolean hasFolders(Context context) {
        return !PreferenceManager.getDefaultSharedPreferences(context)
                .getStringSet(ROOTS, Collections.emptySet()).isEmpty();
    }

    public Set<String> folders() {
        return new HashSet<>(preferences.getStringSet(ROOTS, Collections.emptySet()));
    }

    public String name(String folder) {
        return preferences.getString(NAME + folder, "");
    }

    public static String document(String uri) {
        return SourceIdentity.libraryKey(uri);
    }

    private static String installationKey(String key) {
        int entry = key.indexOf('#');
        return entry < 0 ? document(key) : document(key.substring(0, entry)) + key.substring(entry);
    }

    private static String tree(String value) {
        if (value == null) return null;
        try {
            Uri uri = Uri.parse(value);
            if (DocumentsContract.isTreeUri(uri))
                return DocumentsContract.buildTreeDocumentUri(uri.getAuthority(),
                        DocumentsContract.getTreeDocumentId(uri)).toString();
        } catch (IllegalArgumentException ignored) { }
        return null;
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    /** The snapshot is read and used inside one transaction. No provider I/O while holding the DB lock. */
    private static final class State {
        final AppItemDao dao;
        final Map<String, Map<String, FolderLink>> links = new HashMap<>();
        final Map<String, List<AppItem>> placeholders = new HashMap<>();
        final Set<String> installed = new HashSet<>();

        State(AppItemDao dao, Set<String> folders) {
            this.dao = dao;
            for (FolderLink link : dao.folderLinks()) add(link);
            for (SourceAlias alias : dao.sourceAliases()) installed.add(installationKey(alias.sourceKey));
            for (AppItem app : dao.sourcedGames()) {
                checkCancelled();
                String uri = app.getSourceUri();
                if ("ready".equals(app.getPreparationState())) {
                    if (app.getSourceKey() != null) installed.add(installationKey(app.getSourceKey()));
                    if (uri != null && (app.getSourceKey() == null || !app.getSourceKey().contains("#")))
                        installed.add(document(uri));
                    continue;
                }
                if (uri == null || app.getPath() == null || !app.getPath().startsWith("pending_") ||
                        !(INDEXED.equals(app.getPreparationState()) || DETACHED.equals(app.getPreparationState())))
                    continue;
                String doc = document(uri);
                placeholders.computeIfAbsent(doc, k -> new ArrayList<>()).add(app);
                // A v4 catalog has no joins. Use the tree actually recorded on each
                // row, including the second copy made by an overlapping old scan.
                String root = tree(uri);
                if (root != null && folders.contains(root) && !members(doc).containsKey(root))
                    add(new FolderLink(root, doc, uri, null));
            }
        }

        Map<String, FolderLink> members(String doc) {
            return links.getOrDefault(doc, Collections.emptyMap());
        }

        void add(FolderLink link) {
            links.computeIfAbsent(link.document, k -> new LinkedHashMap<>()).put(link.folder, link);
        }

        List<AppItem> pending(String doc) {
            return placeholders.getOrDefault(doc, Collections.emptyList());
        }

        AppItem primary(String doc) {
            AppItem chosen = null;
            for (AppItem game : pending(doc)) {
                if (chosen == null || rank(game) > rank(chosen)) chosen = game;
            }
            return chosen;
        }

        private static int rank(AppItem game) {
            return (INDEXED.equals(game.getPreparationState()) ? 8 : 0) + (game.isFavorite() ? 4 : 0)
                    + (game.getCoverPath() != null ? 2 : 0) + (game.getImagePath() != null ? 1 : 0);
        }

        void hide(AppItem game, String doc) {
            if (DETACHED.equals(game.getPreparationState())) return;
            // Retain the whole card for reconnect, without retaining this tree
            // in the UI or reserving the old installer's unique key.
            game.setPreparationState(DETACHED);
            game.setSourceUri(doc);
            game.setSourceKey(null);
            dao.update(game);
        }

        void hideOthers(String doc, AppItem keep) {
            for (AppItem game : pending(doc)) if (game != keep) hide(game, doc);
        }

        boolean renameAllowed(AppItem game, String doc, FolderPreview preview) {
            boolean knownTitle = false;
            for (FolderLink link : members(doc).values()) {
                if (link.indexedTitle == null) continue;
                if (link.uri.equals(game.getSourceUri())) return link.indexedTitle.equals(game.getTitle());
                knownTitle = true;
            }
            // Only legacy rows without a recorded title used the stem. A user may rename
            // a newer card back to its stem, which is itself an intentional choice.
            if (knownTitle || preview == null) return false;
            String name = preview.displayName;
            int dot = name.lastIndexOf('.');
            String stem = name.substring(0, dot < 0 ? name.length() : dot).replace('_', ' ').trim();
            return Objects.equals(game.getTitle(), stem.isEmpty() ? name : stem);
        }

        void refresh(AppItem game, AppItem incoming, FolderPreview preview, String doc) {
            String title = renameAllowed(game, doc, preview) ? incoming.getTitle() : game.getTitle();
            AppItem next = new AppItem(game.getPath(), title,
                    incoming.getAuthor().isEmpty() ? game.getAuthor() : incoming.getAuthor(),
                    incoming.getVersion().isEmpty() ? game.getVersion() : incoming.getVersion());
            next.setId(game.getId());
            next.setSourceUri(incoming.getSourceUri());
            next.setSourceKey(incoming.getSourceKey());
            next.setSourceHash(game.getSourceHash());
            next.setFavorite(game.isFavorite());
            next.setLastPlayedAt(game.getLastPlayedAt());
            next.setPlayCount(game.getPlayCount());
            next.setPreparationState(INDEXED);
            next.setLastError(game.getLastError());
            next.setCoverPath(game.getCoverPath());
            String icon = game.getImagePath();
            next.setImagePath(incoming.getImagePath() != null &&
                    (icon == null || icon.startsWith(".folder-previews/")) ? incoming.getImagePath() : icon);
            dao.update(next);
            incoming.setTitle(title);
            incoming.setImagePath(next.getImagePath());
            incoming.setId(next.getId());
        }

        void rememberLegacyLinks() {
            List<FolderLink> inherited = new ArrayList<>();
            for (Map<String, FolderLink> entries : links.values())
                for (FolderLink link : entries.values()) if (link.indexedTitle == null) inherited.add(link);
            if (!inherited.isEmpty()) dao.linkFolder(inherited);
        }

        int forget(String folder, boolean apply, Set<String> external) {
            int count = 0;
            for (Map.Entry<String, Map<String, FolderLink>> e : links.entrySet()) {
                checkCancelled();
                String doc = e.getKey();
                Map<String, FolderLink> grants = e.getValue();
                if (!grants.containsKey(folder)) continue;
                AppItem game = primary(doc);
                if (game == null || !INDEXED.equals(game.getPreparationState())) continue;
                boolean last = grants.size() == 1;
                boolean visible = !installed.contains(doc) && !external.contains(doc);
                if (last && visible) count++;
                if (!apply) continue;
                if (last || !visible) {
                    hideOthers(doc, null);
                } else {
                    hideOthers(doc, game);
                    if (folder.equals(tree(game.getSourceUri()))) {
                        for (FolderLink other : grants.values()) if (!folder.equals(other.folder)) {
                            game.setSourceUri(other.uri);
                            game.setSourceKey(SourceIdentity.key(Uri.parse(other.uri)));
                            dao.update(game);
                            break;
                        }
                    }
                }
            }
            if (apply) {
                rememberLegacyLinks();
                dao.unlinkFolder(folder);
            }
            return count;
        }
    }

    /** Scan records hold the original readable URIs. Identity ignores the route through a tree. */
    @WorkerThread
    public Set<String> index(Uri folder, String name, GameFolderIndexer.Result result, Set<String> external) {
        synchronized (LibraryImporter.class) {
            String root = folder.toString();
            Set<String> folders = folders();
            Set<String> existing = database.runInTransaction(() -> {
                State state = new State(database.appItemDao(), folders);
                state.rememberLegacyLinks();
                List<FolderLink> updated = new ArrayList<>();
                Set<String> done = new HashSet<>();
                Set<String> seen = new HashSet<>();
                for (AppItem game : result.games) {
                    checkCancelled();
                    String key = game.getSourceKey(), uri = game.getSourceUri();
                    if (!INDEXED.equals(game.getPreparationState()) || key == null || !root.equals(tree(uri)))
                        throw new IllegalArgumentException("Expected a document from the selected folder");
                    String doc = document(key);
                    if (!seen.add(doc)) continue;
                    updated.add(new FolderLink(root, doc, uri, game.getTitle()));
                    FolderPreview preview = result.previews.get(key);
                    boolean archive = preview != null && preview.archiveEntry != null
                            && state.installed.contains(doc + "#" + preview.archiveEntry);
                    if (archive || state.installed.contains(doc) || external.contains(doc)) {
                        state.hideOthers(doc, null);
                        done.add(key);
                        continue;
                    }
                    AppItem previous = state.primary(doc);
                    if (previous == null) {
                        long id = state.dao.insertIndexed(game);
                        if (id == -1) throw new IllegalStateException("Conflicting source record");
                        game.setId((int) id);
                    } else {
                        state.hideOthers(doc, previous);
                        state.refresh(previous, game, preview, doc);
                    }
                }
                checkCancelled();
                state.dao.linkFolder(updated);
                return done;
            });
            folders.add(root);
            SharedPreferences.Editor editor = preferences.edit().putStringSet(ROOTS, folders);
            if (name != null && !name.isEmpty()) editor.putString(NAME + root, name);
            editor.apply();
            return existing;
        }
    }

    /** Resolve only the external shelves present in this source. Does not require source access. */
    @WorkerThread
    public List<AppItem> placeholders(String folder) {
        return database.runInTransaction(() -> {
            State state = new State(database.appItemDao(), folders());
            List<AppItem> result = new ArrayList<>();
            for (String doc : state.placeholders.keySet()) {
                if (!state.members(doc).containsKey(folder)) continue;
                AppItem game = state.primary(doc);
                if (game != null && INDEXED.equals(game.getPreparationState())) result.add(game);
            }
            return result;
        });
    }

    /** Preview and apply the same calculation. Do not remove more cards than were confirmed. */
    @WorkerThread
    public int removalCount(String folder, Set<String> external) {
        synchronized (LibraryImporter.class) {
            return database.runInTransaction(() ->
                    new State(database.appItemDao(), folders()).forget(folder, false, external));
        }
    }

    @WorkerThread
    public boolean remove(String folder, int confirmed, Set<String> external) {
        synchronized (LibraryImporter.class) {
            Set<String> folders = folders();
            if (!folders.contains(folder)) return false;
            boolean removed = database.runInTransaction(() -> {
                State state = new State(database.appItemDao(), folders);
                if (state.forget(folder, false, external) != confirmed) return false;
                state.forget(folder, true, external);
                return true;
            });
            if (!removed) return false;
            folders.remove(folder);
            preferences.edit().putStringSet(ROOTS, folders).remove(NAME + folder).apply();
            // Earlier versions did not record ownership of persisted URI grants.
            // Other importers and installed games may still use them.
            return true;
        }
    }
}
