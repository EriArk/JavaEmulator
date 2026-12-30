package ru.playsoftware.j2meloader.mophun;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Objects;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;
import ru.playsoftware.j2meloader.appsdb.AppItemDao;
import ru.playsoftware.j2meloader.appsdb.SourceAlias;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.AdditionalGames.FolderReviewException;
import ru.playsoftware.j2meloader.catalog.LibraryImporter;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.woesss.j2me.installer.FolderMophunArchive;

public final class MophunStore {
    public static final String EXECUTABLE = "game.mpn";

    public static String name(Context context, Uri uri) {
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
            } catch (RuntimeException ignored) { }
        }
        String path = uri.getLastPathSegment();
        return path == null ? "Mophun game.mpn" : new File(path).getName();
    }

    public static int model(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("[t300]") || lower.contains("[t310]")) return 0;
        if (lower.contains("[t226]") || lower.contains("[t230]")) return 5;
        return 2;
    }

    public static File directory(File root, String id) throws IOException {
        if (id == null || !id.matches("mophun-[0-9a-f]{64}")) throw new IOException("Invalid game identifier");
        File directory = new File(new File(root, "converted"), id);
        if (Files.isSymbolicLink(directory.toPath())) throw new IOException("Linked game directory is not supported");
        return directory;
    }

    public static JSONObject metadata(File directory) throws IOException {
        File file = new File(directory, AdditionalGames.MANIFEST);
        if (file.length() > 32768 || Files.isSymbolicLink(file.toPath())) throw new IOException("Invalid game metadata");
        try {
            JSONObject meta = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            if (!"mophun".equals(meta.getString("engine")) || meta.getInt("version") != 1
                    || !directory.getName().equals("mophun-" + meta.getString("sha256")))
                throw new IOException("Unrecognized game metadata");
            return meta;
        } catch (org.json.JSONException error) { throw new IOException("Invalid game metadata", error); }
    }

    public static AppItem read(File directory) throws IOException {
        JSONObject meta = metadata(directory);
        File game = new File(directory, EXECUTABLE);
        if (!game.isFile() || Files.isSymbolicLink(game.toPath())) throw new IOException("Mophun executable is missing");
        AppItem item = new AppItem(directory.getName(), meta.optString("title", "Mophun game"), "Unknown", "");
        item.setSourceHash(meta.optString("sha256"));
        item.setSourceKey("mophun:" + item.getSourceHash());
        item.setSourceUri(meta.optString("sourceUri", null));
        GameArtwork.applyPaths(item, directory);
        return item;
    }

    public static AppItem install(Context context, File root, Uri uri) throws Exception {
        return install(context, root, uri, name(context, uri), uri, null, true);
    }

    static AppItem installFolderGame(Context context, File root, Uri source, String name) throws Exception {
        return install(context, root, source, name, source, null, true, true);
    }

    static AppItem installFolderGame(Context context, File root, Uri source, String name, String entry) throws Exception {
        if (entry == null) return installFolderGame(context, root, source, name);
        try (FolderMophunArchive archive = FolderMophunArchive.open(context, source, name, entry)) {
            return install(context, root, Uri.fromFile(archive.game), archive.name, source, entry, true, true);
        }
    }

    static AppItem install(Context context, File root, Uri payload, String name, Uri source,
                           String archiveEntry, boolean single) throws Exception {
        return install(context, root, payload, name, source, archiveEntry, single, false);
    }

    private static AppItem install(Context context, File root, Uri payload, String name, Uri source,
                                   String archiveEntry, boolean single, boolean folder) throws Exception {
        File stagingRoot = new File(root, ".mophun-import");
        if (!stagingRoot.isDirectory() && !stagingRoot.mkdirs()) throw new IOException("Cannot create import directory");
        File stage = Files.createTempDirectory(stagingRoot.toPath(), "stage-").toFile();
        try {
            File game = new File(stage, EXECUTABLE);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = context.getContentResolver().openInputStream(payload);
                 FileOutputStream output = new FileOutputStream(game)) {
                if (input == null) throw new IOException("Cannot open game");
                byte[] buffer = new byte[8192];
                long size = 0;
                for (int read; (read = input.read(buffer)) != -1;) {
                    if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Import cancelled");
                    size += read;
                    if (size > 16 * 1024 * 1024) throw new IOException("Mophun executable exceeds 16 MB");
                    output.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                }
                output.getFD().sync();
            }
            MophunSession.executable(game);
            StringBuilder hash = new StringBuilder();
            for (byte value : digest.digest()) hash.append(String.format(Locale.ROOT, "%02x", value & 255));
            String title = name.replaceFirst("(?i)\\.mpn$", "").replace('_', ' ').trim();
            JSONObject meta = new JSONObject().put("version", 1).put("engine", "mophun")
                    .put("sha256", hash.toString()).put("title", title).put("originalName", name)
                    .put("model", MophunCompatibility.model(hash.toString(), model(name))).put("sourceUri", source.toString())
                    .put("archiveEntry", archiveEntry);
            Files.write(new File(stage, AdditionalGames.MANIFEST).toPath(), meta.toString(2).getBytes(StandardCharsets.UTF_8));
            File destination = directory(root, "mophun-" + hash);
            synchronized (LibraryImporter.class) {
                if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Import cancelled");
                try (AppDatabase db = AppDatabase.open(context, root.getAbsolutePath())) {
                    AppItem existing = db.appItemDao().getByPath(destination.getName());
                    AppItem pending = folder ? checkFolderSource(db.appItemDao(), source, archiveEntry, existing,
                            hash.toString(), title) : null;
                    if (existing != null) {
                        AppItem recovered = read(destination);
                        if (!folder || recovered.getImagePath() != null) existing.setImagePath(recovered.getImagePath());
                        if (!folder || recovered.getCoverPath() != null) existing.setCoverPath(recovered.getCoverPath());
                        saveCatalog(db, existing, source, archiveEntry, single);
                        return existing;
                    }
                    if (destination.exists()) {
                        if (folder) throw new FolderReviewException("An uncatalogued game needs review");
                        AppItem recovered = read(destination);
                        saveCatalog(db, recovered, source, archiveEntry, single);
                        return recovered;
                    }
                    if (!destination.getParentFile().isDirectory() && !destination.getParentFile().mkdirs())
                        throw new IOException("Cannot create game directory");
                    if (pending != null)
                        preserveFolderArt(new File(destination.getParentFile(), pending.getPath()), stage);
                    if (!stage.renameTo(destination)) throw new IOException("Cannot publish imported game");
                    try {
                        AppItem item = read(destination);
                        if (pending != null) {
                            if (pending.getTitle() != null) item.setTitle(pending.getTitle());
                            if (item.getImagePath() == null) item.setImagePath(pending.getImagePath());
                            if (item.getCoverPath() == null) item.setCoverPath(pending.getCoverPath());
                            item.setPlayCount(pending.getPlayCount());
                            item.setLastPlayedAt(pending.getLastPlayedAt());
                        }
                        saveCatalog(db, item, source, archiveEntry, single);
                        return item;
                    } catch (Exception failure) {
                        FileUtils.deleteDirectory(destination);
                        throw failure;
                    }
                }
            }
        } finally {
            if (stage.exists()) FileUtils.deleteDirectory(stage);
        }
    }

    /** A later library scan can discard the old placeholder directory. */
    private static void preserveFolderArt(File preview, File stage) throws IOException {
        if (!preview.isDirectory()) return;
        if (Files.isSymbolicLink(preview.toPath())) throw new FolderReviewException("Linked preview directory");
        for (String art : GameArtwork.FILES) {
            if (Files.isSymbolicLink(new File(preview, art).toPath()))
                throw new FolderReviewException("Linked preview artwork");
        }
        GameArtwork.preserveUserArt(preview, stage);
    }

    /** Under the import lock, check the validated bytes before replacing any source alias. */
    private static AppItem checkFolderSource(AppItemDao dao, Uri source, String entry, AppItem existing,
                                             String hash, String title) throws FolderReviewException {
        if (existing != null && (!"ready".equals(existing.getPreparationState())
                || !hash.equals(existing.getSourceHash()) || !("mophun:" + hash).equals(existing.getSourceKey())))
            throw new FolderReviewException("The installed game needs review");
        String key = SourceIdentity.key(source);
        AppItem pending = dao.getBySourceKey(key);
        if (pending == null) {
            if (entry != null || dao.containsIndexedSource(key, source.toString()))
                requireAlias(dao, key, existing);
            if (entry != null) requireAlias(dao, key + "#" + entry, existing);
            return null;
        }
        if (!"indexed".equals(pending.getPreparationState()) || pending.getPath() == null
                || !pending.getPath().startsWith("pending_") || pending.getPath().contains("/")
                || !source.toString().equals(pending.getSourceUri())
                || pending.getSourceHash() != null && !hash.equals(pending.getSourceHash()))
            throw new FolderReviewException("The indexed game has changed");
        if (entry != null) {
            // The outer card can coexist with aliases left by an earlier interactive choice.
            String prefix = key + "#";
            if (dao.getBySourceKey(prefix + entry) != null)
                throw new FolderReviewException("The archive entry already belongs to another card");
            for (SourceAlias alias : dao.sourceAliases()) {
                if (alias.sourceKey.equals(key) || alias.sourceKey.startsWith(prefix))
                    throw new FolderReviewException("The archive already belongs to another game");
            }
            // Use the game name only if the outer title is still the one recorded by the scan.
            String scanned = dao.indexedTitle(SourceIdentity.libraryKey(key), pending.getSourceUri());
            if (scanned != null && scanned.equals(pending.getTitle())) pending.setTitle(title);
        }
        // A duplicate would retire the placeholder. Never silently discard edits or history.
        if (existing != null && (pending.getImagePath() != null || pending.getCoverPath() != null
                || pending.getPlayCount() != 0 || pending.getLastPlayedAt() != 0
                || !title.equals(pending.getTitle()) && !Objects.equals(existing.getTitle(), pending.getTitle())))
            throw new FolderReviewException("The two library cards need review");
        return pending;
    }

    private static void requireAlias(AppItemDao dao, String key, AppItem existing) throws FolderReviewException {
        AppItem linked = existing == null ? null : dao.getSourceAlias(key, existing.getSourceKey());
        if (linked == null || linked.getId() != existing.getId() || dao.getBySourceKey(key) != null)
            throw new FolderReviewException("The indexed source is missing or has changed");
    }

    /** Replace only the discovered placeholder, never an installed game's data or profile. */
    static void saveCatalog(AppDatabase db, AppItem installed, Uri source) {
        saveCatalog(db, installed, source, null, true);
    }

    static void saveCatalog(AppDatabase db, AppItem installed, Uri source, String entry, boolean single) {
        db.runInTransaction(() -> {
            AppItemDao dao = db.appItemDao();
            String base = SourceIdentity.key(source);
            String key = entry == null ? base : base + "#" + entry;
            AppItem pending = dao.getBySourceKey(single ? base : key);
            if (pending != null && "indexed".equals(pending.getPreparationState())
                    && pending.getPath().startsWith("pending_")) {
                installed.setFavorite(installed.isFavorite() || pending.isFavorite());
                if (installed.getId() == 0) installed.setId(pending.getId());
                else if (pending.getId() != installed.getId()) dao.delete(pending);
            }
            if (installed.getId() == 0) installed.setId((int) dao.insertImported(installed));
            else dao.update(installed);
            // The bytes were validated and hashed before associating another source URI.
            dao.rememberSourceAlias(new SourceAlias(key, "mophun:" + installed.getSourceHash(), installed.getId()));
            if (single && entry != null)
                dao.rememberSourceAlias(new SourceAlias(base, "mophun:" + installed.getSourceHash(), installed.getId()));
        });
    }
}
