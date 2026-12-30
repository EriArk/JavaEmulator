// SPDX-License-Identifier: GPL-3.0-only
package ru.woesss.j2me.installer;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.appsdb.FolderLink;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.woesss.j2me.installer.FolderInstaller.Reason;
import ru.woesss.j2me.installer.FolderInstaller.Result;
import ru.woesss.j2me.installer.FolderInstaller.Status;
import ru.woesss.j2me.jar.Descriptor;

import static org.junit.Assert.*;

/** Isolated library and opaque document IDs. The MIT Sudoku JAR is an existing androidTest asset. */
public class FolderInstallerTest {
    private static final Uri JAR = Uri.parse("content://fixture.folder/tree/base/document/42");
    private static final Uri JAD = Uri.parse("content://fixture.folder/tree/base/document/84");
    private static final byte[] MARKER = {5, 8, 13};
    private Application app, documents;
    private File root, jar, jad, cache;
    private String previous, descriptor;
    private Method init;
    private AppRepository repository;

    @Before public void setUp() throws Exception {
        app = (Application) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        root = Files.createTempDirectory(app.getCacheDir().toPath(), "folder-test-").toFile();
        cache = new File(root, "private-cache");
        assertTrue(cache.mkdir());
        jar = new File(root, "My Game.JAR");
        jad = new File(root, "local.jad");
        try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                .open("SudokuJ2ME-0.1.jar")) {
            Files.copy(in, jar.toPath());
        }
        descriptor = "MIDlet-Name: Sudoku J2ME\nMIDlet-Vendor: Netpress.com\nMIDlet-Version: 0.1\n"
                + "MIDlet-Jar-URL: My%20Game.jar\nMIDlet-Jar-Size: " + jar.length() + "\nFixture: kept\n";
        Files.write(jad.toPath(), descriptor.getBytes(StandardCharsets.UTF_8));
        documents = documents();
        previous = Config.getEmulatorDir();
        init = Config.class.getDeclaredMethod("initDirs", String.class);
        init.setAccessible(true);
        init.invoke(null, root.getPath());
        repository = new AppListModel(app).getAppRepository();
        assertTrue(repository.getAll().firstOrError().blockingGet().isEmpty());
    }

    @After public void tearDown() throws Exception {
        try {
            if (repository != null) {
                Field field = AppRepository.class.getDeclaredField("databaseExecutor");
                field.setAccessible(true);
                ExecutorService worker = (ExecutorService) field.get(repository);
                repository.close();
                assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS));
            }
        } finally {
            if (init != null) init.invoke(null, previous);
            if (root != null) FileUtils.deleteDirectory(root);
        }
    }

    private Application documents() {
        ContentProvider provider = new ContentProvider() {
            private File file(Uri uri) {
                if (JAR.equals(uri)) return jar;
                if (JAD.equals(uri)) return jad;
                throw new AssertionError("Unexpected document " + uri);
            }
            @Override public boolean onCreate() { return true; }
            @Override public String getType(Uri uri) { return "application/octet-stream"; }
            @Override public Cursor query(Uri u, String[] p, String s, String[] args, String sort) {
                MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
                cursor.addRow(new Object[]{file(u).getName()});
                return cursor;
            }
            @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
                assertEquals("r", mode);
                return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
            }
            @Override public Uri insert(Uri u, ContentValues v) { throw new AssertionError(); }
            @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new AssertionError(); }
            @Override public int delete(Uri u, String s, String[] a) { throw new AssertionError(); }
        };
        ProviderInfo info = new ProviderInfo();
        info.authority = JAR.getAuthority();
        provider.attachInfo(app, info);
        ContentResolver resolver = ContentResolver.wrap(provider);
        return new Application() {
            @Override public File getCacheDir() { return FolderInstallerTest.this.cache; }
            @Override public ContentResolver getContentResolver() { return resolver; }
        };
    }

    private AppItem index(Uri source, String title) {
        String key = SourceIdentity.key(source);
        AppItem row = new AppItem("pending_" + SourceIdentity.shortId(key), title, "", "");
        row.setPreparationState("indexed");
        row.setSourceUri(source.toString());
        row.setSourceKey(key);
        row.setFavorite(true);
        assertEquals(1, repository.indexGames(Collections.singletonList(row)));
        return repository.getBySourceKey(key);
    }

    @Test public void pairPromotesJarCardKeepsArtAndNeverRecordsPlay() throws Exception {
        AppItem before = index(JAR, "My Game");
        String hash = SourceIdentity.sha256(jar);
        File save = new File(Config.getDataDir(), before.getPath() + "/marker");
        Files.createDirectories(save.getParentFile().toPath());
        Files.write(save.toPath(), MARKER);
        File icon = new File(before.getPathExt(), GameArtwork.USER_ICON);
        Files.createDirectories(icon.getParentFile().toPath());
        Files.write(icon.toPath(), MARKER);
        File dialog = new File(cache, "installer/tmp.jar");
        assertTrue(dialog.getParentFile().mkdir());
        Files.write(dialog.toPath(), MARKER);

        Result result = FolderInstaller.install(documents, repository, JAR, JAD);
        assertEquals(Status.INSTALLED, result.status);
        AppItem installed = repository.get(before.getId());
        assertEquals("ready", installed.getPreparationState());
        assertEquals(before.getPath(), installed.getPath());
        assertEquals(before.getSourceKey(), installed.getSourceKey());
        assertEquals(JAR.toString(), installed.getSourceUri());
        assertEquals("Sudoku J2ME", installed.getTitle());
        assertTrue(installed.isFavorite());
        assertEquals(0, installed.getPlayCount());
        assertEquals(0L, installed.getLastPlayedAt());
        assertEquals(icon.getPath(), installed.getImagePathExt());
        assertArrayEquals(MARKER, Files.readAllBytes(icon.toPath()));
        assertTrue(new File(installed.getPathExt(), Config.MIDLET_ICON_FILE).isFile());
        Descriptor stored = new Descriptor(new File(installed.getPathExt(), Config.MIDLET_MANIFEST_FILE), false);
        assertEquals("kept", stored.getAttrs().get("Fixture"));
        assertEquals(Status.SKIPPED, FolderInstaller.install(documents, repository, JAR, JAD).status);
        Files.write(jad.toPath(), descriptor.replace("kept", "changed").getBytes(StandardCharsets.UTF_8));
        assertEquals(Reason.CONFLICT, FolderInstaller.install(documents, repository, JAR, JAD).reason);
        assertEquals(1, repository.getAll().firstOrError().blockingGet().size());
        assertEquals(hash, SourceIdentity.sha256(jar));
        assertArrayEquals(MARKER, Files.readAllBytes(save.toPath()));
        assertArrayEquals(MARKER, Files.readAllBytes(dialog.toPath()));
        assertArrayEquals(new String[]{"installer"}, cache.list());
    }

    @Test public void invalidOrNonlocalPairsLeaveThePendingCardAlone() throws Exception {
        AppItem before = index(JAR, "My Game");
        for (String bad : new String[]{descriptor.replace("0.1", "0.2"),
                descriptor.replace("My%20Game.jar", "https://example.invalid/My%20Game.jar"),
                descriptor.replace("My%20Game.jar", "../My%20Game.jar"),
                descriptor.replace(String.valueOf(jar.length()), "1"), descriptor.replace("Netpress", "Other")}) {
            Files.write(jad.toPath(), bad.getBytes(StandardCharsets.UTF_8));
            Result result = FolderInstaller.install(documents, repository, JAR, JAD);
            assertEquals(Status.REVIEW, result.status);
            assertEquals(Reason.DESCRIPTOR, result.reason);
        }
        assertEquals(Reason.DEPENDENCY, FolderInstaller.install(documents, repository, JAD, null).reason);
        assertEquals(Reason.DEPENDENCY, FolderInstaller.install(documents, repository,
                Uri.parse("https://example.invalid/game.jar"), null).reason);
        Files.write(jar.toPath(), MARKER);
        assertEquals(Reason.INVALID, FolderInstaller.install(documents, repository, JAR, null).reason);
        assertEquals("indexed", repository.get(before.getId()).getPreparationState());
        assertFalse(new File(before.getPathExt()).exists());
        assertEquals(0, cache.list().length);
    }

    @Test public void looseJarRetainsDeliberateRenameAndIndexedDuplicateNeedsReview() throws Exception {
        AppItem before = index(JAR, "My own title");
        try (AppDatabase db = AppDatabase.open(app, root.getPath())) {
            db.appItemDao().linkFolder(Collections.singletonList(new FolderLink("content://fixture.folder/tree/base",
                    SourceIdentity.libraryKey(before.getSourceKey()), JAR.toString(), "Sudoku J2ME")));
        }
        Result result = FolderInstaller.install(documents, repository, JAR, null);
        assertEquals(Status.INSTALLED, result.status);
        assertEquals("My own title", repository.get(before.getId()).getTitle());
        Uri copy = Uri.fromFile(jar);
        AppItem duplicate = index(copy, "My Game");
        int id = duplicate.getId();
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(app, repository, copy, null, id).reason);
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(app, repository, copy, null).reason);
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(app, repository, copy, null, before.getId()).reason);
        assertEquals("indexed", repository.get(id).getPreparationState());
        assertFalse(new File(duplicate.getPathExt()).exists());
        File save = new File(Config.getDataDir(), before.getPath() + "/original");
        Files.createDirectories(save.getParentFile().toPath());
        Files.write(save.toPath(), MARKER);
        File settings = new File(Config.getConfigsDir(), duplicate.getPath() + "/settings");
        Files.createDirectories(settings.getParentFile().toPath());
        Files.write(settings.toPath(), MARKER);
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(app, repository, copy, null).reason);
        Result separate = FolderInstaller.installSeparately(app, repository, copy, null, id);
        assertEquals(Status.INSTALLED, separate.status);
        assertEquals(id, separate.app.getId());
        AppItem installed = repository.get(id);
        assertEquals(duplicate.getPath(), installed.getPath());
        assertEquals(copy.toString(), installed.getSourceUri());
        assertEquals(result.app.getSourceHash(), installed.getSourceHash());
        assertTrue(installed.isFavorite());
        assertEquals(0L, installed.getLastPlayedAt());
        assertEquals(0, installed.getPlayCount());
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(app, repository, copy, null, id).reason);
        assertEquals(Status.SKIPPED, FolderInstaller.install(app, repository, copy, null).status);
        assertEquals(Status.SKIPPED, FolderInstaller.install(documents, repository, JAR, null).status);
        assertEquals("My own title", repository.get(before.getId()).getTitle());
        assertEquals(2, repository.getAll().firstOrError().blockingGet().size());
        assertArrayEquals(MARKER, Files.readAllBytes(save.toPath()));
        assertArrayEquals(MARKER, Files.readAllBytes(settings.toPath()));
    }

    @Test public void consentRequiresTheReviewedPairAndIntactInstallation() throws Exception {
        Uri original = Uri.fromFile(jar);
        index(original, "Original");
        Result first = FolderInstaller.install(app, repository, original, Uri.fromFile(jad));
        assertEquals(Status.INSTALLED, first.status);
        AppItem pending = index(JAR, "My Game");
        int id = pending.getId();
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(documents, repository, JAR, JAD).reason);
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(documents, repository, JAR, null, id).reason);
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(documents, repository, JAR, JAD).reason);
        Files.write(jad.toPath(), descriptor.replace("kept", "changed").getBytes(StandardCharsets.UTF_8));
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(documents, repository, JAR, JAD, id).reason);
        Files.write(jad.toPath(), descriptor.getBytes(StandardCharsets.UTF_8));
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(documents, repository, JAR, JAD, id).reason);
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(documents, repository, JAR, JAD).reason);
        File savedJar = new File(first.app.getPathExt(), Config.MIDLET_RES_FILE);
        Files.write(savedJar.toPath(), MARKER);
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(documents, repository, JAR, JAD, id).reason);
        assertArrayEquals(MARKER, Files.readAllBytes(savedJar.toPath()));
        assertEquals("indexed", repository.get(id).getPreparationState());
        assertFalse(new File(pending.getPathExt()).exists());
        assertEquals(0, cache.list().length);
        Files.write(savedJar.toPath(), Files.readAllBytes(jar.toPath()));
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(documents, repository, JAR, JAD).reason);
        assertEquals(Status.INSTALLED, FolderInstaller.installSeparately(documents, repository, JAR, JAD, id).status);
        assertEquals(Status.SKIPPED, FolderInstaller.install(documents, repository, JAR, JAD).status);
    }

    @Test public void multipleGamesNeedChoiceAndSingleArchiveKeepsTheIndexedId() throws Exception {
        Uri multi = archive("multi.zip", "one.jar", "two.jar");
        assertEquals(Reason.ARCHIVE, FolderInstaller.install(app, repository, multi, null).reason);
        assertEquals(Reason.UNSUPPORTED, FolderInstaller.install(app, repository, archive("other.zip", "one.mpn"), null).reason);
        assertTrue(repository.getAll().firstOrError().blockingGet().isEmpty());
        Uri earlier = archive("earlier.zip", "early.jar");
        AppItem lowerId = index(earlier, "earlier");
        Uri single = archive("single.zip", "nested/game.jar");
        AppItem before = index(single, "single");
        Result result = FolderInstaller.install(app, repository, single, null);
        assertEquals(Status.INSTALLED, result.status);
        assertEquals(before.getId(), result.app.getId());
        assertEquals(SourceIdentity.key(single) + "#nested/game.jar", result.app.getSourceKey());
        assertEquals(Status.SKIPPED, FolderInstaller.install(app, repository, single, null).status);
        assertEquals(2, repository.getAll().firstOrError().blockingGet().size());
        AppItem choice = index(multi, "multiple");
        assertEquals(Reason.ARCHIVE, FolderInstaller.install(app, repository, multi, null).reason);
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(app, repository, multi, null, choice.getId()).reason);
        Uri copy = archive("copy.zip", "same.jar");
        AppItem pending = index(copy, "copy");
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(app, repository, copy, null).reason);
        archive("copy.zip", "renamed.jar");
        assertEquals(Reason.CONFLICT, FolderInstaller.installSeparately(app, repository, copy, null, pending.getId()).reason);
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(app, repository, copy, null).reason);
        // Install another reviewed item first. It will sort ahead of the original in the DAO.
        assertEquals(Reason.DUPLICATE, FolderInstaller.install(app, repository, earlier, null).reason);
        assertEquals(Status.INSTALLED,
                FolderInstaller.installSeparately(app, repository, earlier, null, lowerId.getId()).status);
        Result approved = FolderInstaller.installSeparately(app, repository, copy, null, pending.getId());
        assertEquals(Status.INSTALLED, approved.status);
        assertEquals(pending.getId(), approved.app.getId());
        assertEquals(pending.getPath(), approved.app.getPath());
        assertEquals(SourceIdentity.key(copy) + "#renamed.jar", approved.app.getSourceKey());
        assertEquals("indexed", repository.get(choice.getId()).getPreparationState());
    }

    private Uri archive(String name, String... entries) throws Exception {
        File archive = new File(root, name);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive.toPath()))) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                if (entry.endsWith(".jar")) Files.copy(jar.toPath(), zip);
                else zip.write(MARKER);
                zip.closeEntry();
            }
        }
        return Uri.fromFile(archive);
    }
}
