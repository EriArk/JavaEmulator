// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.appsdb;

import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.GameFolderIndexer;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FolderCatalogTest {
    private static final String AUTHORITY = "folder-catalog.invalid";
    private static final String PARENT = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "test:Games").toString();
    private static final String CHILD = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "test:Games/Arcade").toString();
    private static final String SHARED = "test:Games/Arcade/Shared.jar";
    private static final String INSTALLED = "test:Games/Arcade/Installed.jar";
    private static final String ALIAS = "test:Games/Arcade/Copy.jar";
    private static final Set<String> NONE = Collections.emptySet();

    private static String via(String tree, String id) {
        return DocumentsContract.buildDocumentUriUsingTree(Uri.parse(tree), id).toString();
    }

    private static String document(String id) {
        return DocumentsContract.buildDocumentUri(AUTHORITY, id).toString();
    }

    private static final class CatalogContext extends ContextWrapper implements AutoCloseable {
        private final File root;

        CatalogContext() throws IOException {
            super(InstrumentationRegistry.getInstrumentation().getTargetContext());
            root = Files.createTempDirectory(getCacheDir().toPath(), "folder-catalog-").toFile();
        }

        @Override public Context getApplicationContext() {
            return this;
        }

        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            return super.getSharedPreferences(root.getName(), MODE_PRIVATE);
        }

        @Override public ContentResolver getContentResolver() {
            throw new AssertionError("Catalog operations must work without document access");
        }

        AppDatabase open() {
            return AppDatabase.open(this, root.getAbsolutePath());
        }

        void createV4(String... parentOnly) {
            assertTrue(super.getSharedPreferences(root.getName(), MODE_PRIVATE).edit()
                    .putStringSet("pref_game_folders", new HashSet<>(Arrays.asList(PARENT, CHILD)))
                    .putString("game_folder_name:" + PARENT, "Games")
                    .putString("game_folder_name:" + CHILD, "Arcade").commit());
            try (SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(new File(root, "abyssme.db"), null)) {
                // Reproduce the exported 4.json independently of the current Room entities.
                old.execSQL("CREATE TABLE apps (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                        + "imagePath TEXT, coverPath TEXT, title TEXT, author TEXT, version TEXT, path TEXT, "
                        + "sourceUri TEXT, sourceKey TEXT, sourceHash TEXT, favorite INTEGER NOT NULL, "
                        + "lastPlayedAt INTEGER NOT NULL, playCount INTEGER NOT NULL, preparationState TEXT, lastError TEXT)");
                old.execSQL("CREATE UNIQUE INDEX index_apps_path ON apps(path)");
                old.execSQL("CREATE UNIQUE INDEX index_apps_sourceKey ON apps(sourceKey)");
                old.execSQL("CREATE TABLE source_aliases (sourceKey TEXT NOT NULL, fingerprint TEXT NOT NULL, "
                        + "appId INTEGER NOT NULL, PRIMARY KEY(sourceKey), FOREIGN KEY(appId) REFERENCES apps(id) "
                        + "ON UPDATE NO ACTION ON DELETE CASCADE)");
                old.execSQL("CREATE INDEX index_source_aliases_appId ON source_aliases(appId)");
                old.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
                old.execSQL("INSERT INTO room_master_table (id,identity_hash) VALUES(42,'944efb7d36f708f3c60bd63d2286a63f')");

                insert(old, 1, "installed", "My installation", via(CHILD, INSTALLED), "ready");
                old.execSQL("INSERT INTO source_aliases VALUES(?, 'fixture', 1)", new Object[]{via(CHILD, ALIAS)});
                // The edited row comes second, so choosing the lowest ID would lose the edits.
                insert(old, 2, "pending_child", "Shared", via(CHILD, SHARED), "indexed");
                insert(old, 3, "pending_parent", "My edit", via(PARENT, SHARED), "indexed");
                old.execSQL("UPDATE apps SET imagePath=path || '/icon.png', coverPath=path || '/cover.png', "
                        + "sourceHash='hash-' || id, favorite=1, lastPlayedAt=1734567890123, playCount=7 WHERE id IN (1,3)");
                for (int i = 0; i < parentOnly.length; i++) {
                    insert(old, 4 + i, "pending_only_" + i, parentOnly[i], via(PARENT, parentOnly[i]), "indexed");
                }
                old.setVersion(4);
            }
        }

        private static void insert(SQLiteDatabase old, int id, String path, String title, String uri, String state) {
            old.execSQL("INSERT INTO apps (id,path,title,author,version,sourceUri,sourceKey,favorite,"
                            + "lastPlayedAt,playCount,preparationState) VALUES (?,?,?,'Fixture','1',?,?,0,0,0,?)",
                    new Object[]{id, path, title, uri, uri, state});
        }

        @Override public void close() throws IOException {
            // Wait for outstanding apply() writes before deleting this test's preferences.
            super.getSharedPreferences(root.getName(), MODE_PRIVATE).edit().clear().commit();
            super.deleteSharedPreferences(root.getName());
            try (DirectoryStream<Path> files = Files.newDirectoryStream(root.toPath())) {
                for (Path file : files) Files.delete(file);
            }
            Files.delete(root.toPath());
        }
    }

    private static GameFolderIndexer.Result scan(String tree, String... ids) {
        GameFolderIndexer.Result result = new GameFolderIndexer.Result();
        for (String id : ids) {
            String uri = via(tree, id);
            AppItem game = new AppItem("pending_" + SourceIdentity.shortId(uri), "Scanned " + id, "Fixture", "2");
            game.setSourceUri(uri);
            game.setSourceKey(uri);
            game.setPreparationState("indexed");
            game.setImagePath(".folder-previews/scan.png");
            result.games.add(game);
        }
        return result;
    }

    private static void assertPersonalData(AppItem game, int id, String path, String title) {
        assertNotNull(game);
        assertEquals(id, game.getId());
        assertEquals(path, game.getPath());
        assertEquals(title, game.getTitle());
        assertEquals(path + "/icon.png", game.getImagePath());
        assertEquals(path + "/cover.png", game.getCoverPath());
        assertEquals("hash-" + id, game.getSourceHash());
        assertTrue(game.isFavorite());
        assertEquals(1734567890123L, game.getLastPlayedAt());
        assertEquals(7, game.getPlayCount());
    }

    private static void assertInstalled(AppItemDao dao) {
        AppItem game = dao.getSourceAlias(via(CHILD, ALIAS), "fixture");
        assertPersonalData(game, 1, "installed", "My installation");
        assertEquals("ready", game.getPreparationState());
        assertEquals("1", game.getVersion());
        assertEquals(via(CHILD, INSTALLED), game.getSourceUri());
        assertEquals(via(CHILD, INSTALLED), game.getSourceKey());
    }

    private static void assertSharedCard(AppItemDao dao, String tree) {
        AppItem game = dao.get(3);
        assertPersonalData(game, 3, "pending_parent", "My edit");
        assertEquals("detached", dao.get(2).getPreparationState());
        assertEquals("indexed", game.getPreparationState());
        assertEquals(via(tree, SHARED), game.getSourceUri());
        assertEquals(via(tree, SHARED), game.getSourceKey());
        assertEquals(3, dao.get("My edit", "Fixture").getId());
    }

    @Test public void upgradeRestoresBothTreesAndReconnectsTheEditedCardAfterReopen() throws Exception {
        try (CatalogContext context = new CatalogContext()) {
            context.createV4();
            try (AppDatabase db = context.open()) {
                assertEquals(5, db.getOpenHelper().getWritableDatabase().getVersion());
                AppItemDao dao = db.appItemDao();
                FolderCatalog catalog = new FolderCatalog(context, db);
                assertTrue(dao.folderLinks().isEmpty());
                assertInstalled(dao);
                assertEquals(new HashSet<>(Arrays.asList(via(PARENT, INSTALLED), via(PARENT, ALIAS))),
                        catalog.index(Uri.parse(PARENT), "Games", scan(PARENT, SHARED, INSTALLED, ALIAS), NONE));
                assertEquals(3, dao.sourcedGames().size());
                assertSharedCard(dao, PARENT);
                assertEquals("Scanned " + SHARED, dao.indexedTitle(document(SHARED), via(PARENT, SHARED)));
            }
            try (AppDatabase db = context.open()) {
                AppItemDao dao = db.appItemDao();
                FolderCatalog catalog = new FolderCatalog(context, db);
                Set<String> roots = new HashSet<>();
                for (FolderLink link : dao.folderLinks()) {
                    if (!document(SHARED).equals(link.document)) continue;
                    assertEquals(via(link.folder, SHARED), link.uri);
                    roots.add(link.folder);
                }
                assertEquals(new HashSet<>(Arrays.asList(PARENT, CHILD)), roots);
                assertEquals(0, catalog.removalCount(PARENT, NONE));
                assertTrue(catalog.remove(PARENT, 0, NONE));
                assertSharedCard(dao, CHILD);
                assertEquals(1, catalog.removalCount(CHILD, NONE));
                assertTrue(catalog.remove(CHILD, 1, NONE));
                assertTrue(catalog.folders().isEmpty());
                assertTrue(dao.folderLinks().isEmpty());
                assertInstalled(dao);
            }
            try (AppDatabase db = context.open()) {
                AppItemDao dao = db.appItemDao();
                FolderCatalog catalog = new FolderCatalog(context, db);
                AppItem hidden = dao.get(3);
                assertPersonalData(hidden, 3, "pending_parent", "My edit");
                assertEquals("detached", hidden.getPreparationState());
                assertNull(hidden.getSourceKey());
                assertEquals(document(SHARED), hidden.getSourceUri());
                assertNull(dao.get("My edit", "Fixture"));
                assertTrue(dao.getBySourceHash("hash-3").isEmpty());
                assertFalse(dao.containsIndexedSource(via(CHILD, SHARED), document(SHARED)));
                assertTrue(catalog.index(Uri.parse(CHILD), "Arcade again", scan(CHILD, SHARED), NONE).isEmpty());
                assertSharedCard(dao, CHILD);
                assertEquals(3, dao.sourcedGames().size());
                assertEquals("Arcade again", catalog.name(CHILD));
                assertEquals(1, catalog.removalCount(CHILD, NONE));
                assertInstalled(dao);
            }
        }
    }

    @Test public void offlineRemovalRejectsStaleCountsBeforeTheFirstRescan() throws Exception {
        String externalId = "test:Games/External.jar";
        Set<String> external = Collections.singleton(document(externalId));
        try (CatalogContext context = new CatalogContext()) {
            context.createV4("test:Games/Only.jar", externalId);
            try (AppDatabase db = context.open()) {
                AppItemDao dao = db.appItemDao();
                FolderCatalog catalog = new FolderCatalog(context, db);
                assertEquals(3, catalog.placeholders(PARENT).size());
                assertEquals(1, catalog.placeholders(CHILD).size());
                assertEquals(3, catalog.placeholders(CHILD).get(0).getId());
                int withExternal = catalog.removalCount(PARENT, external);
                int withoutExternal = catalog.removalCount(PARENT, NONE);
                assertEquals(1, withExternal);
                assertEquals(2, withoutExternal);
                assertFalse(catalog.remove(PARENT, withExternal, NONE));
                assertFalse(catalog.remove(PARENT, withoutExternal, external));
                assertTrue(dao.folderLinks().isEmpty());
                assertEquals("Games", catalog.name(PARENT));
                assertEquals(new HashSet<>(Arrays.asList(PARENT, CHILD)), catalog.folders());
                assertEquals(3, catalog.placeholders(PARENT).size());
                assertEquals("indexed", dao.get(2).getPreparationState());
                assertEquals(via(PARENT, SHARED), dao.get(3).getSourceUri());
                assertTrue(catalog.remove(PARENT, withExternal, external));
                assertFalse(catalog.remove(PARENT, 0, NONE));
            }
            try (AppDatabase db = context.open()) {
                FolderCatalog catalog = new FolderCatalog(context, db);
                AppItemDao dao = db.appItemDao();
                assertEquals(Collections.singleton(CHILD), catalog.folders());
                assertEquals("", catalog.name(PARENT));
                assertEquals("Arcade", catalog.name(CHILD));
                assertEquals(1, dao.folderLinks().size());
                assertTrue(catalog.placeholders(PARENT).isEmpty());
                assertEquals(1, catalog.removalCount(CHILD, NONE));
                assertEquals("detached", dao.get(4).getPreparationState());
                assertEquals("detached", dao.get(5).getPreparationState());
                assertSharedCard(dao, CHILD);
                assertInstalled(dao);
            }
        }
    }
}
