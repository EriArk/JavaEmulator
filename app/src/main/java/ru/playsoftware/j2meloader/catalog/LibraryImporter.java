/* Copyright 2026. Licensed under the Apache License, Version 2.0. */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.net.Uri;
import android.database.Cursor;
import android.provider.DocumentsContract;

import androidx.documentfile.provider.DocumentFile;

import com.android.dx.command.dexer.Main;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Locale;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.woesss.j2me.jar.Descriptor;

/** Copy-only folder import. No source writes and no old DEX execution. */
public final class LibraryImporter {
	public interface Catalog {
		AppItem bySource(String key);
		AppItem byPath(String path);
		AppItem byTitle(String title, String vendor);
		void insert(AppItem item);
	}

	public static Catalog catalog(AppRepository repository) {
		return new Catalog() {
			public AppItem bySource(String key) { return repository.getBySourceKey(key); }
			public AppItem byPath(String path) { return repository.getByPath(path); }
			public AppItem byTitle(String title, String vendor) { return repository.get(title, vendor); }
			public void insert(AppItem item) { repository.insertImported(item); }
		};
	}

	public static final class Entry {
		public String title, vendor, version, sourceKey, problem;
		public boolean selected, duplicateTitle;
		public boolean hasSaves;
		private JsonObject backupInfo;
        private ru.playsoftware.j2meloader.config.SharedProfiles.Catalog sharedProfiles, graphicsProfiles, physicalProfiles;
		private String nativeId;
        private HandheldBackup handheld;
		private DocumentFile game, data, config;
        private LibraryTransferFailure problemFailure;
        String previewMetadata(Context context) {
            String author = vendor == null ? "" : vendor.trim();
            String revision = version == null ? "" : version.trim();
            if (author.isEmpty() || "Unknown".equalsIgnoreCase(author)) {
                author = context.getString(nativeId != null ? R.string.platform_brand_mophun
                        : R.string.platform_brand_java_me);
            }
            String saves = context.getString(hasSaves ? R.string.transfer_saves_included : R.string.transfer_saves_missing);
            return revision.isEmpty() ? author + "\n" + saves
                    : context.getString(R.string.transfer_row_metadata, author, revision, saves);
        }

        public String problemText(Context context) {
            return problemFailure==null?problem:LibraryTransferFailure.message(context,problemFailure);
        }
        private void reject(LibraryTransferFailure failure) { problemFailure=failure; problem=failure.getMessage(); }
	}

	public static final class Preview {
		public final List<Entry> entries = new ArrayList<>();
		public boolean sharedFiles;
		private DocumentFile shared;
	}

	static final class BatchResult {

		final List<String> results = new ArrayList<>();
		final Preview remaining = new Preview();
		int imported, failed, total;
		String sharedFailure;
		int processed() { return imported + failed; }
		boolean canRetry() { return !remaining.entries.isEmpty() || remaining.sharedFiles; }
	}

	interface Progress { void importing(Entry entry, int completed, int total); }

	BatchResult importSelected(Preview source, boolean includeShared, Progress progress) {
		BatchResult result = new BatchResult();
		for (Entry entry : source.entries)
			if (entry.selected && entry.problem == null) result.remaining.entries.add(entry);
		result.total = result.remaining.entries.size();
		result.remaining.shared = source.shared;
		result.remaining.sharedFiles = includeShared && source.sharedFiles;
		for (Entry entry : new ArrayList<>(result.remaining.entries)) {
			if (cancelled.get()) break;
			progress.importing(entry, result.processed(), result.total);
			try {
				result.results.add(entry.title + "\n" + importEntry(entry));
				result.imported++;
				result.remaining.entries.remove(entry);
			} catch (CancellationException e) { break; }
			catch (Exception e) {
				result.failed++;
				result.results.add(context.getString(ru.playsoftware.j2meloader.R.string.transfer_not_imported,
						entry.title, LibraryTransferFailure.message(context,e)));
			}
		}
		if (!cancelled.get() && result.remaining.sharedFiles && (result.imported > 0 || result.total == 0)) {
			try {
				result.results.add(importSharedFiles(source));
				result.remaining.sharedFiles = false;
			} catch (Exception e) {
				result.sharedFailure = context.getString(ru.playsoftware.j2meloader.R.string.transfer_not_imported,
						context.getString(ru.playsoftware.j2meloader.R.string.transfer_shared_files), LibraryTransferFailure.message(context,e));
				result.results.add(result.sharedFailure);
			}
		}
		return result;
	}

	private static final long MAX_BYTES = 256L * 1024 * 1024;
	private static final int MAX_FILES = 10000;
	private static final Set<String> active = new HashSet<>();
	private final Context context;
	private final File destination;
	private final Catalog catalog;
	private final AtomicBoolean cancelled;
	private long copied;
	private int files;
	private final Map<String, Uri> folderGrants = new HashMap<>();
	private final Map<String, String> folderNames = new HashMap<>();
	private Uri sourceTree;

	public static final class FolderAccessRequired extends LibraryTransferFailure {
		public final Uri folder;
		public final String name;
		FolderAccessRequired(Uri folder, String name) {
			super(R.string.library_transfer_folder_access, "Allow access to " + name + " to continue reading the library. Android will ask you to select this folder. Original files stay unchanged.", null, new Object[]{name});
			this.folder = folder;
			this.name = name;
		}
	}

	private static String documentKey(Uri uri) {
		return uri.getAuthority() + ":" + DocumentsContract.getDocumentId(uri);
	}

	public void resetFolderAccess() { folderGrants.clear(); folderNames.clear(); sourceTree = null; }

	android.os.Bundle saveFolderAccess() {
		android.os.Bundle saved = new android.os.Bundle();
		for (Map.Entry<String, Uri> grant : folderGrants.entrySet()) saved.putString(grant.getKey(), grant.getValue().toString());
		return saved;
	}

	void restoreFolderAccess(android.os.Bundle saved) {
		resetFolderAccess();
		if (saved == null) return;
		for (String key : saved.keySet()) {
			String value = saved.getString(key);
			if (value != null) folderGrants.put(key, Uri.parse(value));
		}
	}

	public void allowFolder(FolderAccessRequired request, Uri selected) throws IOException {
		if (!"content".equals(selected.getScheme()) || !DocumentsContract.isTreeUri(selected)
				|| !request.folder.getAuthority().equals(selected.getAuthority())
				|| !DocumentsContract.getDocumentId(request.folder).equals(DocumentsContract.getTreeDocumentId(selected)))
			throw LibraryTransferFailure.of(R.string.library_transfer_wrong_folder,"A different folder was selected. Choose the requested folder to continue.");
		folderGrants.put(documentKey(request.folder), selected);
	}

	private DocumentFile resolve(DocumentFile file) {
		if (file == null || !"content".equals(file.getUri().getScheme())) return file;
		String key = documentKey(file.getUri());
		Uri grant = folderGrants.get(key);
		return grant == null ? file : DocumentFile.fromTreeUri(context, grant);
	}

	private Uri originalUri(DocumentFile file) {
		Uri uri = file.getUri();
		return sourceTree != null && "content".equals(uri.getScheme())
				? DocumentsContract.buildDocumentUriUsingTree(sourceTree, DocumentsContract.getDocumentId(uri)) : uri;
	}

	private IOException accessRequired(DocumentFile folder, String name, SecurityException cause) {
		name = folderNames.getOrDefault(documentKey(folder.getUri()), name);
		if (folderGrants.containsKey(documentKey(folder.getUri())))
			return LibraryTransferFailure.caused(R.string.library_transfer_source_access,"Access to " + name + " is still unavailable. No files were changed. Try choosing the library from another storage location.", cause);
		return new FolderAccessRequired(folder.getUri(), name == null ? context.getString(R.string.library_transfer_source_folder) : name);
	}

	public LibraryImporter(Context context, File destination, Catalog catalog, AtomicBoolean cancelled) {
		this.context = context.getApplicationContext();
		this.destination = destination;
		this.catalog = catalog;
		this.cancelled = cancelled;
	}

	public Preview scan(DocumentFile root) throws IOException {
		return scan(root, null, false);
	}

	public Preview scanBackup(File root) throws IOException {
		DocumentFile folder = DocumentFile.fromFile(root);
        if (new File(root, LibraryArchive.LOADER_MANIFEST).isFile())
            return scan(folder, null, true);
        JsonObject manifest = LibraryArchive.readManifest(root);
        Preview preview=scan(folder, manifest, false);
        ru.playsoftware.j2meloader.config.SharedProfiles.Catalog profiles=ru.playsoftware.j2meloader.config.SharedProfiles.read(root);
        ru.playsoftware.j2meloader.config.SharedProfiles.Catalog graphics=ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.read(root);
        ru.playsoftware.j2meloader.config.SharedProfiles.Catalog physical=ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.read(root);
        for (HandheldBackup card : HandheldBackup.list(root)) {
            Entry entry = new Entry();
            entry.handheld = card;
            entry.backupInfo = manifest.getAsJsonObject("games").getAsJsonObject(card.card());
            entry.title = card.title;
            entry.vendor = card.engine.equals("piece") ? "P/ECE" : card.engine.equals("dingoo") && !card.format.equals("APP")
                    ? "Gemei" : card.engine.toUpperCase(Locale.ROOT);
            entry.version = card.format;
            entry.sourceKey = card.card(); entry.selected = true;
            entry.hasSaves = new File(root,card.data()).isDirectory();
            preview.entries.add(entry);
        }
        for(Entry entry:preview.entries){entry.sharedProfiles=profiles;entry.graphicsProfiles=graphics;entry.physicalProfiles=physical;}
        return preview;
	}

	/** Some older providers only grant direct children. Separate picker grants avoid file-manager copying. */
	public Preview scanSingle(DocumentFile game, DocumentFile data, DocumentFile config) throws IOException {
		if (game == null || !game.isDirectory()) throw LibraryTransferFailure.of(R.string.library_transfer_source_layout,"Select one installed game folder inside converted");
		sourceTree = game.getUri();
		Entry entry = new Entry();
		entry.game = game; entry.data = data; entry.config = config;
		if ((data != null && !game.getName().equals(data.getName())) || (config != null && !game.getName().equals(config.getName())))
			throw LibraryTransferFailure.of(R.string.library_transfer_source_name,"Select the folder with the same name as the game: " + game.getName(),game.getName());
		Descriptor descriptor = new Descriptor(readText(find(game, "converted.dex.conf"), 1024 * 1024), false);
		entry.title = descriptor.getName(); entry.vendor = descriptor.getVendor(); entry.version = descriptor.getVersion();
		entry.sourceKey = "j2me-library:" + originalUri(game);
		if (find(game, "res.jar") == null) throw LibraryTransferFailure.of(R.string.library_transfer_jar_required,"Original JAR required (no res.jar)");
		if (catalog.bySource(entry.sourceKey) != null) entry.reject(LibraryTransferFailure.of(R.string.library_transfer_already_imported,"Already imported; existing saves will be kept"));
		entry.hasSaves = data != null && children(data).length > 0;
		if (data != null) checkTree(data, 0, new int[]{0});
		if (config != null && find(config, "config.json") == null) throw LibraryTransferFailure.of(R.string.library_transfer_wrong_folder,"Select this game's folder inside configs");
		entry.duplicateTitle = catalog.byTitle(entry.title, entry.vendor) != null;
		entry.selected = entry.problem == null && !entry.duplicateTitle;
		Preview preview = new Preview(); preview.entries.add(entry); return preview;
	}

	private Preview scan(DocumentFile root, JsonObject backup, boolean loaderZip) throws IOException {
		checkCancelled();
		if (root == null || !root.isDirectory() || !root.canRead()) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot read this folder");
		sourceTree = root.getUri();
		DocumentFile converted = find(root, "converted");
		if ((converted == null || !converted.isDirectory()) && backup == null && !loaderZip) throw LibraryTransferFailure.of(R.string.library_transfer_source_layout,"Select the J2ME Loader folder containing converted, data and configs");
		Preview result = new Preview();
		result.shared = find(root, "fs");
		result.sharedFiles = result.shared != null && children(result.shared).length > 0;
		if (result.sharedFiles) checkTree(result.shared, 0, new int[]{0});
		DocumentFile data = find(root, "data"), configs = find(root, "configs");
		DocumentFile[] games = converted == null ? new DocumentFile[0] : children(converted);
		if (games.length > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Too many library entries");
		for (DocumentFile game : games) {
			checkCancelled();
			if (!game.isDirectory() || ".tmp".equals(game.getName())) continue;
			Entry entry = new Entry();
			entry.game = game;
			entry.title = game.getName();
			entry.sourceKey = "j2me-library:" + originalUri(game);
			try {
				validName(game.getName());
				if (backup != null) {
					entry.sourceKey = "abyssme-backup:" + backup.get("id").getAsString() + ":" + game.getName();
					entry.backupInfo = backup.getAsJsonObject("games").getAsJsonObject(game.getName());
					if (entry.backupInfo == null) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Game missing from backup manifest");
				}
				if (backup != null && find(game, AdditionalGames.MANIFEST) != null) {
					AdditionalGames.Engine engine = AdditionalGames.get(context);
					if (engine == null) throw LibraryTransferFailure.of(R.string.library_transfer_engine_unavailable,"This build does not include this game's engine");
					AppItem item = engine.readInstalled(new File(game.getUri().getPath()));
					entry.nativeId = item.getPath();
					if (!entry.nativeId.matches("mophun-[0-9a-f]{64}")) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Unsupported game identifier");
					entry.title = item.getTitle(); entry.vendor = item.getAuthor(); entry.version = item.getVersion();
					if (catalog.byPath(entry.nativeId) != null || new File(destination, "converted/" + entry.nativeId).exists())
						entry.reject(LibraryTransferFailure.of(R.string.library_transfer_already_imported,"Already installed; existing saves will be kept"));
				} else {
					Descriptor descriptor = new Descriptor(readText(find(game, "converted.dex.conf"), 1024 * 1024), false);
					entry.title = descriptor.getName(); entry.vendor = descriptor.getVendor(); entry.version = descriptor.getVersion();
					DocumentFile jar = find(game, "res.jar");
                    if (loaderZip && jar != null)
                        entry.sourceKey = "j2me-loader-zip:" + SourceIdentity.sha256(new File(jar.getUri().getPath())) + ":" + game.getName();
                    if (jar == null) entry.reject(LibraryTransferFailure.of(R.string.library_transfer_jar_required,"Original JAR required (no res.jar)"));
				}
				entry.data = data == null ? null : find(data, game.getName());
				entry.config = configs == null ? null : find(configs, game.getName());
				entry.hasSaves = entry.data != null && children(entry.data).length > 0;
				if (entry.data != null) checkTree(entry.data, 0, new int[]{0});
				if (entry.config != null) children(entry.config);
				if (catalog.bySource(entry.sourceKey) != null) entry.reject(LibraryTransferFailure.of(R.string.library_transfer_already_imported,"Already imported; existing saves will be kept"));
				entry.duplicateTitle = catalog.byTitle(entry.title, entry.vendor) != null;
				entry.selected = entry.problem == null && !entry.duplicateTitle;
			} catch (IOException | RuntimeException error) {
				if (error instanceof CancellationException) throw error;
				if (error instanceof FolderAccessRequired) throw (FolderAccessRequired) error;
				entry.reject(LibraryTransferFailure.caused(R.string.library_transfer_unsupported_entry,"Unsupported entry: " + error.getMessage(),error,error));
			}
			result.entries.add(entry);
		}
		result.entries.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
		return result;
	}

	public String importEntry(Entry entry) throws Exception {
		checkCancelled();
		if (entry.problem != null) throw entry.problemFailure==null?new IOException(entry.problem):entry.problemFailure;
		if (entry.handheld != null) {
            HandheldBackup card = entry.handheld;
            try (java.io.Closeable saves = "gp32".equals(card.engine)
                    ? ExternalLibrary.reserveGp32Saves(context) : null) {
                synchronized (LibraryImporter.class) {
                    HandheldBackup.migratePieceBase(context,destination);
                    File config = new File(destination,card.config()), source = new File(card.root,card.config());
                    importProfiles(entry);
                    if (source.isDirectory() && !new File(config,"config.json").exists()) {
                        mkdir(config);
                        importConfig(DocumentFile.fromFile(source),config,true);
                    }
                    card.restore(destination,cancelled);
                    if (entry.backupInfo != null) ru.playsoftware.j2meloader.applist.GameGenres.get(context).restore(entry.backupInfo,null,card.engine + "/" + card.id);
                }
            }
            return "Restored missing files; existing games and saves were kept";
        }
        if (catalog.bySource(entry.sourceKey) != null) throw LibraryTransferFailure.of(R.string.library_transfer_already_imported,"Already imported; no files replaced");
		copied = 0; files = 0;
		String transaction = "import-" + UUID.randomUUID();
		String id = entry.nativeId == null ? transaction : entry.nativeId;
		File stage = new File(new File(destination, ".library-import"), transaction);
		synchronized (LibraryImporter.class) {
			mkdir(stage);
			active.add(transaction);
		}
		File app = new File(stage, "converted"), data = new File(stage, "data"), config = new File(stage, "configs");
		boolean committed = false;
		String notes;
		try {
			mkdir(app); mkdir(data); mkdir(config);
			AppItem item;
			if (entry.nativeId != null) {
				copyTree(entry.game, app, 0);
				item = new AppItem(id, entry.title, entry.vendor, entry.version);
				String hash = SourceIdentity.sha256(new File(app, "game.mpn"));
				if (!id.equals("mophun-" + hash)) throw LibraryTransferFailure.of(R.string.library_transfer_source_changed,"Game checksum mismatch");
				item.setSourceHash(hash);
			} else {
			copyFile(find(entry.game, "res.jar"), new File(app, "res.jar"));
			Descriptor descriptor = new Descriptor(readText(find(entry.game, "converted.dex.conf"), 1024 * 1024), false);
			if (!entry.title.equals(descriptor.getName()) || !entry.vendor.equals(descriptor.getVendor())
					|| !entry.version.equals(descriptor.getVersion())) throw LibraryTransferFailure.of(R.string.library_transfer_source_changed,"Source changed; scan the library again");
			File jar = new File(app, "res.jar");
			validateJar(jar, descriptor);
			checkCancelled();
			// Recompile original classes instead of trusting a foreign converted.dex.
			Main.main(new String[]{"--no-optimize", "--core-library", "--output=" + new File(app, "converted.dex"), jar.getPath()});
			if (!new File(app, "converted.dex").isFile()) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Missing converted code");
			if (DojaPackages.isDoja(descriptor) || DojaPackages.isStar(descriptor)) {
                DocumentFile seed = find(entry.game,"doja-seed.sp");
                if (seed != null) copyFile(seed,new File(app,"doja-seed.sp"));
            }
            DojaPackages.mark(app, descriptor);
            EzplusPackages.mark(app, descriptor);
			JskyPackages.index(app, descriptor);
			descriptor.writeTo(new File(app, "converted.dex.conf"));
			DocumentFile hints = find(entry.game, SourceHints.FILE);
			String hintName = null;
			if (hints != null && hints.length() <= 4096) {
				try { hintName = SourceHints.decode(readText(hints, 4096)); }
				catch (IOException ignored) { /* Optional evidence must not block game/save recovery. */ }
			}
			SourceHints.write(app, hintName);
			item = new AppItem(id, descriptor.getName(), descriptor.getVendor(), descriptor.getVersion());
			item.setSourceHash(SourceIdentity.sha256(jar));
			}
			for (String art : ru.playsoftware.j2meloader.applist.GameArtwork.FILES) {
				DocumentFile file = find(entry.game, art);
				if (file != null) copyFile(file, new File(app, art));
			}
			if (entry.data != null) copyTree(entry.data, data, 0);
			importProfiles(entry);
			notes = importConfig(entry.config, config, entry.backupInfo != null);
			checkCancelled();
			item.setSourceKey(entry.sourceKey);
			if (entry.backupInfo != null) {
				if (entry.backupInfo.has("title")) item.setTitle(entry.backupInfo.get("title").getAsString());
				item.setFavorite(entry.backupInfo.get("favorite").getAsBoolean());
				item.setPlayCount(entry.backupInfo.get("playCount").getAsInt());
				item.setLastPlayedAt(entry.backupInfo.get("lastPlayedAt").getAsLong());
			}
			ru.playsoftware.j2meloader.applist.GameArtwork.applyPaths(item, app);
			// Recovery and startup indexing share this lock. The marker is durable before any moves.
			synchronized (LibraryImporter.class) {
				checkCancelled();
				if (catalog.bySource(entry.sourceKey) != null) throw LibraryTransferFailure.of(R.string.library_transfer_already_imported,"Already imported; no files replaced");
				for (String dir : new String[]{"data", "configs", "converted"}) {
					File target = new File(new File(destination, dir), id);
					if (target.exists()) throw LibraryTransferFailure.of(R.string.library_transfer_destination_conflict,"Destination collision; no files replaced");
					mkdir(target.getParentFile());
				}
				try (FileOutputStream marker = new FileOutputStream(new File(stage, "pending"))) {
					marker.write(id.getBytes(StandardCharsets.UTF_8)); marker.getFD().sync();
				}
				try {
					for (String dir : new String[]{"data", "configs", "converted"}) {
						checkCancelled();
						if (!new File(stage, dir).renameTo(new File(new File(destination, dir), id)))
							throw LibraryTransferFailure.of(R.string.library_transfer_storage_failure,"Cannot publish imported files");
					}
					catalog.insert(item);
                    if (entry.backupInfo != null) ru.playsoftware.j2meloader.applist.GameGenres.get(context).restore(entry.backupInfo,item,null);
					committed = true;
				} finally {
					if (!committed) rollback(destination, id);
				}
			}
			return context.getString(entry.hasSaves ? R.string.library_transfer_imported_saved : R.string.library_transfer_imported_nosaves) + (notes.isEmpty() ? "" : "; " + notes);
		} finally {
			// A pending marker is kept if cleanup fails so startup can retry safely.
			synchronized (LibraryImporter.class) {
				try {
					if (committed || !new File(stage, "pending").exists() || !hasPublished(destination, id)) {
						try { delete(stage); }
						catch (IOException e) {
							if (!committed) throw e;
							android.util.Log.w("LibraryImporter", "Committed import; staging cleanup will retry at startup", e);
						}
					}
				} finally { active.remove(transaction); }
			}
		}
	}

    private void importProfiles(Entry entry) throws IOException {
        if (entry.sharedProfiles == null) return;
        ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS.importCatalog(entry.sharedProfiles, destination);
        ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.importCatalog(entry.graphicsProfiles, destination);
        ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.importCatalog(entry.physicalProfiles, destination);
    }

	private String importConfig(DocumentFile source, File target, boolean backup) throws IOException {
		String notes = "";
		DocumentFile json = source == null ? null : find(source, "config.json");
		if (json == null) return context.getString(R.string.library_transfer_settings_default);
		JsonObject original;
		try { original = JsonParser.parseString(readText(json, 1024 * 1024)).getAsJsonObject(); }
		catch (RuntimeException e) { throw LibraryTransferFailure.caused(R.string.library_transfer_settings_invalid,"Invalid settings; game was not imported", e); }
		int version = original.has("Version") ? original.get("Version").getAsInt() : 0;
		if (version < 3 || version > ProfileModel.VERSION) return context.getString(R.string.library_transfer_settings_version);
		// Transfer only fields the current profile understands. Global paths and shaders are not imported.
		Gson gson = new Gson();
		JsonObject merged = gson.toJsonTree(new ProfileModel(target)).getAsJsonObject();
		Set<String> allowed = new HashSet<>(Arrays.asList(
				"ScreenWidth", "ScreenHeight", "ScreenBackgroundColor", "ScreenScaleRatio", "Orientation",
				"ScreenScaleType", "ScreenGravity", "ScreenFilter", "ImmediateMode", "GraphicsMode",
				"ParallelRedrawScreen", "ShowFps", "FpsLimit", "ForceFullscreen", "FontSizeSmall",
				"FontSizeMedium", "FontSizeLarge", "FontApplyDimensions", "FontAntiAlias", "TouchInput",
				"ShowKeyboard", "VirtualKeyboardType", "ButtonShape", "VirtualKeyboardAlpha",
				"VirtualKeyboardForceOpacity", "VirtualKeyboardFeedback", "VirtualKeyboardDelay",
				"VirtualKeyboardColorBackground", "VirtualKeyboardColorBackgroundSelected",
				"VirtualKeyboardColorForeground", "VirtualKeyboardColorForegroundSelected",
				"VirtualKeyboardColorOutline", "Layout", "KeyCodeMap", "KeyMappings", "SystemProperties"));
		if (backup) {
			// Only fields in our own model, never arbitrary JSON fields or foreign filesystem paths.
			for (java.lang.reflect.Field field : ProfileModel.class.getFields()) {
				if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || java.lang.reflect.Modifier.isTransient(field.getModifiers())) continue;
				com.google.gson.annotations.SerializedName name = field.getAnnotation(com.google.gson.annotations.SerializedName.class);
				allowed.add(name == null ? field.getName() : name.value());
			}
			allowed.remove("Shader");
		}
		for (String key : allowed) if (original.has(key) && !original.get(key).isJsonNull()) merged.add(key, original.get(key));
		ProfileModel profile;
		try { profile = gson.fromJson(merged, ProfileModel.class); }
		catch (RuntimeException e) { throw LibraryTransferFailure.caused(R.string.library_transfer_settings_invalid,"Invalid settings; game was not imported", e); }
		if (profile.screenWidth < 0 || profile.screenWidth > 4096 || profile.screenHeight < 0 || profile.screenHeight > 4096
				|| profile.screenScaleRatio < 1 || profile.screenScaleRatio > 400)
			throw LibraryTransferFailure.of(R.string.library_transfer_settings_invalid,"Unsupported display settings; game was not imported");
		StringBuilder properties = new StringBuilder();
		for (String line : profile.systemProperties.split("[\\r\\n]+")) {
			if (line.contains("file:") || line.contains("content:") || line.contains("/storage/")
					|| line.contains("/sdcard/") || line.startsWith("user.home") || line.startsWith("fileconn.dir.")) {
				notes = context.getString(R.string.library_transfer_settings_paths);
			} else properties.append(line).append('\n');
		}
		profile.systemProperties = properties.toString();
		if (original.has("Shader") && !original.get("Shader").isJsonNull()) notes = context.getString(R.string.library_transfer_settings_paths);
		profile.dir = target;
		if (!backup) profile.keyMappingProfiles = null;
		profile.ensureKeyMappingProfiles();
		if (!backup) profile.touchLayout = null;
		if (BuildConfig.HANDHELD_MODE) {
			profile.showKeyboard = false;
			profile.touchInput = false;
			profile.orientation = 3;
		} else {
			DocumentFile keyboard = find(source, "VirtualKeyboardLayout");
			if (keyboard != null) copyFile(keyboard, new File(target, "VirtualKeyboardLayout"));
		}
		profile.sharedRoot = destination;
        if(!backup || !original.has("sharedSettings")) profile.sharedSettings=false;
        if(!backup || !original.has("physicalSettings")) profile.physicalSettings=false;
        if(backup) ru.playsoftware.j2meloader.config.SharedProfiles.importPortable(profile,destination);
        ru.playsoftware.j2meloader.config.SharedProfiles.resolve(profile,true);
		if (!ProfilesManager.saveConfig(profile)) throw LibraryTransferFailure.of(R.string.library_transfer_storage_failure,"Cannot save imported settings");
		return notes;
	}

	/** Shared file-API data is merged on explicit request; collisions never replace existing files. */
	public String importSharedFiles(Preview preview) throws IOException {
		if (preview.shared == null) return context.getString(R.string.library_transfer_no_shared);
		copied = 0; files = 0;
		int[] counts = new int[2];
		File stage = Files.createTempDirectory(destination.toPath(), ".shared-import-").toFile();
		try {
			copyTree(preview.shared, stage, 0);
			mergeShared(stage, new File(destination, "fs"), counts);
			return context.getString(R.string.library_transfer_shared_count,counts[0],counts[1]);
		} catch (CancellationException | IOException e) {
			throw LibraryTransferFailure.caused(R.string.library_transfer_shared_error,"Shared files: " + counts[0] + " copied, " + counts[1] + " kept; " + e.getMessage(), e, counts[0],counts[1],e);
		} finally { delete(stage); }
	}

	private void mergeShared(File source, File target, int[] counts) throws IOException {
		checkCancelled();
		if (Files.isSymbolicLink(target.toPath())) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Linked destination is not supported");
		if (source.isDirectory()) {
			if (target.exists() && !target.isDirectory()) { counts[1]++; return; }
			mkdir(target);
			File[] children = source.listFiles();
			if (children == null) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot read staged shared files");
			for (File child : children) mergeShared(child, new File(target, child.getName()), counts);
		} else if (target.exists()) counts[1]++;
		else {
			try { Files.move(source.toPath(), target.toPath()); counts[0]++; }
			catch (java.nio.file.FileAlreadyExistsException e) { counts[1]++; }
		}
	}

	private void validateJar(File jar, Descriptor descriptor) throws IOException {
		long size = 0;
		int count = 0;
		boolean classes = false;
		try (ZipFile zip = new ZipFile(jar)) {
			java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
			byte[] buffer = new byte[65536];
			while (entries.hasMoreElements()) {
				checkCancelled();
				ZipEntry entry = entries.nextElement();
				if (++count > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"JAR contains too many entries");
				String name = entry.getName();
				if (name.startsWith("/") || name.contains("\\") || name.contains(":")) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unsafe JAR path");
				for (String part : name.split("/")) if (part.equals("..") || part.equals(".")) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unsafe JAR path");
				classes |= name.endsWith(".class");
				CRC32 crc = new CRC32();
				try (InputStream input = zip.getInputStream(entry)) {
					int n;
					while ((n = input.read(buffer)) != -1) {
						checkCancelled(); size += n; crc.update(buffer, 0, n);
						if (size > MAX_BYTES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"JAR expands beyond 256 MiB");
					}
				}
				if (crc.getValue() != entry.getCrc()) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Corrupt JAR entry");
			}
			String midlet = descriptor.getAttrs().get("MIDlet-1");
			if (!classes || midlet == null) throw LibraryTransferFailure.of(R.string.library_transfer_jar_required,"Original JAR required (missing classes or MIDlet entry)");
			String main = midlet.substring(midlet.lastIndexOf(',') + 1).trim().replace('.', '/') + ".class";
			if (zip.getEntry(main) == null) throw LibraryTransferFailure.of(R.string.library_transfer_jar_required,"Original JAR required (MIDlet class missing)");
		}
	}

	private void copyTree(DocumentFile source, File target, int depth) throws IOException {
		checkCancelled();
		if (!source.isDirectory() || depth > 20) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Unsupported save folder structure");
		mkdir(target);
		for (DocumentFile child : children(source)) {
			checkCancelled(); validName(child.getName());
			if (++files > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Too many files in game data");
			File file = new File(target, child.getName());
			if (child.isDirectory()) copyTree(child, file, depth + 1);
			else copyFile(child, file);
		}
	}

	private void copyFile(DocumentFile source, File target) throws IOException {
		if (source == null || !source.isFile() || !source.canRead()) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Missing or unreadable source file");
		long expected = source.length(), written = 0, modified = source.lastModified();
		try (InputStream in = open(source); FileOutputStream out = new FileOutputStream(target)) {
			byte[] buffer = new byte[65536]; int n;
			while ((n = in.read(buffer)) != -1) {
				checkCancelled(); copied += n; written += n;
				if (copied > MAX_BYTES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Game import exceeds 256 MiB");
				out.write(buffer, 0, n);
			}
			out.getFD().sync();
		}
		if ((expected > 0 && expected != written) || source.length() != expected || source.lastModified() != modified)
			throw LibraryTransferFailure.of(R.string.library_transfer_source_changed,"Source changed during import; close J2ME Loader and retry");
	}

	private String readText(DocumentFile file, int limit) throws IOException {
		if (file == null || !file.isFile()) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Missing library metadata");
		try (InputStream in = open(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			byte[] buffer = new byte[8192]; int n;
			while ((n = in.read(buffer)) != -1) {
				checkCancelled();
				if (out.size() + n > limit) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Metadata too large");
				out.write(buffer, 0, n);
			}
			return new String(out.toByteArray(), StandardCharsets.UTF_8);
		}
	}

	private DocumentFile find(DocumentFile directory, String name) throws IOException {
		for (DocumentFile child : children(directory)) if (name.equals(child.getName())) return child;
		return null;
	}

	private DocumentFile[] children(DocumentFile directory) throws IOException {
		checkCancelled();
		directory = resolve(directory);
		Uri uri = directory.getUri();
		if ("content".equals(uri.getScheme())) {
			try (Cursor cursor = context.getContentResolver().query(uri,
					new String[]{DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
				if (cursor == null || !cursor.moveToFirst()
						|| !DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(0)))
					throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot read source folder");
			} catch (SecurityException error) { throw accessRequired(directory, directory.getName(), error); }
			catch (RuntimeException error) { throw LibraryTransferFailure.caused(R.string.library_transfer_source_access,"Cannot read source folder", error); }
		}
		if (!directory.isDirectory() || !directory.canRead()) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot read source folder");
		if ("file".equals(uri.getScheme())) {
			File file = new File(uri.getPath());
			if (Files.isSymbolicLink(file.toPath()) || file.list() == null) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unreadable or linked source folder");
		}
		DocumentFile[] children = directory.listFiles();
		// DocumentFile swallows provider errors and returns an empty/partial list. Never call that success.
		if ("content".equals(uri.getScheme())) {
			Uri childUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri));
			Map<String, String[]> metadata = new HashMap<>();
			try (Cursor cursor = context.getContentResolver().query(childUri,
					new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
							DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
				if (cursor == null || cursor.getCount() != children.length) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Incomplete folder listing; retry import");
				while (cursor.moveToNext()) metadata.put(cursor.getString(0), new String[]{cursor.getString(1), cursor.getString(2)});
			} catch (SecurityException error) { throw accessRequired(directory, directory.getName(), error); }
			catch (RuntimeException error) { throw LibraryTransferFailure.caused(R.string.library_transfer_source_access,"Cannot enumerate source folder", error); }
			for (int i = 0; i < children.length; i++) {
				DocumentFile child = children[i] = resolve(children[i]);
				String[] info = metadata.get(DocumentsContract.getDocumentId(child.getUri()));
				if (info == null) throw LibraryTransferFailure.of(R.string.library_transfer_source_changed,"Source changed; scan the library again");
				String parentName = folderNames.getOrDefault(documentKey(uri), "");
				folderNames.put(documentKey(child.getUri()), parentName.isEmpty() ? info[1] : parentName + " / " + info[1]);
				try (Cursor cursor = context.getContentResolver().query(child.getUri(),
						new String[]{DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
					if (cursor == null || !cursor.moveToFirst() || cursor.isNull(0)) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot read a source entry");
				} catch (SecurityException error) {
					throw accessRequired(directory, directory.getName(), error);
				} catch (RuntimeException error) { throw LibraryTransferFailure.caused(R.string.library_transfer_source_access,"Cannot read a source entry", error); }
			}
		}
		if (children.length > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Too many source files");
		return children;
	}

	private void checkTree(DocumentFile directory, int depth, int[] count) throws IOException {
		if (depth > 20) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Source folders are nested too deeply");
		for (DocumentFile child : children(directory)) {
			if (++count[0] > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Too many source files");
			if (child.isDirectory()) checkTree(child, depth + 1, count);
		}
	}

	private InputStream open(DocumentFile file) throws IOException {
		Uri uri = file.getUri();
		if ("file".equals(uri.getScheme())) {
			File source = new File(uri.getPath());
			if (Files.isSymbolicLink(source.toPath())) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Symbolic links are not supported");
			return new FileInputStream(source);
		}
		InputStream input = context.getContentResolver().openInputStream(uri);
		if (input == null) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot open source file");
		return input;
	}

	private void checkCancelled() {
		if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException("Import cancelled");
	}

	private static void validName(String name) throws IOException {
		if (name == null || name.isEmpty() || name.equals(".") || name.equals("..")
				|| name.contains("/") || name.contains("\\") || name.contains(":")) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unsafe file name");
	}

	private static void mkdir(File dir) throws IOException {
		if (!dir.isDirectory() && !dir.mkdirs()) throw LibraryTransferFailure.of(R.string.library_transfer_storage_failure,"Cannot create import folder");
	}

	private static void delete(File root) throws IOException {
		if (!root.exists()) return;
		if (Files.isSymbolicLink(root.toPath())) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unexpected link in import folder");
		File[] children = root.listFiles();
		if (children != null) for (File child : children) delete(child);
		if (!root.delete()) throw LibraryTransferFailure.of(R.string.library_transfer_cleanup,"Could not clean up import folder");
	}

	private static boolean hasPublished(File root, String id) {
		for (String dir : new String[]{"data", "configs", "converted"}) if (new File(new File(root, dir), id).exists()) return true;
		return false;
	}

	private static void rollback(File root, String id) throws IOException {
		for (String dir : new String[]{"converted", "configs", "data"}) delete(new File(new File(root, dir), id));
	}

	/** Only transactions with our generated IDs and durable pending marker own published paths. */
	public static synchronized void recover(File root, Catalog catalog) throws IOException {
		File[] stages = new File(root, ".library-import").listFiles();
		if (stages == null) return;
		for (File stage : stages) {
			String id = stage.getName();
			if (active.contains(id)) continue;
			if (!id.matches("import-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) continue;
			File marker = new File(stage, "pending");
			if (marker.isFile()) {
				String target = new String(Files.readAllBytes(marker.toPath()), StandardCharsets.UTF_8);
				if (target.equals("\u0001") || target.equals("1")) target = id;
				if (!target.equals(id) && !target.matches("mophun-[0-9a-f]{64}")) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Invalid import recovery marker");
				if (catalog.byPath(target) == null) rollback(root, target);
			}
			delete(stage);
		}
	}
}
