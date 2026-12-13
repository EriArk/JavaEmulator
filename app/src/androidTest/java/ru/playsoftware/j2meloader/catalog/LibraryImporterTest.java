package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.ContextWrapper;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;

import androidx.documentfile.provider.DocumentFile;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipFile;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LibraryImporterTest {
	private Context context;
	private File source, destination;
	private AppDatabase db;
	private LibraryImporter importer;
	private LibraryImporter.Catalog catalog;
	private final AtomicBoolean cancel = new AtomicBoolean();

	@Before public void setup() throws Exception {
		context = InstrumentationRegistry.getInstrumentation().getTargetContext();
		source = Files.createTempDirectory(context.getCacheDir().toPath(), "source-").toFile();
		destination = Files.createTempDirectory(context.getCacheDir().toPath(), "destination-").toFile();
		db = AppDatabase.open(context, destination.getPath());
		catalog = new LibraryImporter.Catalog() {
			public AppItem bySource(String key) { return db.appItemDao().getBySourceKey(key); }
			public AppItem byPath(String path) { return db.appItemDao().getByPath(path); }
			public AppItem byTitle(String title, String vendor) { return db.appItemDao().get(title, vendor); }
			public void insert(AppItem item) { db.appItemDao().insertImported(item); }
		};
		importer = new LibraryImporter(context, destination, catalog, cancel);
		File app = new File(source, "converted/old-folder"); assertTrue(app.mkdirs());
		try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("SudokuJ2ME-0.1.jar")) {
			Files.copy(in, new File(app, "res.jar").toPath());
		}
		try (ZipFile jar = new ZipFile(new File(app, "res.jar"));
			 InputStream in = jar.getInputStream(jar.getEntry("META-INF/MANIFEST.MF"))) {
			Files.copy(in, new File(app, "converted.dex.conf").toPath());
		}
		// Deliberately invalid old DEX: importing must recompile res.jar instead of copying it.
		write(source, "converted/old-folder/converted.dex", "not executable");
		write(source, "data/old-folder/sudoku.rms", "saved progress");
		write(source, "data/old-folder/private/file.txt", "private data");
		write(source, "configs/old-folder/config.json", "{\"Version\":3,\"ScreenWidth\":176,\"ScreenHeight\":220,"
				+ "\"ScreenScaleRatio\":100,\"KeyMappings\":{\"96\":53},\"ShowKeyboard\":true,"
				+ "\"SystemProperties\":\"microedition.platform: Nokia\\nfileconn.dir.photos: file:///old/path\\n\"}");
	}

	@After public void close() { if (db != null) db.close(); }

	private static void write(File root, String path, String value) throws Exception {
		File file = new File(root, path); file.getParentFile().mkdirs();
		Files.write(file.toPath(), value.getBytes(StandardCharsets.UTF_8));
	}
	private LibraryImporter.Entry entry() throws Exception {
		return importer.scan(DocumentFile.fromFile(source)).entries.get(0);
	}

    @Test public void loader191ZipRecompilesGameAndKeepsNewerSavesOnRepeat() throws Exception {
        write(source, "backup.json", "{\"format\":\"j2me-loader-backup\",\"version\":1}");
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(bytes)) {
            for (String path : new String[]{"backup.json", "converted/old-folder/res.jar",
                    "converted/old-folder/converted.dex", "converted/old-folder/converted.dex.conf",
                    "configs/old-folder/config.json", "data/old-folder/sudoku.rms"}) {
                out.putNextEntry(new java.util.zip.ZipEntry(path));
                Files.copy(new File(source, path).toPath(), out);
                out.closeEntry();
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            File stage = new LibraryArchive(cancel).unpack(new java.io.ByteArrayInputStream(bytes.toByteArray()), context.getCacheDir());
            try {
                assertFalse(new File(stage, "converted/old-folder/converted.dex").exists());
                LibraryImporter.Entry game = importer.scanBackup(stage).entries.get(0);
                if (pass == 0) {
                    assertTrue(game.selected);
                    importer.importEntry(game);
                    String id = catalog.bySource(game.sourceKey).getPath();
                    assertEquals(176, ProfilesManager.loadConfig(new File(destination, "configs/" + id)).screenWidth);
                    assertEquals("saved progress", new String(Files.readAllBytes(new File(destination, "data/" + id + "/sudoku.rms").toPath()), StandardCharsets.UTF_8));
                    write(destination, "data/" + id + "/sudoku.rms", "newer");
                } else {
                    assertFalse(game.selected);
                    assertNotNull(game.problem);
                    String id = catalog.bySource(game.sourceKey).getPath();
                    assertEquals("newer", new String(Files.readAllBytes(new File(destination, "data/" + id + "/sudoku.rms").toPath()), StandardCharsets.UTF_8));
                }
            } finally { LibraryArchive.remove(stage); }
        }
    }

	@Test public void restrictedProviderResumesWithExplicitGrantsAndKeepsSourceIdentity() throws Exception {
		File second = new File(source, "converted/second-folder"); assertTrue(second.mkdirs());
		for (String name : new String[]{"res.jar", "converted.dex.conf"})
			Files.copy(new File(source, "converted/old-folder/" + name).toPath(), new File(second, name).toPath());
		Context wrapped = restrictedProvider(false);
		LibraryImporter reader = new LibraryImporter(wrapped, destination, catalog, cancel);
		DocumentFile root = DocumentFile.fromTreeUri(wrapped, DocumentsContract.buildTreeDocumentUri("fixture.library", "root"));
		String originalSave = SourceIdentity.sha256(new File(source, "data/old-folder/sudoku.rms"));
		LibraryImporter.Preview preview = null;
		int prompts = 0;
		for (; prompts < 12; prompts++) {
			try { preview = reader.scan(root); break; }
			catch (LibraryImporter.FolderAccessRequired request) {
				reader.allowFolder(request, DocumentsContract.buildTreeDocumentUri(request.folder.getAuthority(),
						DocumentsContract.getDocumentId(request.folder)));
			}
		}
		assertNotNull("Folder recovery must terminate", preview);
		assertTrue(prompts > 0);
		assertEquals(2, preview.entries.size());
		for (LibraryImporter.Entry found : preview.entries)
			assertTrue("Grant order must not change source identity", found.sourceKey.startsWith("j2me-library:" + root.getUri()));
		LibraryImporter.Entry entry = preview.entries.stream().filter(found -> found.hasSaves).findFirst().get();
		assertNull(entry.problem); assertTrue(entry.hasSaves);
		assertEquals("j2me-library:" + DocumentsContract.buildDocumentUriUsingTree(root.getUri(), "root/converted/old-folder"), entry.sourceKey);
		assertTrue(reader.importEntry(entry).startsWith("Imported"));
		AppItem item = catalog.bySource(entry.sourceKey); assertNotNull(item);
		assertEquals(originalSave, SourceIdentity.sha256(new File(destination, "data/" + item.getPath() + "/sudoku.rms")));
		assertEquals(originalSave, SourceIdentity.sha256(new File(source, "data/old-folder/sudoku.rms")));
		assertTrue(new File(destination, "data/" + item.getPath() + "/private/file.txt").isFile());
		assertNotNull(reader.scan(root).entries.stream().filter(found -> found.hasSaves).findFirst().get().problem);
	}

	@Test public void folderRecoveryRejectsWrongFolderAndAuthority() throws Exception {
		Uri folder = DocumentsContract.buildDocumentUriUsingTree(
				DocumentsContract.buildTreeDocumentUri("fixture.library", "root"), "root/data/game");
		LibraryImporter.FolderAccessRequired request = new LibraryImporter.FolderAccessRequired(folder, "game");
		for (Uri wrong : new Uri[]{DocumentsContract.buildTreeDocumentUri("fixture.library", "root/data/other"),
				DocumentsContract.buildTreeDocumentUri("other.provider", "root/data/game"), Uri.fromFile(source)}) {
			try { importer.allowFolder(request, wrong); fail("Unexpected folder accepted"); }
			catch (java.io.IOException expected) { assertTrue(expected.getMessage().contains("different folder")); }
		}
		importer.allowFolder(request, DocumentsContract.buildTreeDocumentUri("fixture.library", "root/data/game"));
	}

	@Test public void providerFailureIsNotReportedAsPermissionFailure() throws Exception {
		Context wrapped = restrictedProvider(true);
		LibraryImporter reader = new LibraryImporter(wrapped, destination, catalog, cancel);
		try {
			reader.scan(DocumentFile.fromTreeUri(wrapped, DocumentsContract.buildTreeDocumentUri("fixture.library", "root")));
			fail("Provider failure must not produce a successful empty library");
		} catch (java.io.IOException expected) {
			assertFalse(expected instanceof LibraryImporter.FolderAccessRequired);
			assertFalse(expected.getMessage().contains("blocks nested"));
		}
	}

	private Context restrictedProvider(boolean broken) {
		ContentProvider provider = new ContentProvider() {
			private File file(Uri uri) {
				String id = DocumentsContract.getDocumentId(uri), tree = DocumentsContract.getTreeDocumentId(uri);
				String parent = id.contains("/") ? id.substring(0, id.lastIndexOf('/')) : "";
				if (!id.equals(tree) && !parent.equals(tree)) throw new SecurityException("Direct children only");
				return id.equals("root") ? source : new File(source, id.substring(5));
			}
			@Override public boolean onCreate() { return true; }
			@Override public String getType(Uri uri) { return file(uri).isDirectory() ? DocumentsContract.Document.MIME_TYPE_DIR : "application/octet-stream"; }
			@Override public Cursor query(Uri uri, String[] projection, String s, String[] a, String order) {
				File directory = file(uri);
				boolean listing = uri.getLastPathSegment().equals("children");
				if (broken && listing) throw new IllegalStateException("Provider offline");
				if (projection == null) projection = new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID};
				MatrixCursor cursor = new MatrixCursor(projection);
				File[] entries = listing ? directory.listFiles() : new File[]{directory};
				if (entries == null) return cursor;
				for (File entry : entries) {
					MatrixCursor.RowBuilder row = cursor.newRow();
					String path = source.toPath().relativize(entry.toPath()).toString().replace('\\', '/');
					for (String column : projection) {
						Object value = null;
						if (column.equals(DocumentsContract.Document.COLUMN_DOCUMENT_ID)) value = path.isEmpty() ? "root" : "root/" + path;
						else if (column.equals(DocumentsContract.Document.COLUMN_DISPLAY_NAME)) value = entry.getName();
						else if (column.equals(DocumentsContract.Document.COLUMN_MIME_TYPE)) value = entry.isDirectory() ? DocumentsContract.Document.MIME_TYPE_DIR : "application/octet-stream";
						else if (column.equals(DocumentsContract.Document.COLUMN_FLAGS)) value = 0;
						else if (column.equals(DocumentsContract.Document.COLUMN_SIZE)) value = entry.length();
						row.add(value);
					}
				}
				return cursor;
			}
			@Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
				assertEquals("r", mode); return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
			}
			@Override public Uri insert(Uri uri, ContentValues v) { throw new AssertionError("Source write"); }
			@Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new AssertionError("Source write"); }
			@Override public int delete(Uri uri, String s, String[] a) { throw new AssertionError("Source write"); }
		};
		android.content.pm.ProviderInfo info = new android.content.pm.ProviderInfo(); info.authority = "fixture.library";
		provider.attachInfo(context, info);
		return new ContextWrapper(context) {
			@Override public Context getApplicationContext() { return this; }
			@Override public ContentResolver getContentResolver() { return ContentResolver.wrap(provider); }
			@Override public int checkCallingOrSelfUriPermission(Uri uri, int flags) { return android.content.pm.PackageManager.PERMISSION_GRANTED; }
		};
	}

	@Test public void mophunBackupRestoresIndependentArtworkAndGameData() throws Exception {
		org.junit.Assume.assumeTrue(AdditionalGames.get(context) != null);
		File payload = new File(source, "sample.mpn");
		Files.write(payload.toPath(), new byte[]{12, 3, 4, 5});
		String hash = SourceIdentity.sha256(payload);
		String id = "mophun-" + hash;
		File dir = new File(source, "converted/" + id);
		assertTrue(dir.mkdirs());
		Files.copy(payload.toPath(), new File(dir,"game.mpn").toPath());
		write(dir, AdditionalGames.MANIFEST, new org.json.JSONObject().put("engine","mophun")
				.put("version",1).put("sha256",hash).put("title","Artwork fixture").toString());
		write(dir,"user-icon.png","chosen icon");
		write(dir,"user-cover.png","chosen cover");
		write(source,"data/"+id+"/progress.sav","stage 3");
		AppItem original = AdditionalGames.get(context).readInstalled(dir);
		LibraryArchive archive = new LibraryArchive(cancel);
		java.io.ByteArrayOutputStream backup = new java.io.ByteArrayOutputStream();
		assertEquals(1, archive.write(source, java.util.Collections.singletonList(original), backup));
		File stage = archive.unpack(new java.io.ByteArrayInputStream(backup.toByteArray()), context.getCacheDir());
		try {
			LibraryImporter.Entry entry = importer.scanBackup(stage).entries.get(0);
			assertNull(entry.problem);
			String vendor = entry.vendor, version = entry.version;
			entry.vendor = "Unknown";
			entry.version = " ";
			assertEquals("Mophun\n" + context.getString(ru.playsoftware.j2meloader.R.string.transfer_saves_included),
					entry.previewMetadata(context));
			entry.vendor = vendor;
			entry.version = version;
			importer.importEntry(entry);
			AppItem restored = catalog.byPath(id);
			assertEquals(id + "/user-icon.png", restored.getImagePath());
			assertEquals(id + "/user-cover.png", restored.getCoverPath());
			for (String name : new String[]{"user-icon.png","user-cover.png","game.mpn"}) {
				assertArrayEquals(Files.readAllBytes(new File(dir,name).toPath()),
						Files.readAllBytes(new File(destination,"converted/"+id+"/"+name).toPath()));
			}
			assertArrayEquals(Files.readAllBytes(new File(source,"data/"+id+"/progress.sav").toPath()),
					Files.readAllBytes(new File(destination,"data/"+id+"/progress.sav").toPath()));
		} finally { ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(stage); }
	}

    @Test public void managedBackupRestoresEmptyOverrideAlongsideAutomaticTags() throws Exception {
        String id = SourceIdentity.sha256(new File(source, "data/old-folder/sudoku.rms"));
        String card = "spmp8000/packages/" + id + "/";
        write(source,card+"card.properties","title=Fixture\n");
        write(source,card+"content/game.bin","fixture");
        String manual = "manual/external/spmp8000/"+id, automatic = "auto/external/spmp8000/"+id;
        android.content.SharedPreferences prefs = context.getSharedPreferences("game-genres",0);
        assertFalse(prefs.contains(manual) || prefs.contains(automatic));
        File stage = null;
        try {
            prefs.edit().putString(manual,"[]").putString(automatic,"[\"snake\"]").commit();
            LibraryArchive archive = new LibraryArchive(cancel,context);
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            assertEquals(1,archive.write(source,java.util.Collections.emptyList(),output));
            prefs.edit().remove(manual).remove(automatic).commit();
            stage = archive.unpack(new java.io.ByteArrayInputStream(output.toByteArray()),context.getCacheDir());
            LibraryImporter.Entry entry = importer.scanBackup(stage).entries.get(0);
            assertNull(entry.problem);
            importer.importEntry(entry);
            assertEquals("[]",prefs.getString(manual,null));
            assertEquals("[\"snake\"]",prefs.getString(automatic,null));
        } finally {
            prefs.edit().remove(manual).remove(automatic).commit();
            if (stage != null) ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(stage);
        }
    }

	@Test public void managedBackupRestoresCoverAndIconAlongsideGeneratedArt() throws Exception {
		String id = String.format(java.util.Locale.ROOT,"%064x",17);
		String card = "spmp8000/packages/" + id + "/";
		write(source,card+"card.properties","title=Fixture\n");
		for (String name : new String[]{"user-icon.png","user-cover.png","preview.png","content/game.bin"})
			write(source,card+name,name);
		LibraryArchive archive = new LibraryArchive(cancel);
		java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
		assertEquals(1,archive.write(source,java.util.Collections.emptyList(),output));
		File unpacked = archive.unpack(new java.io.ByteArrayInputStream(output.toByteArray()),context.getCacheDir());
		try {
			LibraryImporter.Entry entry = importer.scanBackup(unpacked).entries.get(0);
			assertNull(entry.problem);
			importer.importEntry(entry);
			for (String name : new String[]{"user-icon.png","user-cover.png","preview.png","content/game.bin"})
				assertArrayEquals(Files.readAllBytes(new File(source,card+name).toPath()),
						Files.readAllBytes(new File(destination,card+name).toPath()));
		} finally { ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(unpacked); }
	}

	@Test public void customArtworkSurvivesBackupAndImport() throws Exception {
		File game = new File(source, "converted/old-folder");
		for (String name : new String[]{"user-icon.png", "user-cover.png", "artwork-v1"})
			Files.write(new File(game, name).toPath(), new byte[]{1, 2, 3});
		AppItem sourceItem = new AppItem("old-folder", "Test", "Vendor", "1");
		java.io.ByteArrayOutputStream backup = new java.io.ByteArrayOutputStream();
		LibraryArchive archive = new LibraryArchive(cancel);
		assertEquals(1, archive.write(source, java.util.Collections.singletonList(sourceItem), backup));
		File unpacked = archive.unpack(new java.io.ByteArrayInputStream(backup.toByteArray()), context.getCacheDir());
		for (String name : new String[]{"user-icon.png", "user-cover.png", "artwork-v1"})
			assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(new File(unpacked, "converted/old-folder/" + name).toPath()));
		LibraryImporter.Entry entry = importer.scan(DocumentFile.fromFile(unpacked)).entries.get(0);
		assertTrue(importer.importEntry(entry).startsWith("Imported"));
		AppItem item = catalog.bySource(entry.sourceKey);
		assertTrue(item.getImagePath().endsWith("/user-icon.png"));
		assertTrue(item.getCoverPath().endsWith("/user-cover.png"));
		assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(new File(destination,
				"converted/" + item.getPath() + "/user-cover.png").toPath()));
	}

	@Test public void copiesSavesAndSettingsAndRecompilesWithoutSourceWrites() throws Exception {
		LibraryImporter.Entry entry = entry();
		String original = SourceIdentity.sha256(new File(source, "configs/old-folder/config.json"));
		assertTrue(entry.selected);
		assertTrue(importer.importEntry(entry).startsWith("Imported"));
		AppItem item = catalog.bySource(entry.sourceKey); assertNotNull(item);
		String id = item.getPath();
		assertEquals("saved progress", new String(Files.readAllBytes(new File(destination, "data/" + id + "/sudoku.rms").toPath()), StandardCharsets.UTF_8));
		assertTrue(new File(destination, "data/" + id + "/private/file.txt").isFile());
		byte[] dex = Files.readAllBytes(new File(destination, "converted/" + id + "/converted.dex").toPath());
		assertEquals("dex\n", new String(dex, 0, 4, StandardCharsets.US_ASCII));
		ProfileModel profile = ProfilesManager.loadConfig(new File(destination, "configs/" + id));
		assertNotNull(profile); assertEquals(176, profile.screenWidth); assertEquals(220, profile.screenHeight);
		assertEquals(53, profile.getActiveKeyMappings().get(96));
		assertFalse(profile.systemProperties.contains("/old/path"));
		assertTrue(profile.systemProperties.contains("Nokia"));
		assertEquals(!BuildConfig.HANDHELD_MODE, profile.showKeyboard);
		assertEquals(original, SourceIdentity.sha256(new File(source, "configs/old-folder/config.json")));
		assertEquals("not executable", new String(Files.readAllBytes(new File(source, "converted/old-folder/converted.dex").toPath()), StandardCharsets.UTF_8));
		assertNotNull(entry().problem);
	}

	@Test public void sameTitleIsSeparateCopyAndExistingProgressIsPreserved() throws Exception {
		LibraryImporter.Entry entry = entry();
		AppItem existing = new AppItem("existing", entry.title, entry.vendor, "another version");
		existing.setFavorite(true); existing.setPlayCount(9); catalog.insert(existing);
		write(destination, "data/existing/save", "keep me");
		entry = entry(); assertTrue(entry.duplicateTitle); assertFalse(entry.selected);
		importer.importEntry(entry);
		assertNotEquals("existing", catalog.bySource(entry.sourceKey).getPath());
		assertTrue(catalog.byPath("existing").isFavorite());
		assertEquals(9, catalog.byPath("existing").getPlayCount());
		assertEquals("keep me", new String(Files.readAllBytes(new File(destination, "data/existing/save").toPath()), StandardCharsets.UTF_8));
	}

	@Test public void cancellationAndCorruptInputDoNotPublish() throws Exception {
		LibraryImporter.Entry entry = entry();
		cancel.set(true);
		try { importer.importEntry(entry); fail(); } catch (CancellationException expected) { }
		cancel.set(false);
		write(source, "converted/old-folder/res.jar", "broken");
		try { importer.importEntry(entry); fail(); } catch (java.io.IOException expected) { }
		assertNull(catalog.bySource(entry.sourceKey));
		assertFalse(new File(destination, "converted").exists());
	}

	private LibraryImporter.Preview twoGames() throws Exception {
		File second = new File(source, "converted/second-folder"); assertTrue(second.mkdirs());
		for (String name : new String[]{"res.jar", "converted.dex.conf"})
			Files.copy(new File(source, "converted/old-folder/" + name).toPath(), new File(second, name).toPath());
		return importer.scan(DocumentFile.fromFile(source));
	}

	@Test public void partialBatchRetriesOnlyFailureAndPreservesCommittedSave() throws Exception {
		LibraryImporter.Preview preview = twoGames();
		LibraryImporter.Entry first = preview.entries.stream().filter(e -> e.hasSaves).findFirst().get();
		File jar = new File(source, "converted/second-folder/res.jar");
		byte[] original = Files.readAllBytes(jar.toPath());
		Files.write(jar.toPath(), new byte[]{1, 2, 3});
		LibraryImporter.BatchResult result = importer.importSelected(preview, false, (e, n, total) -> {});
		assertEquals(1, result.imported); assertEquals(1, result.failed); assertEquals(2, result.processed());
		assertEquals(1, result.remaining.entries.size()); assertTrue(result.canRetry());
		assertFalse(result.remaining.entries.contains(first));
		String id = catalog.bySource(first.sourceKey).getPath();
		write(destination, "data/" + id + "/sudoku.rms", "new progress after import");
		Files.write(jar.toPath(), original);
		LibraryImporter.BatchResult retry = importer.importSelected(result.remaining, false, (e, n, total) -> {});
		assertEquals(1, retry.imported); assertEquals(0, retry.failed); assertFalse(retry.canRetry());
		assertEquals(id, catalog.bySource(first.sourceKey).getPath());
		assertEquals("new progress after import", new String(Files.readAllBytes(
				new File(destination, "data/" + id + "/sudoku.rms").toPath()), StandardCharsets.UTF_8));
	}

	@Test public void cancelledBatchRetriesUnprocessedEntriesOnly() throws Exception {
		LibraryImporter.Preview preview = twoGames();
		LibraryImporter.BatchResult result = importer.importSelected(preview, false, (e, n, total) -> {
			if (n == 1) cancel.set(true);
		});
		assertEquals(1, result.imported); assertEquals(0, result.failed); assertEquals(1, result.processed());
		assertEquals(1, result.remaining.entries.size());
		cancel.set(false);
		LibraryImporter.BatchResult retry = importer.importSelected(result.remaining, false, (e, n, total) -> {});
		assertEquals(1, retry.imported); assertFalse(retry.canRetry());
	}

	@Test public void cancelledBeforeFirstEntryRetainsWholeSelection() throws Exception {
		LibraryImporter.Preview preview = twoGames(); cancel.set(true);
		LibraryImporter.BatchResult result = importer.importSelected(preview, false, (e, n, total) -> fail());
		assertEquals(0, result.processed()); assertEquals(2, result.remaining.entries.size());
		assertTrue(result.results.isEmpty()); assertTrue(result.canRetry());
	}

	@Test public void sharedFileFailureCanRetryWithoutReimportingGames() throws Exception {
		write(source, "fs/c/shared.txt", "shared");
		LibraryImporter.Preview preview = importer.scan(DocumentFile.fromFile(source));
		// An unsupported link fails the shared phase after the game is committed.
		write(destination, "shared-target/keep.txt", "keep original");
		Files.createSymbolicLink(new File(destination, "fs").toPath(), new File(destination, "shared-target").toPath());
		LibraryImporter.BatchResult result = importer.importSelected(preview, true, (e, n, total) -> {});
		assertEquals(1, result.imported); assertEquals(1, result.processed()); assertEquals(1, result.total);
		assertNotNull(result.sharedFailure); assertTrue(result.canRetry());
		assertTrue(result.remaining.entries.isEmpty()); assertTrue(result.remaining.sharedFiles);
		assertTrue(new File(destination, "fs").delete());
		LibraryImporter.BatchResult retry = importer.importSelected(result.remaining, true, (e, n, total) -> fail());
		assertEquals(0, retry.processed()); assertNull(retry.sharedFailure); assertFalse(retry.canRetry());
		assertEquals("shared", new String(Files.readAllBytes(new File(destination, "fs/c/shared.txt").toPath()), StandardCharsets.UTF_8));
		assertEquals("keep original", new String(Files.readAllBytes(new File(destination, "shared-target/keep.txt").toPath()), StandardCharsets.UTF_8));
	}

	@Test public void stalePreviewDuplicateRejectedBeforeReadingSource() throws Exception {
		LibraryImporter.Entry entry = entry(); importer.importEntry(entry);
		String id = catalog.bySource(entry.sourceKey).getPath();
		write(destination, "data/" + id + "/sudoku.rms", "keep newer save");
		assertTrue(new File(source, "converted/old-folder/res.jar").delete());
		try { importer.importEntry(entry); fail(); }
		catch (java.io.IOException expected) { assertTrue(expected.getMessage().startsWith("Already imported")); }
		assertEquals("keep newer save", new String(Files.readAllBytes(
				new File(destination, "data/" + id + "/sudoku.rms").toPath()), StandardCharsets.UTF_8));
	}

	@Test public void failedGameDoesNotPublishSharedFilesButRetryCanRecoverBoth() throws Exception {
		write(source, "fs/c/shared.txt", "shared");
		LibraryImporter.Preview preview = importer.scan(DocumentFile.fromFile(source));
		File jar = new File(source, "converted/old-folder/res.jar");
		byte[] original = Files.readAllBytes(jar.toPath()); Files.write(jar.toPath(), new byte[]{0});
		LibraryImporter.BatchResult result = importer.importSelected(preview, true, (e, n, total) -> {});
		assertEquals(0, result.imported); assertEquals(1, result.failed);
		assertTrue(result.remaining.sharedFiles); assertFalse(new File(destination, "fs").exists());
		Files.write(jar.toPath(), original);
		LibraryImporter.BatchResult retry = importer.importSelected(result.remaining, true, (e, n, total) -> {});
		assertEquals(1, retry.imported); assertFalse(retry.canRetry());
		assertEquals(1, retry.processed()); assertEquals(2, retry.results.size());
		assertTrue(new File(destination, "fs/c/shared.txt").isFile());
	}

	private java.util.List<AppItem> backupGames() {
		return java.util.Collections.singletonList(new AppItem("old-folder", "Fixture", "Tests", "1"));
	}

	private File exportCache() throws Exception {
		return Files.createTempDirectory(context.getCacheDir().toPath(), "export-test-").toFile();
	}

	@Test public void failedBackupPreparationNeverOpensExistingDestination() throws Exception {
		File cache = exportCache();
		File target = new File(destination, "existing.zip"); Files.write(target.toPath(), new byte[]{9, 8, 7});
		assertTrue(new File(source, "converted/old-folder/res.jar").delete());
		try {
			new LibraryArchive(cancel).export(source, backupGames(), cache, () -> {
				fail("Destination must not be opened before successful preparation");
				return new java.io.FileOutputStream(target);
			}); fail();
		} catch (java.io.IOException expected) { }
		assertArrayEquals(new byte[]{9, 8, 7}, Files.readAllBytes(target.toPath()));
		assertEquals(0, cache.list().length);
	}

	@Test public void cancelledBackupNeverOpensDestination() throws Exception {
		File cache = exportCache(); cancel.set(true);
		try {
			new LibraryArchive(cancel).export(source, backupGames(), cache, () -> {
				fail("Cancelled preparation must not open destination"); return null;
			}); fail();
		} catch (CancellationException expected) { }
		assertEquals(0, cache.list().length);
	}

	@Test public void stagedBackupRoundTripIncludesSavesAndCleansTemporaryZip() throws Exception {
		File cache = exportCache();
		java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
		assertEquals(1, new LibraryArchive(cancel).export(source, backupGames(), cache, () -> output));
		assertEquals(0, cache.list().length);
		File unpacked = new LibraryArchive(cancel).unpack(new java.io.ByteArrayInputStream(output.toByteArray()), cache);
		assertEquals(SourceIdentity.sha256(new File(source, "data/old-folder/sudoku.rms")),
				SourceIdentity.sha256(new File(unpacked, "data/old-folder/sudoku.rms")));
		LibraryArchive.remove(unpacked);
	}

	@Test public void providerOpenFailureCleansStaging() throws Exception {
		File cache = exportCache();
		try {
			new LibraryArchive(cancel).export(source, backupGames(), cache, () -> { throw new java.io.IOException("provider offline"); }); fail();
		} catch (java.io.IOException expected) { assertEquals("provider offline", expected.getMessage()); }
		assertEquals(0, cache.list().length);
	}

	@Test public void providerCloseFailureIsNotReportedAsSaved() throws Exception {
		File cache = exportCache();
		try {
			new LibraryArchive(cancel).export(source, backupGames(), cache, () -> new java.io.ByteArrayOutputStream() {
				@Override public void close() throws java.io.IOException { throw new java.io.IOException("commit failed"); }
			}); fail();
		} catch (java.io.IOException expected) { assertEquals("commit failed", expected.getMessage()); }
		assertEquals(0, cache.list().length);
	}

	@Test public void providerWriteFailureCleansStagingAndReportsFailure() throws Exception {
		File cache = exportCache();
		try {
			new LibraryArchive(cancel).export(source, backupGames(), cache, () -> new java.io.OutputStream() {
				@Override public void write(int b) throws java.io.IOException { throw new java.io.IOException("storage full"); }
			}); fail();
		} catch (java.io.IOException expected) { assertEquals("storage full", expected.getMessage()); }
		assertEquals(0, cache.list().length);
	}

	@Test public void missingJarIsReportedAndSharedFsIsNotSilentlyImported() throws Exception {
		assertTrue(new File(source, "converted/old-folder/res.jar").delete());
		write(source, "fs/c/shared.txt", "shared");
		LibraryImporter.Preview preview = importer.scan(DocumentFile.fromFile(source));
		assertTrue(preview.sharedFiles);
		assertTrue(preview.entries.get(0).problem.contains("Original JAR required"));
		assertFalse(preview.entries.get(0).selected);
		assertFalse(new File(destination, "fs").exists());
	}

	@Test public void databaseFailureRollsBackOnlyNewFiles() throws Exception {
		LibraryImporter.Entry entry = entry();
		write(destination, "data/existing/save", "keep");
		LibraryImporter failing = new LibraryImporter(context, destination, new LibraryImporter.Catalog() {
			public AppItem bySource(String key) { return null; }
			public AppItem byPath(String path) { return null; }
			public AppItem byTitle(String title, String vendor) { return null; }
			public void insert(AppItem item) { throw new IllegalStateException("disk full"); }
		}, cancel);
		try { failing.importEntry(entry); fail(); } catch (IllegalStateException expected) { }
		assertTrue(new File(destination, "data/existing/save").isFile());
		assertEquals(0, new File(destination, "converted").list().length);
		assertEquals(0, new File(destination, ".library-import").list().length);
	}

	@Test public void recoveryRemovesUncommittedButRetainsCommittedTransactions() throws Exception {
		String pending = "import-00000000-0000-0000-0000-000000000001";
		String committed = "import-00000000-0000-0000-0000-000000000002";
		for (String id : new String[]{pending, committed}) {
			write(destination, ".library-import/" + id + "/pending", "1");
			write(destination, "converted/" + id + "/res.jar", "jar");
			write(destination, "data/" + id + "/save", "save");
		}
		catalog.insert(new AppItem(committed, "Committed", "Vendor", "1"));
		write(destination, "data/untouched/save", "keep");
		LibraryImporter.recover(destination, catalog);
		assertFalse(new File(destination, "converted/" + pending).exists());
		assertFalse(new File(destination, "data/" + pending).exists());
		assertTrue(new File(destination, "converted/" + committed + "/res.jar").isFile());
		assertTrue(new File(destination, "data/" + committed + "/save").isFile());
		assertTrue(new File(destination, "data/untouched/save").isFile());
	}

	@Test public void brokenConfigDoesNotDiscardSavesIntoAPartialInstallation() throws Exception {
		write(source, "configs/old-folder/config.json", "{broken");
		LibraryImporter.Entry entry = entry();
		try { importer.importEntry(entry); fail(); } catch (java.io.IOException expected) { }
		assertNull(catalog.bySource(entry.sourceKey));
		assertTrue(new File(source, "data/old-folder/sudoku.rms").isFile());
	}

	@Test public void archiveRoundTripPreservesProgressControlsAndLibraryMetadata() throws Exception {
        ru.playsoftware.j2meloader.config.SharedProfiles.Catalog shared=new ru.playsoftware.j2meloader.config.SharedProfiles.Catalog();
        ru.playsoftware.j2meloader.config.SharedProfiles.Entry reusable=ru.playsoftware.j2meloader.config.SharedProfiles.create(shared,"Reusable",new com.google.gson.JsonObject());
        reusable.values.addProperty("touchTheme",2);
        ru.playsoftware.j2meloader.config.SharedProfiles.create(shared,"Unassigned",new com.google.gson.JsonObject()).values.addProperty("touchTheme",1);
        ru.playsoftware.j2meloader.config.SharedProfiles.write(source,shared);
        ru.playsoftware.j2meloader.config.SharedProfiles.Catalog graphics=new ru.playsoftware.j2meloader.config.SharedProfiles.Catalog();
        ru.playsoftware.j2meloader.config.SharedProfiles.Entry visual=ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.create(graphics,"CRT",new com.google.gson.JsonObject());
        visual.values.addProperty("RetroShader",2);
        ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.create(graphics,"Unassigned graphics",new com.google.gson.JsonObject());
        ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.write(source,graphics);
        ru.playsoftware.j2meloader.config.SharedProfiles.Catalog physical=new ru.playsoftware.j2meloader.config.SharedProfiles.Catalog();
        ProfileModel mapping=new ProfileModel();mapping.ensureCustomKeyMappingProfile();mapping.getActiveKeyMappings().put(-1021,53);
        ru.playsoftware.j2meloader.config.SharedProfiles.Entry controller=ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.create(physical,"Two sticks",ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.values(mapping));
        ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.create(physical,"Unassigned controller",new com.google.gson.JsonObject());
        ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.write(source,physical);


		SourceHints.write(new File(source, "converted/old-folder"), "Sudoku_SE_128x160.jar");
		ProfileModel profile = new ProfileModel(new File(source, "configs/old-folder"));
        ru.playsoftware.j2meloader.config.SharedProfiles.assign(profile,reusable.id,shared);
        ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.assign(profile,visual.id,graphics);
        ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.clear(profile,null,graphics);
        ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.assign(profile,controller.id,physical);
        profile.extraTouchButtons=new java.util.ArrayList<>();
        ru.playsoftware.j2meloader.input.ExtraTouchButton extra=new ru.playsoftware.j2meloader.input.ExtraTouchButton();extra.code=51;profile.extraTouchButtons.add(extra);
		profile.nokiaGestureKeys = true;
		profile.touchLayout = 1; profile.touchOpacity = 75; profile.screenRotation = 180;
		profile.controlMode = 1; profile.touchVisibility = 1;
		profile.orientation = 2;
		profile.ensureCustomKeyMappingProfile();
		profile.getActiveKeyMappings().put(96, 55);
		assertTrue(ProfilesManager.saveConfig(profile));
		AppItem sourceItem = new AppItem("old-folder", "Sudoku J2ME", "Vendor", "1");
		sourceItem.setFavorite(true); sourceItem.setPlayCount(17);
		write(source, "fs/c/shared-save", "shared progress");
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		LibraryArchive archive = new LibraryArchive(cancel);
		assertEquals(1, archive.write(source, java.util.Collections.singletonList(sourceItem), out));
		File unpacked = archive.unpack(new java.io.ByteArrayInputStream(out.toByteArray()), context.getCacheDir());
		try {
			assertFalse(new File(unpacked, "converted/old-folder/converted.dex").exists());
			LibraryImporter.Preview preview = importer.scanBackup(unpacked);
			assertTrue(preview.entries.get(0).hasSaves);
			importer.importEntry(preview.entries.get(0));
			AppItem restored = catalog.bySource(preview.entries.get(0).sourceKey);
			assertEquals("Sudoku_SE_128x160.jar", SourceHints.read(new File(destination, "converted/" + restored.getPath())));
			assertTrue(restored.isFavorite()); assertEquals(17, restored.getPlayCount());
			ProfileModel loaded = ProfilesManager.loadConfig(new File(destination, "configs/" + restored.getPath()));
            assertEquals(2,loaded.touchTheme);assertEquals(reusable.id,loaded.sharedProfileId);
            assertEquals(2,loaded.retroShader);assertEquals(visual.id,loaded.graphicsProfileId);
            assertEquals(controller.id,loaded.physicalProfileId);assertEquals(53,loaded.getActiveKeyMappings().get(-1021));
            assertEquals(2,ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.read(destination).profiles.size());
            assertEquals(2,ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.read(destination).profiles.size());
            assertEquals(51,loaded.extraTouchButtons.get(0).code);
            assertEquals(2,ru.playsoftware.j2meloader.config.SharedProfiles.read(destination).profiles.size());
			assertTrue(loaded.nokiaGestureKeys);
		assertEquals(Integer.valueOf(1), loaded.touchLayout); assertEquals(75, loaded.touchOpacity);
			assertEquals(1, loaded.controlMode); assertEquals(1, loaded.getTouchVisibility());
			assertEquals(180, loaded.screenRotation); assertEquals(BuildConfig.HANDHELD_MODE ? 3 : 2, loaded.orientation);
			assertEquals(55, loaded.getActiveKeyMappings().get(96));
			assertEquals(SourceIdentity.sha256(new File(source, "data/old-folder/sudoku.rms")),
					SourceIdentity.sha256(new File(destination, "data/" + restored.getPath() + "/sudoku.rms")));
			assertEquals(context.getString(ru.playsoftware.j2meloader.R.string.library_transfer_shared_count,1,0),importer.importSharedFiles(preview));
			write(destination, "fs/c/shared-save", "newer progress");
			assertEquals(context.getString(ru.playsoftware.j2meloader.R.string.library_transfer_shared_count,0,1),importer.importSharedFiles(preview));
			assertEquals("newer progress", new String(Files.readAllBytes(new File(destination, "fs/c/shared-save").toPath()), StandardCharsets.UTF_8));
			assertNotNull(importer.scanBackup(unpacked).entries.get(0).problem);
		} finally { LibraryArchive.remove(unpacked); }
	}

	@Test public void unsafeAndIncompleteArchivesNeverPublish() throws Exception {
		for (String path : new String[]{"../outside", "converted/../../escape", "/absolute", "converted/game/converted.dex"}) {
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out)) {
				zip.putNextEntry(new java.util.zip.ZipEntry(path)); zip.write(1); zip.closeEntry();
			}
			try {
				new LibraryArchive(cancel).unpack(new java.io.ByteArrayInputStream(out.toByteArray()), context.getCacheDir()); fail();
			} catch (java.io.IOException expected) { }
			assertFalse(new File(destination, "converted").exists());
		}
	}

	@Test public void changedArchivePayloadIsRejected() throws Exception {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		LibraryArchive archive = new LibraryArchive(cancel);
		archive.write(source, java.util.Collections.singletonList(new AppItem("old-folder", "Game", "Vendor", "1")), out);
		java.io.ByteArrayOutputStream modified = new java.io.ByteArrayOutputStream();
		try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(out.toByteArray()));
			 java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(modified)) {
			java.util.zip.ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				zip.putNextEntry(new java.util.zip.ZipEntry(entry.getName()));
				byte[] buffer = new byte[8192]; int n;
				while ((n = in.read(buffer)) != -1) zip.write(buffer, 0, n);
				if (entry.getName().endsWith("sudoku.rms")) zip.write(42);
				zip.closeEntry();
			}
		}
		try { archive.unpack(new java.io.ByteArrayInputStream(modified.toByteArray()), context.getCacheDir()); fail(); }
		catch (java.io.IOException expected) { assertTrue(expected.getMessage().contains("checksum")); }
	}

	@Test public void separatelySelectedGameAndSavesUseTheSameImportTransaction() throws Exception {
		LibraryImporter.Preview preview = importer.scanSingle(DocumentFile.fromFile(new File(source, "converted/old-folder")),
				DocumentFile.fromFile(new File(source, "data/old-folder")), DocumentFile.fromFile(new File(source, "configs/old-folder")));
		assertTrue(preview.entries.get(0).hasSaves);
		importer.importEntry(preview.entries.get(0));
		AppItem item = catalog.bySource(preview.entries.get(0).sourceKey);
		assertNotNull(item);
		assertTrue(new File(destination, "data/" + item.getPath() + "/sudoku.rms").isFile());
		try {
			importer.scanSingle(DocumentFile.fromFile(new File(source, "converted/old-folder")), DocumentFile.fromFile(source), null);
			fail();
		} catch (java.io.IOException expected) { assertTrue(expected.getMessage().contains("same name")); }
	}
}
