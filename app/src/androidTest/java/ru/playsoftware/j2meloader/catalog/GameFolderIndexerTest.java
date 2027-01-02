package ru.playsoftware.j2meloader.catalog;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.appsdb.SourceAlias;
import ru.playsoftware.j2meloader.catalog.FolderPreview.Kind;
import ru.playsoftware.j2meloader.catalog.FolderPreview.Reason;
import ru.playsoftware.j2meloader.config.Config;
import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.catalog.FolderPreviewTest.jad;
import static ru.playsoftware.j2meloader.catalog.FolderPreviewTest.jar;
import static ru.playsoftware.j2meloader.catalog.FolderPreviewTest.png;

public class GameFolderIndexerTest {
    private static final Uri TREE = Uri.parse("content://fixture.folders/tree/root");
    private Context context;
    private File root;
    private AppDatabase db;
    private final Map<String, List<Object[]>> folders = new HashMap<>();
    private final Map<String, File> sources = new HashMap<>();
    private final Set<String> blocked = new HashSet<>();
    private boolean loading;

    @Before public void setup() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = Files.createTempDirectory(target.getCacheDir().toPath(), "folder-test-").toFile();
        db = AppDatabase.open(target, root.getPath());
        ContentProvider provider = new ContentProvider() {
            @Override public boolean onCreate() { return true; }
            @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
                assertEquals("r", mode);
                File file = sources.get(DocumentsContract.getDocumentId(uri));
                if (file == null) throw new FileNotFoundException();
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            }
            @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String sort) {
                String id = DocumentsContract.getDocumentId(uri);
                if (blocked.contains(id)) throw new SecurityException("No nested access");
                MatrixCursor cursor = new MatrixCursor(columns);
                for (Object[] row : folders.getOrDefault(id, Collections.emptyList())) cursor.addRow(row);
                if (loading) {
                    android.os.Bundle extras = new android.os.Bundle();
                    extras.putBoolean(DocumentsContract.EXTRA_LOADING, true);
                    cursor.setExtras(extras);
                }
                return cursor;
            }
            @Override public String getType(Uri uri) { return DocumentsContract.Document.MIME_TYPE_DIR; }
            @Override public Uri insert(Uri uri, ContentValues values) { throw new AssertionError("Read only"); }
            @Override public int update(Uri uri, ContentValues values, String s, String[] args) { throw new AssertionError("Read only"); }
            @Override public int delete(Uri uri, String s, String[] args) { throw new AssertionError("Read only"); }
        };
        android.content.pm.ProviderInfo info = new android.content.pm.ProviderInfo();
        info.authority = "fixture.folders";
        provider.attachInfo(target, info);
        ContentResolver resolver = ContentResolver.wrap(provider);
        context = new ContextWrapper(target) {
            @Override public ContentResolver getContentResolver() { return resolver; }
        };
    }

    @After public void cleanup() throws Exception {
        Thread.interrupted();
        db.close();
        LibraryArchive.remove(root);
    }

    private void file(String parent, String id, String name) {
        folders.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(new Object[]{id, name, "application/octet-stream"});
    }
    private void dir(String parent, String id) {
        folders.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(new Object[]{id, id, DocumentsContract.Document.MIME_TYPE_DIR});
    }

    private void source(String id, String name, byte[] bytes) throws IOException {
        File file = File.createTempFile("document-", ".bin", root);
        Files.write(file.toPath(), bytes);
        sources.put(id, file);
        file("root", id, name);
    }

    private FolderPreview preview(GameFolderIndexer.Result result, int index) {
        FolderPreview info = result.previews.get(result.games.get(index).getSourceKey());
        assertNotNull(info);
        return info;
    }

    @Test public void looseIpaKeepsBundlePreviewAcrossDatabaseReopen() throws Exception {
        org.junit.Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.IPHONE_PROBE);
        String app = "Payload/Cedar.app/";
        String fields = "<?xml version=\"1.0\"?><plist version=\"1.0\"><dict>"
                + "<key>CFBundleName</key><string>Cedar Orbit</string>"
                + "<key>CFBundleDisplayName</key><string>Other</string>"
                + "<key>CFBundleIdentifier</key><string>invalid.example.cedar</string>"
                + "<key>CFBundleExecutable</key><string>Stub</string>"
                + "<key>CFBundleShortVersionString</key><string>1.23</string>";
        byte[] plist = (fields + "<key>CFBundleIconFile</key><string>Badge</string></dict></plist>")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] modern = (fields + "<key>CFBundleIcons</key><dict><key>CFBundlePrimaryIcon</key><dict>"
                + "<key>CFBundleIconFiles</key><array><string>Badge</string><string>Missing</string></array>"
                + "</dict></dict></dict></plist>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] badge = png(24, 24);
        byte[] ipa = FolderPreviewTest.zip(app + "Info.plist", plist, app + "Stub", new byte[0],
                app + "Badge.png", badge, app + "assets/game.bin", new byte[]{1});
        source("one", "download_01.IPA", ipa);
        source("two", "two_apps.ipa", FolderPreviewTest.zip(app + "Info.plist", plist,
                app + "Stub", new byte[0], "Payload/Fir.app/Info.plist", new byte[0]));
        source("pack", "pair.zip", FolderPreviewTest.zip("a.ipa", ipa, "b.IPA", ipa));
        source("broken", "no_art.ipa", FolderPreviewTest.zip(app + "Info.plist", plist,
                app + "Stub", new byte[0], app + "Badge.png", new byte[]{1}));
        source("modern", "retina.ipa", FolderPreviewTest.zip(app + "Info.plist", modern,
                app + "Stub", new byte[0], app + "Badge@2x.png", badge));
        source("missing", "no_executable.ipa", FolderPreviewTest.zip(app + "Info.plist", plist,
                app + "Badge.png", badge));

        GameFolderIndexer.Result scan = GameFolderIndexer.scan(context, TREE, null, root);
        assertEquals(6, scan.games.size());
        assertEquals(24, preview(scan, 0).platform);
        assertEquals(Kind.NATIVE, preview(scan, 0).kind);
        AppItem card = scan.games.get(0);
        assertEquals("Cedar Orbit", card.getTitle());
        assertEquals("1.23", card.getVersion());
        assertNotNull(card.getImagePath());
        assertTrue(card.getImagePath().startsWith(FolderPreviewCache.PREFIX));
        assertEquals("two apps", scan.games.get(1).getTitle());
        assertEquals("pair", scan.games.get(2).getTitle());
        for (int i = 1; i <= 2; i++) {
            assertNull(scan.games.get(i).getImagePath());
            assertNull(preview(scan, i).archiveEntry);
        }

        assertEquals("Cedar Orbit", scan.games.get(3).getTitle());
        assertNull(scan.games.get(3).getImagePath());
        assertEquals(preview(scan, 0).reason, preview(scan, 3).reason);
        assertEquals(card.getImagePath(), scan.games.get(4).getImagePath());
        assertEquals("no executable", scan.games.get(5).getTitle());
        assertNull(scan.games.get(5).getImagePath());
        assertTrue(db.appItemDao().insertIndexed(card) > 0);
        db.close();
        db = AppDatabase.open(context, root.getPath());
        AppItem saved = db.appItemDao().getBySourceKey(card.getSourceKey());
        assertNotNull(saved);
        assertEquals("indexed", saved.getPreparationState());
        assertEquals(0, saved.getPlayCount());
        assertEquals(card.getTitle(), saved.getTitle());
        assertEquals(card.getImagePath(), saved.getImagePath());
        assertTrue(new File(root, saved.getImagePath()).isFile());
        assertArrayEquals(ipa, Files.readAllBytes(sources.get("one").toPath()));
    }

    @Test public void localJadIconAndMetadataUseOneStableJarSourceBeforeInstallation() throws Exception {
        byte[] game = jar("", png(32, 32));
        byte[] descriptor = jad("game.jar", game.length, "MIDlet-Icon: /images/green.png");
        source("a1", "Game.JAD", descriptor);
        source("b2", "GAME.Jar", game);
        List<String> events = new ArrayList<>();
        GameFolderIndexer.Result result = GameFolderIndexer.scan(context, TREE,
                (visited, found, name) -> events.add(visited + "/" + found + "/" + name), root);
        assertEquals(Collections.singletonList("2/1/GAME.Jar"), events);
        assertEquals(1, result.games.size());
        assertEquals(1, result.previews.size());
        FolderPreview info = preview(result, 0);
        assertEquals(Kind.JAR, info.kind);
        assertFalse(info.needsReview());
        assertEquals("GAME.Jar", info.displayName);
        assertEquals(DocumentsContract.buildDocumentUriUsingTree(TREE, "b2"), info.uri);
        assertEquals(info.uri, info.jarUri);
        assertEquals(DocumentsContract.buildDocumentUriUsingTree(TREE, "a1"), info.jadUri);
        AppItem item = result.games.get(0);
        assertEquals(info.uri.toString(), item.getSourceUri());
        assertEquals("pending_" + SourceIdentity.shortId(SourceIdentity.key(info.jarUri)), item.getPath());
        assertEquals("Cedar", item.getTitle());
        assertEquals("Fixture", item.getAuthor());
        assertEquals("1.2", item.getVersion());
        assertEquals("indexed", item.getPreparationState());
        assertEquals(0, item.getPlayCount());
        assertTrue(new File(root, item.getImagePath()).isFile());
        assertEquals(new File(Config.getAppDir(), item.getImagePath()).getPath(), item.getImagePathExt());
        assertNull(item.getCoverPath());
        Collections.reverse(folders.get("root"));
        AppItem again = GameFolderIndexer.scan(context, TREE, null, root).games.get(0);
        assertEquals(item.getPath(), again.getPath());
        assertEquals(item.getImagePath(), again.getImagePath());
        assertArrayEquals(game, Files.readAllBytes(sources.get("b2").toPath()));
        assertArrayEquals(descriptor, Files.readAllBytes(sources.get("a1").toPath()));
    }

    @Test public void onlyLocalSiblingNamesCanPairDifferentStems() throws Exception {
        byte[] game = jar("", new byte[0]);
        source("one", "First Game.jar", game);
        source("two", "local.jad", jad("First%20Game.jar", game.length, ""));
        source("three", "remote.jad", jad("https://example.invalid/First%20Game.jar", game.length, ""));
        source("four", "outside.jad", jad("../First%20Game.jar", game.length, ""));
        GameFolderIndexer.Result result = GameFolderIndexer.scan(context, TREE, null, root);
        assertEquals(3, result.games.size());
        assertEquals(Reason.NONE, preview(result, 0).reason);
        assertEquals("two", DocumentsContract.getDocumentId(preview(result, 0).jadUri));
        for (int i = 1; i <= 2; i++) {
            FolderPreview missing = preview(result, i);
            assertEquals(Kind.JAD, missing.kind);
            assertEquals(Reason.MISSING_JAR, missing.reason);
            assertEquals("Cedar", result.games.get(i).getTitle());
            assertNull(missing.jarUri);
            assertEquals(missing.uri, missing.jadUri);
        }
    }

    @Test public void conflictingAndDuplicateDescriptorsAreNeverSilentlyChosen() throws Exception {
        byte[] game = jar("", new byte[0]);
        source("one", "One.jar", game);
        source("two", "One.jad", jad("One.jar", game.length + 1, ""));
        source("three", "Two.jar", game);
        source("four", "Two.jad", jad("Two.jar", game.length, ""));
        source("five", "TWO.JAD", jad("Two.jar", game.length, ""));
        GameFolderIndexer.Result result = GameFolderIndexer.scan(context, TREE, null, root);
        assertEquals(2, result.games.size());
        assertEquals(Reason.CONFLICT, preview(result, 0).reason);
        assertEquals(Reason.AMBIGUOUS, preview(result, 1).reason);
        assertNull(preview(result, 1).jadUri);
    }

    @Test public void unreadableAndCorruptDocumentsDoNotHideIndependentGames() throws Exception {
        file("root", "blocked", "Not_Here.jar");
        source("broken", "Broken_Game.jar", new byte[]{1, 2, 3});
        source("ok", "Readable.jar", jar("MIDlet-Icon: no-such.png", new byte[0]));
        GameFolderIndexer.Result result = GameFolderIndexer.scan(context, TREE, null, root);
        assertEquals(3, result.games.size());
        assertEquals(Reason.UNREADABLE, preview(result, 0).reason);
        assertEquals(Reason.CORRUPT, preview(result, 1).reason);
        assertEquals("Broken Game", result.games.get(1).getTitle());
        assertEquals(Reason.NONE, preview(result, 2).reason);
        assertEquals("Cedar", result.games.get(2).getTitle());
        assertNull(result.games.get(2).getImagePath());
    }

    @Test public void interruptionOnLastProgressEventCannotReturnPartialSuccess() throws Exception {
        file("root", "one", "One.mpn");
        try {
            GameFolderIndexer.scan(context, TREE, (visited, found, name) -> Thread.currentThread().interrupt());
            fail();
        } catch (java.io.InterruptedIOException expected) {
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test public void mixedFolderIncludesMophunKjxAndSingleJadButNotPairedDuplicates() throws Exception {
        file("root", "java", "Game.JAR"); file("root", "jad", "game.jad");
        file("root", "single", "Descriptor.JAD"); file("root", "china", "Other.KJX");
        file("root", "zip", "Collection.zip"); file("root", "seven", "Collection.7Z");
        file("root", "noise", "game.mpn.txt"); file("root", "rom", "phone.rom");
        dir("root", "nested"); file("nested", "mpn", "Deep_Abyss.MPN");
        GameFolderIndexer.Result result = GameFolderIndexer.scan(context, TREE);
        assertEquals(6, result.games.size()); assertFalse(result.limited);
        assertEquals("Deep Abyss", result.games.get(5).getTitle());
        assertEquals("indexed", result.games.get(5).getPreparationState());
        assertEquals("content://fixture.folders/tree/root/document/mpn", result.games.get(5).getSourceUri());
    }

    @Test public void blockedChildIsReportedAndAccessibleGamesRemainAvailable() throws Exception {
        dir("root", "blocked"); blocked.add("blocked"); file("root", "ok", "Game.mpn");
        GameFolderIndexer.Result result = GameFolderIndexer.scan(context, TREE);
        assertEquals(1, result.games.size()); assertEquals(1, result.skippedFolders);
        assertTrue(result.summary(context, 1).contains("could not be read"));
    }

    @Test public void inaccessibleOrLoadingRootIsNotReportedAsEmptySuccess() throws Exception {
        blocked.add("root");
        try { GameFolderIndexer.scan(context, TREE); fail(); } catch (IOException expected) { }
        blocked.clear(); loading = true;
        try { GameFolderIndexer.scan(context, TREE); fail(); } catch (IOException expected) { }
    }

    @Test public void cyclesAndDuplicateDocumentsDoNotDuplicateGames() throws Exception {
        dir("root", "nested"); dir("nested", "root");
        file("nested", "game", "One.mpn"); file("nested", "game", "One.mpn");
        assertEquals(1, GameFolderIndexer.scan(context, TREE).games.size());
    }

    @Test public void scanBudgetCountsUnsupportedDocumentsAndDepthIsReported() throws Exception {
        for (int i = 0; i < 10001; i++) file("root", "noise" + i, "file.txt");
        assertTrue(GameFolderIndexer.scan(context, TREE).limited);
        folders.clear();
        String parent = "root";
        for (int i = 0; i < 10; i++) { dir(parent, "level" + i); parent = "level" + i; }
        assertTrue(GameFolderIndexer.scan(context, TREE).limited);
    }

    @Test public void cancelledScanDoesNotReturnAPartialSuccess() throws Exception {
        Thread.currentThread().interrupt();
        try { GameFolderIndexer.scan(context, TREE); fail(); }
        catch (java.io.InterruptedIOException expected) { }
        finally { Thread.interrupted(); }
    }

    @Test public void rescanPreservesReadyEntriesFavoritesArtworkAndHistory() throws Exception {
        file("root", "one", "One.mpn"); file("root", "two", "Two.jar");
        List<AppItem> games = GameFolderIndexer.scan(context, TREE).games;
        AppItem ready = new AppItem("mophun-hash", "Custom title", "Publisher", "1");
        ready.setSourceKey("mophun:hash"); ready.setSourceUri(games.get(0).getSourceUri());
        ready.setFavorite(true); ready.setCoverPath("custom.png"); ready.setPlayCount(42);
        ready.setId((int) db.appItemDao().insertImported(ready));
        assertEquals(1, AppRepository.indexGames(db, games));
        assertEquals(0, AppRepository.indexGames(db, games));
        AppItem preserved = db.appItemDao().get(ready.getId());
        assertTrue(preserved.isFavorite()); assertEquals(42, preserved.getPlayCount());
        assertEquals("custom.png", preserved.getCoverPath()); assertEquals("Custom title", preserved.getTitle());
    }

    @Test public void validatedSourceAliasesAreNotAddedAsNewGames() throws Exception {
        file("root", "copy", "Copy.jar");
        List<AppItem> games = GameFolderIndexer.scan(context, TREE).games;
        AppItem ready = new AppItem("installed", "Title", "", "");
        ready.setId((int) db.appItemDao().insertImported(ready));
        db.appItemDao().rememberSourceAlias(new SourceAlias(games.get(0).getSourceKey(), "fingerprint", ready.getId()));
        assertEquals(0, AppRepository.indexGames(db, games));
        db.appItemDao().delete(ready);
        assertEquals(1, AppRepository.indexGames(db, games));
    }

    @Test public void insertionFailureRollsBackEntireDiscoveryBatch() throws Exception {
        file("root", "one", "One.jar"); file("root", "two", "Two.jar");
        List<AppItem> games = GameFolderIndexer.scan(context, TREE).games;
        games.get(1).setPreparationState("ready");
        try { AppRepository.indexGames(db, games); fail(); } catch (IllegalArgumentException expected) { }
        assertNull(db.appItemDao().getBySourceKey(games.get(0).getSourceKey()));
    }
}
