// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.FolderBatch.Item;
import ru.playsoftware.j2meloader.applist.FolderBatch.State;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.Config;
import ru.woesss.j2me.installer.FolderInstaller;
import ru.playsoftware.j2meloader.util.FileUtils;

import static org.junit.Assert.*;

/** Exercise folder discovery and conversion against a private Room library and read-only tree. */
public class FolderBatchTest {
    private static final Uri TREE = DocumentsContract.buildTreeDocumentUri("fixture.batch", "root");
    private static final Uri CHILD = DocumentsContract.buildTreeDocumentUri(TREE.getAuthority(), "pack");
    private final List<Uri> opened = new ArrayList<>();
    private boolean parentRevoked;
    private final Map<String, File> documents = new LinkedHashMap<>();
    private File root, unavailable;
    private Application app;
    private AppRepository repository;
    private String previous;
    private Method initDirs;

    @Before public void setUp() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = Files.createTempDirectory(target.getCacheDir().toPath(), "folder-batch-").toFile();
        openLibrary();
        assertTrue(repository.getAll().firstOrError().blockingGet().isEmpty());
    }

    private void openLibrary() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File cache = new File(root, "cache");
        Files.createDirectories(cache.toPath());
        ContentProvider provider = new TreeProvider();
        ProviderInfo info = new ProviderInfo();
        info.authority = TREE.getAuthority();
        provider.attachInfo(target, info);
        ContentResolver resolver = ContentResolver.wrap(provider);
        app = new Application() {
            { attachBaseContext(target); }
            @Override public Context getApplicationContext() { return this; }
            @Override public File getCacheDir() { return cache; }
            @Override public ContentResolver getContentResolver() { return resolver; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return target.getSharedPreferences(root.getName(), MODE_PRIVATE);
            }
            @Override public void startActivity(Intent intent) { fail("Unexpected launch " + intent); }
            @Override public void startActivity(Intent intent, Bundle options) { startActivity(intent); }
        };
        previous = Config.getEmulatorDir();
        initDirs = Config.class.getDeclaredMethod("initDirs", String.class);
        initDirs.setAccessible(true);
        initDirs.invoke(null, root.getAbsolutePath());
        repository = new AppListModel(app).getAppRepository();
    }

    private void closeLibrary() throws Exception {
        Field field = AppRepository.class.getDeclaredField("databaseExecutor");
        field.setAccessible(true);
        ExecutorService worker = (ExecutorService) field.get(repository);
        repository.close();
        assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS));
        repository = null;
        initDirs.invoke(null, previous);
        initDirs = null;
    }

    @After public void tearDown() throws Exception {
        try {
            if (repository != null) closeLibrary();
        } finally {
            if (initDirs != null) initDirs.invoke(null, previous);
            if (root != null) {
                Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
                target.getSharedPreferences(root.getName(), Context.MODE_PRIVATE).edit().clear().commit();
                target.deleteSharedPreferences(root.getName());
                FileUtils.deleteDirectory(root);
            }
        }
    }

    @Test public void stopFinishesCurrentGameAndRetryOnlyInstallsTheRemainder() throws Exception {
        // Provider order and filenames both differ from manifest title order.
        File beta = sample("12", "first.jar", "Beta Sudoku");
        File alpha = sample("34", "second.jar", "Alpha Sudoku");
        Files.write(document("56", "broken.jar").toPath(), new byte[]{1, 2, 3});
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(document("78", "multi.zip").toPath()))) {
            for (File game : Arrays.asList(alpha, beta)) {
                zip.putNextEntry(new ZipEntry(game.getName()));
                Files.copy(game.toPath(), zip);
                zip.closeEntry();
            }
        }

        FolderBatch batch = FolderBatch.scan(app, repository, TREE, "Games", null);
        assertEquals(4, batch.items.size());
        assertEquals(2, batch.count(State.NEW));
        assertEquals(2, batch.list(true).size());
        Item broken = find(batch, "broken.jar");
        Item multi = find(batch, "multi.zip");
        assertEquals(State.REVIEW, broken.state);
        assertEquals(R.string.folders_invalid, broken.reason);
        assertEquals(State.REVIEW, multi.state);
        assertEquals(R.string.folders_ambiguous, multi.reason);
        Item first = find(batch, alpha.getName());
        Item second = find(batch, beta.getName());
        assertEquals(Arrays.asList(first, second), batch.list(false));
        for (Item item : batch.items) checkRow(item, "indexed");
        File icon = new File(first.card.getPathExt(), GameArtwork.USER_ICON);
        Files.createDirectories(icon.getParentFile().toPath());
        byte[] artwork = {5, 8, 13};
        Files.write(icon.toPath(), artwork);

        List<String> started = new ArrayList<>();
        batch.install(app, repository, batch.list(false), () -> !started.isEmpty(), (current, total, title) -> {
            assertEquals(1, current);
            assertEquals(2, total);
            started.add(title);
        });
        assertEquals(Collections.singletonList("Alpha Sudoku"), started);
        assertEquals(State.INSTALLED, first.state);
        checkRow(first, "ready");
        assertEquals(State.NEW, second.state);
        checkRow(second, "indexed");
        assertEquals(Collections.singletonList(second), batch.retry);

        // Revoke read access after discovery. The failed file must remain explicitly retryable.
        unavailable = beta;
        FolderBatch.Progress retryProgress = (current, total, title) -> {
            assertEquals(1, current);
            assertEquals(1, total);
            started.add(title);
        };
        batch.install(app, repository, batch.retry, () -> false, retryProgress);
        assertEquals(State.FAILED, second.state);
        assertEquals(R.string.folders_unreadable_file, second.reason);
        assertEquals(Collections.singletonList(second), batch.retry);
        checkRow(second, "indexed");
        unavailable = null;
        batch.install(app, repository, batch.retry, () -> false, retryProgress);
        assertEquals(Arrays.asList("Alpha Sudoku", "Beta Sudoku", "Beta Sudoku"), started);
        assertEquals(2, batch.count(State.INSTALLED));
        assertTrue(batch.retry.isEmpty());

        FolderBatch again = FolderBatch.scan(app, repository, TREE, "Games", null);
        assertEquals(State.PRESENT, find(again, alpha.getName()).state);
        assertEquals(State.PRESENT, find(again, beta.getName()).state);
        assertEquals(2, again.count(State.REVIEW));
        assertTrue(again.list(false).isEmpty());
        assertEquals(4, repository.getAll().firstOrError().blockingGet().size());
        assertEquals(icon.getPath(), checkRow(first, "ready").getImagePathExt());
        assertArrayEquals(artwork, Files.readAllBytes(icon.toPath()));
        checkRow(second, "ready");
        checkRow(broken, "indexed");
        checkRow(multi, "indexed");
    }

    @Test public void installViaRemainingTreeAfterRestartWithoutRescanning() throws Exception {
        prepareOverlappingTrees();
        closeLibrary();
        reopenChildOnly();
        installSavedCard();
    }

    private void reopenChildOnly() throws Exception {
        documents.clear();
        parentRevoked = true;
        document("12", "one.jar");
        document("34", "two.jar");
        openLibrary();
    }

    private int installedId, pendingId;
    private String installedPath, installedDigest;
    private static final byte[] USER_ART = {5, 8, 13};
    private static final byte[] SAVE = {21, 34, 55};

    private void prepareOverlappingTrees() throws Exception {
        sample("12", "one.jar", "First Sudoku");
        sample("34", "two.jar", "Second Sudoku");
        // Scan the parent last so the card really depends on the grant about to disappear.
        FolderBatch child = FolderBatch.scan(app, repository, CHILD, "Pack", null);
        FolderBatch parent = FolderBatch.scan(app, repository, TREE, "Games", null);
        Item first = find(parent, "one.jar");
        Item second = find(parent, "two.jar");
        parent.install(app, repository, Collections.singletonList(first), () -> false, (i, n, t) -> {});
        assertEquals(State.INSTALLED, first.state);
        AppItem installed = repository.get(first.card.getId());
        assertEquals("ready", installed.getPreparationState());
        installedId = installed.getId();
        installedPath = installed.getPath();
        assertEquals(find(child, "one.jar").card.getPath(), installedPath);
        installedDigest = SourceIdentity.sha256(new File(installed.getPathExt(), Config.MIDLET_DEX_FILE));
        File save = new File(Config.getDataDir() + installedPath, "progress.rms");
        Files.createDirectories(save.getParentFile().toPath());
        Files.write(save.toPath(), SAVE);
        Files.write(new File(installed.getPathExt(), GameArtwork.USER_ICON).toPath(), USER_ART);
        installed.setImagePathExt(GameArtwork.USER_ICON);
        assertTrue(repository.updateArtwork(installed));

        pendingId = second.card.getId();
        assertEquals(find(child, "two.jar").card.getId(), pendingId);
        assertEquals("indexed", repository.get(pendingId).getPreparationState());
        assertEquals(DocumentsContract.buildDocumentUriUsingTree(TREE, "34").toString(),
                repository.get(pendingId).getSourceUri());
        assertEquals(2, repository.getAll().firstOrError().blockingGet().size());
        assertTrue(repository.folders().remove(TREE.toString(), 0, Collections.emptySet()));
    }

    private void installSavedCard() throws Exception {
        assertEquals(Collections.singleton(CHILD.toString()), repository.folders().folders());
        AppItem pending = repository.get(pendingId);
        assertEquals("indexed", pending.getPreparationState());
        Uri source = Uri.parse(pending.getSourceUri());
        assertEquals(DocumentsContract.buildDocumentUriUsingTree(CHILD, "34"), source);
        assertEquals(SourceIdentity.key(source), pending.getSourceKey());

        // No new scan or import. Use the persisted URI exactly as the library card would.
        opened.clear();
        FolderInstaller.Result result = FolderInstaller.install(app, repository, source, null);
        assertEquals(FolderInstaller.Status.INSTALLED, result.status);
        assertTrue(opened.contains(source));
        AppItem second = repository.get(pendingId);
        assertEquals(pending.getPath(), second.getPath());
        assertEquals("ready", second.getPreparationState());
        assertTrue(new File(second.getPathExt(), Config.MIDLET_DEX_FILE).length() > 0);
        assertEquals(0, second.getPlayCount());
        assertEquals(0L, second.getLastPlayedAt());

        AppItem first = repository.get(installedId);
        assertEquals("ready", first.getPreparationState());
        assertEquals(installedPath, first.getPath());
        assertEquals(installedDigest, SourceIdentity.sha256(new File(first.getPathExt(), Config.MIDLET_DEX_FILE)));
        File icon = new File(first.getPathExt(), GameArtwork.USER_ICON);
        assertEquals(icon.getPath(), first.getImagePathExt());
        assertArrayEquals(USER_ART, Files.readAllBytes(icon.toPath()));
        assertArrayEquals(SAVE, Files.readAllBytes(new File(Config.getDataDir() + installedPath, "progress.rms").toPath()));
        assertEquals(0, first.getPlayCount());
        assertEquals(0L, first.getLastPlayedAt());
        assertEquals(2, repository.getAll().firstOrError().blockingGet().size());
    }

    private static Item find(FolderBatch batch, String name) {
        for (Item item : batch.items) if (name.equals(item.source.displayName)) return item;
        throw new AssertionError("Missing document " + name);
    }

    private AppItem checkRow(Item original, String state) {
        AppItem row = repository.get(original.card.getId());
        assertNotNull(original.source.displayName, row);
        assertEquals(original.card.getSourceKey(), row.getSourceKey());
        assertEquals(original.card.getPath(), row.getPath());
        assertEquals(state, row.getPreparationState());
        assertEquals(0, row.getPlayCount());
        assertEquals(0L, row.getLastPlayedAt());
        File dex = new File(row.getPathExt(), Config.MIDLET_DEX_FILE);
        assertEquals("ready".equals(state), dex.length() > 0);
        return row;
    }

    private File document(String id, String name) {
        File file = new File(root, name);
        documents.put(id, file);
        return file;
    }

    // John Woodell's MIT sample from test-games/sudoku-j2me. Keep the original classes and resources.
    private File sample(String id, String name, String title) throws IOException {
        File file = document(id, name);
        try (JarInputStream in = new JarInputStream(InstrumentationRegistry.getInstrumentation()
                .getContext().getAssets().open("SudokuJ2ME-0.1.jar"))) {
            Manifest manifest = in.getManifest();
            assertNotNull(manifest);
            manifest.getMainAttributes().putValue("MIDlet-Name", title);
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(file.toPath()), manifest)) {
                byte[] buffer = new byte[8192];
                JarEntry entry;
                while ((entry = in.getNextJarEntry()) != null) {
                    out.putNextEntry(new JarEntry(entry.getName()));
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.closeEntry();
                }
            }
        }
        return file;
    }

    private final class TreeProvider extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return "application/octet-stream"; }
        @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
            MatrixCursor cursor = new MatrixCursor(columns);
            if (parentRevoked) assertEquals("pack", DocumentsContract.getTreeDocumentId(uri));
            if (DocumentsContract.buildChildDocumentsUriUsingTree(TREE, "root").equals(uri)
                    || DocumentsContract.buildChildDocumentsUriUsingTree(CHILD, "pack").equals(uri)) {
                for (Map.Entry<String, File> entry : documents.entrySet()) {
                    cursor.addRow(new Object[]{entry.getKey(), entry.getValue().getName(), getType(uri)});
                }
            } else {
                cursor.addRow(new Object[]{file(uri).getName()});
            }
            return cursor;
        }
        private File file(Uri uri) {
            File file = documents.get(DocumentsContract.getDocumentId(uri));
            assertNotNull(uri.toString(), file);
            return file;
        }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            assertEquals("r", mode);
            if (parentRevoked) assertEquals("pack", DocumentsContract.getTreeDocumentId(uri));
            opened.add(uri);
            File source = file(uri);
            if (source.equals(unavailable)) throw new FileNotFoundException(uri.toString());
            return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        @Override public Uri insert(Uri uri, ContentValues values) { throw new AssertionError(); }
        @Override public int update(Uri uri, ContentValues values, String s, String[] a) { throw new AssertionError(); }
        @Override public int delete(Uri uri, String s, String[] a) { throw new AssertionError(); }
    }
}
