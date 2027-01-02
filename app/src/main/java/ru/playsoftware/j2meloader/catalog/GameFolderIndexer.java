/*
 * Copyright 2026
 * Licensed under the Apache License, Version 2.0
 */

package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.FolderPreview.Kind;
import ru.playsoftware.j2meloader.catalog.FolderPreview.Reason;
import ru.playsoftware.j2meloader.config.Config;

public final class GameFolderIndexer {
	private static final int MAX_DEPTH = 8;
	private static final int MAX_ITEMS = 10000;
	private static final String[] COLUMNS = {
			DocumentsContract.Document.COLUMN_DOCUMENT_ID,
			DocumentsContract.Document.COLUMN_DISPLAY_NAME,
			DocumentsContract.Document.COLUMN_MIME_TYPE
	};

	/** Called synchronously on the scan thread. Counts include unsupported documents visited. */
	public interface Progress {
		void onProgress(int visited, int found, String displayName);
	}

	public static final class Result {
		public final List<AppItem> games = new ArrayList<>();
		/** Indexed by the exact AppItem source key, retaining the tree grant used for access. */
		public final Map<String, FolderPreview> previews = new LinkedHashMap<>();
		public int skippedFolders;
		public boolean limited;
		private int visited;

		public String summary(Context context, int added) {
			String text = context.getString(R.string.folders_scan_summary, added, games.size() - added);
			if (games.isEmpty()) text = context.getString(R.string.folders_no_games);
			if (skippedFolders > 0) text += "\n" + context.getResources().getQuantityString(
					R.plurals.folders_unreadable, skippedFolders, skippedFolders);
			if (limited) text += "\n" + context.getString(R.string.folders_scan_limit);
			return text;
		}
	}

	private static final class Entry {
		final String id, name, mime;
		FolderPreviewManifest jad;
		boolean paired;
		Entry(String id, String name, String mime) { this.id = id; this.name = name; this.mime = mime; }
		boolean directory() { return DocumentsContract.Document.MIME_TYPE_DIR.equals(mime); }
		Uri uri(Uri tree) { return DocumentsContract.buildDocumentUriUsingTree(tree, id); }
		String stem() {
			int dot = name.lastIndexOf('.');
			return dot < 0 ? name : name.substring(0, dot);
		}
	}

	private static final class Pair {
		Entry jar, jad;
		Reason reason = Reason.NONE;
	}

	private final Context context;
	private final Uri tree;
	private final Progress progress;
	private final FolderPreviewReader reader;
	private final Result result = new Result();
	private final Set<String> directories = new HashSet<>();

	private GameFolderIndexer(Context context, Uri tree, Progress progress, File appDir) {
		this.context = context;
		this.tree = tree;
		this.progress = progress;
		reader = new FolderPreviewReader(context, appDir);
	}

	public static synchronized void rememberFolder(Context context, Uri uri) {
		android.content.SharedPreferences preferences = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
		Set<String> folders = new HashSet<>(preferences.getStringSet("pref_game_folders", java.util.Collections.emptySet()));
		folders.add(uri.toString());
		preferences.edit().putStringSet("pref_game_folders", folders).apply();
	}

	public static Result scan(Context context, Uri treeUri) throws IOException {
		return scan(context, treeUri, null);
	}

	public static Result scan(Context context, Uri treeUri, Progress progress) throws IOException {
		return scan(context, treeUri, progress, new File(Config.getAppDir()));
	}

	static Result scan(Context context, Uri treeUri, Progress progress, File appDir) throws IOException {
		GameFolderIndexer indexer = new GameFolderIndexer(context, treeUri, progress, appDir);
		try {
			indexer.scanDirectory(DocumentsContract.getTreeDocumentId(treeUri), 0);
		} catch (SecurityException | IllegalArgumentException error) {
			throw new IOException(context.getString(R.string.folders_access_required), error);
		}
		checkCancelled();
		return indexer.result;
	}

	private void scanDirectory(String id, int depth) throws IOException {
		checkCancelled();
		if (!directories.add(id)) return;
		if (depth > MAX_DEPTH || result.visited >= MAX_ITEMS) {
			result.limited = true;
			return;
		}
		List<Entry> entries = new ArrayList<>();
		Set<String> listed = new HashSet<>();
		Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
		// DocumentFile.listFiles() hides provider failures as empty folders. Keep them visible.
		try (Cursor cursor = context.getContentResolver().query(children, COLUMNS, null, null, null)) {
			if (cursor == null) throw new IOException(context.getString(R.string.folders_provider_empty));
			while (cursor.moveToNext()) {
				checkCancelled();
				if (result.visited >= MAX_ITEMS) { result.limited = true; break; }
				result.visited++;
				String childId = cursor.getString(0);
				String name = cursor.getString(1);
				if (childId != null && listed.add(childId)) entries.add(new Entry(childId, name, cursor.getString(2)));
				if (progress != null && result.visited % 64 == 0)
					progress.onProgress(result.visited, result.games.size(), name == null ? "" : name);
			}
			if (cursor.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING, false)) {
				throw new IOException(context.getString(R.string.folders_provider_loading));
			}
		} catch (InterruptedIOException cancelled) {
			throw cancelled;
		} catch (RuntimeException | IOException error) {
			if (depth == 0) throw new IOException(context.getString(R.string.folders_read_failed,
					error instanceof IOException ? error.getMessage() : context.getString(R.string.folders_retry_provider)), error);
			result.skippedFolders++;
			return;
		}
		indexFiles(entries);
		for (Entry entry : entries) {
			if (entry.directory()) scanDirectory(entry.id, depth + 1);
		}
	}

	private void indexFiles(List<Entry> entries) throws IOException {
		Set<String> jams = new HashSet<>();
		Map<String, Pair> jars = new HashMap<>();
		for (Entry entry : entries) {
			checkCancelled();
			if (entry.directory() || entry.name == null) continue;
			String name = entry.name.toLowerCase(Locale.ROOT);
			if (BuildConfig.DOJA_PROBE && name.endsWith(".jam"))
				jams.add(entry.stem().toLowerCase(Locale.ROOT));
			if (name.endsWith(".jar")) {
				Pair pair = jars.computeIfAbsent(name, ignored -> new Pair());
				if (pair.jar != null) pair.reason = Reason.AMBIGUOUS;
				pair.jar = entry;
			}
		}
		// Pair only within this provider directory. The order of a cursor is not significant.
		for (Entry entry : entries) {
			checkCancelled();
			if (entry.directory() || entry.name == null || !entry.name.toLowerCase(Locale.ROOT).endsWith(".jad")) continue;
			entry.jad = reader.readJad(entry.uri(tree));
			Pair pair = jars.get(entry.stem().toLowerCase(Locale.ROOT) + ".jar");
			String target = entry.jad.jarName;
			if (pair == null && target != null && entry.jad.localTarget) {
				pair = jars.get(target.toLowerCase(Locale.ROOT));
				if (pair != null && jams.contains(pair.jar.stem().toLowerCase(Locale.ROOT))) continue;
			}
			if (pair == null) continue;
			entry.paired = true;
			if (pair.jad != null) pair.reason = Reason.AMBIGUOUS;
			if (pair.reason == Reason.NONE && target != null
					&& (!entry.jad.localTarget || !target.equalsIgnoreCase(pair.jar.name)))
				pair.reason = Reason.CONFLICT;
			pair.jad = entry;
		}
		for (Entry entry : entries) {
			checkCancelled();
			String name = entry.name;
			if (entry.directory() || entry.paired || name == null || !isSupported(name)) continue;
			Kind kind = FolderPreview.kind(name);
			String stem = entry.stem().toLowerCase(Locale.ROOT);
			if (kind == Kind.JAR && jams.contains(stem)) continue;
			Pair pair = kind == Kind.JAR || kind == Kind.JAM ? jars.get(stem + ".jar") : null;
			Uri uri = entry.uri(tree);
			String key = SourceIdentity.key(uri);
			if (result.previews.containsKey(key)) continue;
			try (FolderPreviewReader.Source source = reader.open(uri, kind, name)) {
				checkCancelled();
				index(entry, kind, pair, source, key);
			}
		}
	}

	private void index(Entry entry, Kind kind, Pair pair, FolderPreviewReader.Source source,
			String sourceKey) throws IOException {
		String name = entry.name;
		Uri uri = source.uri;
		int platform = BuildConfig.EZPLUS_PROBE && EzplusPackages.isKjx(name) ? EzplusPackages.SHELF : 0;
		Reason reason = Reason.NONE;
		if (kind == Kind.JAM) {
			try {
				platform = DojaPackages.indexedShelf(context, uri);
			} catch (InterruptedIOException cancelled) {
				throw cancelled;
			} catch (IOException | RuntimeException unavailable) {
				platform = DojaPackages.SHELF;
				reason = Reason.UNREADABLE;
			}
		}
		if (HandheldFormat.candidate(name)) {
			Set<Integer> detected;
			try {
				detected = HandheldFormat.detect(context, source.detectionUri(), name);
			} catch (InterruptedIOException cancelled) {
				throw cancelled;
			} catch (IOException | RuntimeException unsupported) {
				detected = java.util.Collections.emptySet();
			}
			checkCancelled();
			if (detected.size() == 1) platform = detected.iterator().next();
			if ((detected.contains(13) && detected.contains(84)) || (detected.contains(25) && detected.contains(26))
					|| (detected.contains(B2gManifest.FIREFOX) && detected.contains(B2gManifest.KAIOS))) {
				int chosen = HandheldFormat.remembered(context, uri);
				if (detected.contains(chosen)) platform = chosen;
			}
			if (detected.isEmpty() && !isLegacyFormat(name)) return;
			if (detected.size() > 1 && platform == 0) reason = Reason.AMBIGUOUS;
			if (platform != 0 && detected.contains(platform)) kind = Kind.NATIVE;
		}
		Uri jarUri = kind == Kind.JAR ? uri : null;
		Uri jadUri = kind == Kind.JAD ? uri : null;
		FolderPreviewManifest jad = entry.jad;
		if (kind == Kind.JAM && pair != null && pair.reason != Reason.AMBIGUOUS) jarUri = pair.jar.uri(tree);
		if (kind == Kind.JAR && pair != null) {
			if (pair.reason != Reason.NONE) reason = pair.reason;
			if (pair.jad != null && pair.reason != Reason.AMBIGUOUS) {
				jadUri = pair.jad.uri(tree);
				if (pair.reason == Reason.NONE) jad = pair.jad.jad;
			}
		}
		FolderPreviewReader.Info info = reason == Reason.AMBIGUOUS && kind == Kind.ZIP
				? new FolderPreviewReader.Info() : reader.inspect(source, kind, jad);
		checkCancelled();
		if (reason == Reason.NONE) reason = info.reason;
		String title = entry.stem().replace('_', ' ').trim();
		String author = "", version = "";
		if (kind == Kind.NATIVE && platform == 73) {
			String exenTitle = source.exenTitle(name);
			if (exenTitle != null) title = exenTitle;
		}
		if (kind == Kind.NATIVE && platform == 24 && name.toLowerCase(Locale.ROOT).endsWith(".ipa")) {
			reader.iphone(uri, info);
		}
		if (info.metadata != null) {
			if (!info.metadata.title.isEmpty()) title = info.metadata.title;
			author = info.metadata.author;
			version = info.metadata.version;
		}
		AppItem item = new AppItem("pending_" + (platform == 0 ? "" : platform + "_") + SourceIdentity.shortId(sourceKey),
				title.isEmpty() ? name : title, author, version);
		item.setSourceUri(uri.toString());
		item.setSourceKey(sourceKey);
		item.setPreparationState("indexed");
		item.setImagePath(info.imagePath);
		result.games.add(item);
		result.previews.put(sourceKey, new FolderPreview(name, uri, jarUri, jadUri, info.archiveEntry, kind, reason, platform));
		if (progress != null) progress.onProgress(result.visited, result.games.size(), name);
	}

	static void checkCancelled() throws InterruptedIOException {
		if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Folder scan cancelled");
	}

	static boolean isSupported(String name) {
		return isLegacyFormat(name) || HandheldFormat.candidate(name);
	}

	private static boolean isLegacyFormat(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return BuildConfig.DOJA_PROBE && lower.endsWith(".jam") || lower.endsWith(".jar") || lower.endsWith(".jad") || lower.endsWith(".kjx")
				|| lower.endsWith(".mpn") || lower.endsWith(".zip") || lower.endsWith(".7z");
	}
}
