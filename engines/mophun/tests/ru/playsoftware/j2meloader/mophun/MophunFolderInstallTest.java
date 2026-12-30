// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.mophun;

import android.content.Context;
import android.net.Uri;
import androidx.core.content.FileProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;
import ru.playsoftware.j2meloader.appsdb.AppItemDao;
import ru.playsoftware.j2meloader.appsdb.SourceAlias;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.util.FileUtils;
import static org.junit.Assert.*;

public class MophunFolderInstallTest {
    private static final String ENTRY = "nested/Other_Game_[T230].MPN";
    private Context context;
    private File root, source;
    private Uri document;
    private byte[] header;
    private AppDatabase db;
    private AppItemDao dao;
    private AppItem indexed;

    @Before public void setup() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = Files.createTempDirectory(context.getCacheDir().toPath(), "folder-mpn-").toFile();
        db = AppDatabase.open(context, root.getPath());
        dao = db.appItemDao();
        source = new File(root, "Sample_Game_[T310].MPN");
        // Generated empty VMGP header for import only. No game code.
        header = new byte[40];
        header[0] = 'V'; header[1] = 'M'; header[2] = 'G'; header[3] = 'P';
        Files.write(source.toPath(), header);
        indexed = new AppItem("pending_sample", "My title", "", "");
        indexed.setPreparationState("indexed");
        indexed.setSourceKey(SourceIdentity.key(Uri.fromFile(source)));
        indexed.setSourceUri(Uri.fromFile(source).toString());
        indexed.setFavorite(true);
        indexed.setId((int) dao.insertImported(indexed));
    }

    @After public void cleanup() {
        db.close();
        FileUtils.deleteDirectory(root);
    }

    private AppItem install() throws Exception {
        if (document == null)
            return MophunStore.installFolderGame(context, root, Uri.fromFile(source), source.getName());
        return MophunStore.installFolderGame(context, root, document, source.getName(), ENTRY);
    }

    private void archive(String name) throws IOException {
        source = new File(root, name);
        writeArchive(ENTRY);
        document = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", source);
        indexed.setSourceKey(SourceIdentity.key(document));
        indexed.setSourceUri(document.toString());
        dao.update(indexed);
    }

    private void writeArchive(String... names) throws IOException {
        if (source.getName().endsWith(".7z")) {
            try (SevenZOutputFile out = new SevenZOutputFile(source)) {
                out.setContentCompression(SevenZMethod.COPY);
                for (String name : names) {
                    SevenZArchiveEntry entry = new SevenZArchiveEntry();
                    entry.setName(name);
                    out.putArchiveEntry(entry);
                    out.write(header);
                    out.closeArchiveEntry();
                }
            }
        } else {
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(source.toPath()))) {
                for (String name : names) {
                    out.putNextEntry(new ZipEntry(name));
                    out.write(header);
                    out.closeEntry();
                }
            }
        }
    }

    private void requireReview(String name, String entry) throws Exception {
        try {
            MophunStore.installFolderGame(context, root, document, name, entry);
            fail("Archive needs review");
        } catch (AdditionalGames.FolderReviewException expected) { }
    }

    @Test public void promotionAndRetryKeepIdentityArtworkAndHistory() throws Exception {
        verifyPromotionAndRetry();
    }

    @Test public void zipKeepsOuterIdentityAndInnerModelAcrossRetries() throws Exception {
        archive("Bundle_[T310].ZIP");
        verifyPromotionAndRetry();
    }

    @Test public void sevenZKeepsOuterIdentityAndInnerModelAcrossRetries() throws Exception {
        archive("Bundle_[T310].7z");
        verifyPromotionAndRetry();
    }

    private void verifyPromotionAndRetry() throws Exception {
        byte[] original = Files.readAllBytes(source.toPath());
        File preview = new File(root, "converted/" + indexed.getPath());
        assertTrue(preview.mkdirs());
        Files.write(new File(preview, "user-icon.png").toPath(), new byte[]{1});
        Files.write(new File(preview, "user-cover.png").toPath(), new byte[]{2});
        indexed.setImagePathExt("user-icon.png");
        indexed.setCoverPathExt("user-cover.png");
        dao.update(indexed);
        AppItem first = install();
        assertEquals(indexed.getId(), first.getId());
        assertTrue(first.isFavorite());
        assertEquals("My title", first.getTitle());
        assertEquals("ready", first.getPreparationState());
        assertEquals(0, first.getPlayCount());
        assertEquals(0L, first.getLastPlayedAt());
        File dir = MophunStore.directory(root, first.getPath());
        assertEquals(document == null ? 0 : 5, MophunStore.metadata(dir).getInt("model"));
        if (document != null) {
            assertEquals(document.toString(), first.getSourceUri());
            assertEquals(document.toString(), MophunStore.metadata(dir).getString("sourceUri"));
            assertEquals(ENTRY, MophunStore.metadata(dir).getString("archiveEntry"));
            assertEquals("Other_Game_[T230].MPN", MophunStore.metadata(dir).getString("originalName"));
            assertArrayEquals(header, Files.readAllBytes(new File(dir, MophunStore.EXECUTABLE).toPath()));
            String key = indexed.getSourceKey();
            assertEquals(first.getId(), dao.getSourceAlias(key, first.getSourceKey()).getId());
            assertEquals(first.getId(), dao.getSourceAlias(key + "#" + ENTRY, first.getSourceKey()).getId());
        }
        assertEquals(first.getPath() + "/user-icon.png", first.getImagePath());
        assertEquals(first.getPath() + "/user-cover.png", first.getCoverPath());
        File save = new File(root, "data/" + first.getPath() + "/progress");
        assertTrue(save.getParentFile().mkdirs());
        Files.write(save.toPath(), new byte[]{3});
        first.setTitle("Edited after install");
        first.setPlayCount(5);
        first.setLastPlayedAt(42);
        dao.update(first);
        AppItem retry = install();
        assertEquals(first.getId(), retry.getId());
        AppItem stored = dao.get(first.getId());
        assertEquals("Edited after install", stored.getTitle());
        assertEquals(5, stored.getPlayCount());
        assertEquals(42L, stored.getLastPlayedAt());
        assertEquals(first.getPath() + "/user-icon.png", stored.getImagePath());
        assertEquals(first.getPath() + "/user-cover.png", stored.getCoverPath());
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(new File(dir, "user-icon.png").toPath()));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(new File(dir, "user-cover.png").toPath()));
        assertArrayEquals(new byte[]{3}, Files.readAllBytes(save.toPath()));
        assertArrayEquals(original, Files.readAllBytes(source.toPath()));
    }

    @Test public void changedSourceCannotReplaceAliasOrInstalledBytes() throws Exception {
        AppItem first = install();
        byte[] original = Files.readAllBytes(source.toPath());
        byte[] changed = original.clone();
        changed[4] = 1;
        Files.write(source.toPath(), changed);
        try {
            install();
            fail("Changed source needs review");
        } catch (AdditionalGames.FolderReviewException expected) { }
        assertEquals(first.getId(), dao.getSourceAlias(indexed.getSourceKey(), first.getSourceKey()).getId());
        assertNull(dao.getByPath("mophun-" + SourceIdentity.sha256(source)));
        File dir = MophunStore.directory(root, first.getPath());
        assertArrayEquals(original, Files.readAllBytes(new File(dir, MophunStore.EXECUTABLE).toPath()));
        assertArrayEquals(changed, Files.readAllBytes(source.toPath()));
    }

    @Test public void invalidGameLeavesIndexedCardForRetry() throws Exception {
        Files.write(source.toPath(), new byte[40]);
        try {
            install();
            fail("Invalid header accepted");
        } catch (IOException expected) { }
        assertEquals("indexed", dao.get(indexed.getId()).getPreparationState());
        assertFalse(new File(root, "converted").exists());
    }

    @Test public void archivesRequireContentBeforeOpeningTheSource() throws Exception {
        for (String name : new String[]{"games.zip", "games.7z"}) {
            try {
                AdditionalGames.installFolderGame(context, Uri.fromFile(new File(root, name)), name, "one.mpn");
                fail("Untrusted archive URI accepted");
            } catch (AdditionalGames.FolderReviewException expected) { }
        }
    }

    @Test public void changedOrAmbiguousSelectionLeavesCardForRetry() throws Exception {
        archive("Bundle.zip");
        requireReview("Renamed.zip", ENTRY);
        requireReview(source.getName(), "nested/Other_Game_[T230].mpn");
        requireReview(source.getName(), "game.jar");
        writeArchive("other.mpn");
        requireReview(source.getName(), ENTRY);
        for (String second : new String[]{"second.mpn", "second.jar", "second.kjx"}) {
            writeArchive(ENTRY, second);
            requireReview(source.getName(), ENTRY);
        }
        assertEquals("indexed", dao.get(indexed.getId()).getPreparationState());
        assertFalse(new File(root, "converted").exists());
        writeArchive(ENTRY);
        assertEquals(indexed.getId(), install().getId());
    }

    @Test public void invalidArchiveAndMissingDocumentLeaveNoInstallation() throws Exception {
        archive("Bundle.7z");
        writeArchive(ENTRY, "other.mpn");
        requireReview(source.getName(), ENTRY);
        byte[] seven = Files.readAllBytes(source.toPath());
        archive("Bundle.zip");
        Files.write(source.toPath(), seven);
        requireReview(source.getName(), ENTRY);
        writeArchive(ENTRY, "../file.txt");
        try { install(); fail("Unsafe path accepted"); } catch (IOException expected) { }
        header[0] = 0;
        writeArchive(ENTRY);
        try { install(); fail("Invalid executable accepted"); } catch (IOException expected) { }
        Files.delete(source.toPath());
        try { install(); fail("Missing archive accepted"); } catch (IOException expected) { }
        assertEquals("indexed", dao.get(indexed.getId()).getPreparationState());
        assertFalse(new File(root, "converted").exists());
    }

    @Test public void changedArchiveBytesCannotReplaceEitherAlias() throws Exception {
        archive("Bundle.zip");
        AppItem first = install();
        byte[] original = header.clone();
        header[4] = 1;
        writeArchive(ENTRY);
        requireReview(source.getName(), ENTRY);
        String key = indexed.getSourceKey();
        assertEquals(first.getId(), dao.getSourceAlias(key, first.getSourceKey()).getId());
        assertEquals(first.getId(), dao.getSourceAlias(key + "#" + ENTRY, first.getSourceKey()).getId());
        File dir = MophunStore.directory(root, first.getPath());
        assertArrayEquals(original, Files.readAllBytes(new File(dir, MophunStore.EXECUTABLE).toPath()));
    }

    @Test public void conflictingEntryAliasAndMissingIndexRequireReview() throws Exception {
        archive("Bundle.zip");
        AppItem other = new AppItem("other", "Existing", "", "");
        other.setId((int) dao.insertImported(other));
        String selected = indexed.getSourceKey() + "#" + ENTRY;
        dao.rememberSourceAlias(new SourceAlias(selected, "previous", other.getId()));
        requireReview(source.getName(), ENTRY);
        assertEquals(other.getId(), dao.getSourceAlias(selected, "previous").getId());
        assertEquals("indexed", dao.get(indexed.getId()).getPreparationState());
        dao.delete(other);
        dao.delete(indexed);
        requireReview(source.getName(), ENTRY);
        assertFalse(new File(root, "converted").exists());
    }
}
