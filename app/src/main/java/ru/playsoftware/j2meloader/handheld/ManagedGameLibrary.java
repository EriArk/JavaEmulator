/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.AtomicFile;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.util.*;
import ru.playsoftware.j2meloader.applist.*;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.NewPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.*;

/** Shared storage, artwork and card actions for file-based handheld packages. */
public abstract class ManagedGameLibrary implements ExternalLibrary.PackageProvider {
    private final String engine;
    private final Class<? extends Activity> activityClass;
    protected ManagedGameLibrary(String engine, Class<? extends Activity> activityClass) {
        this.engine = engine;
        this.activityClass = activityClass;
    }
    protected abstract String inspect(android.content.Context context, File content, String name, Properties info) throws IOException;
    /** Reject unsupported folder requests before opening the document or staging artwork. */
    protected boolean acceptsNewPackage(NewPackage expected) { return true; }
    /** Providers that consult an existing card on reimport can inspect only the staged bytes here. */
    protected String inspectNew(Context context, File content, String name, Properties info) throws IOException {
        return inspect(context, content, name, info);
    }
    protected abstract String platformName(Properties info);
    protected abstract int platformId(Properties info);
    protected abstract String variant(Properties info);
    protected abstract String filename(Properties info);
    protected abstract int firstCardId();
    protected String activityName(Properties info) { return activityClass.getName(); }
    protected void configureProfile(ProfileModel profile) {}

    protected void extractInstalledArt(File game, File directory) throws IOException {}

    protected void extractInstalledArt(Context context, File game, File directory) throws IOException {
        extractInstalledArt(game, directory);
    }

    protected String packageArtMarker() { return "package-art-v2"; }

    private void backfillArt(Context context, File directory, File game) {
        File done = new File(directory, packageArtMarker());
        if (done.isFile()) return;
        try {
            extractInstalledArt(context, game, directory);
            done.createNewFile();
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("ManagedGameLibrary", "Cannot read package artwork", e);
        }
    }

    protected boolean refreshContentOnImport(Properties info) { return false; }
    protected void mergePackage(File stage, File target) throws IOException {}
    protected void updateImport(Properties existing, Properties info) {
        if (info.containsKey("controlLayout")) existing.setProperty("controlLayout", info.getProperty("controlLayout"));
    }
    protected void imported(Context context, String id, Properties info) throws IOException {}

    protected String missingSystemFile(Context context, String id, String format) { return null; }
    protected boolean isSystemImage(String id, Properties info) { return true; }

    protected File root(Context c) { return new File(StoragePaths.library(c), engine + "/packages"); }
    protected static String displayName(Context context, Uri uri) {
        String name = uri.getLastPathSegment();
        if ("content".equals(uri.getScheme())) try (Cursor c = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        }
        return name == null ? "Game" : name;
    }
    @Override public ExternalLibrary.Item install(Context context, Uri uri) throws IOException {
        return importDocument(context, uri, false);
    }

    @Override public final ExternalLibrary.Item installNew(Context context, Uri uri, NewPackage expected) throws IOException {
        if (expected == null || !acceptsNewPackage(expected)) return null;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Could not open game file");
            return installStream(context, expected.displayName, SourceIdentity.key(uri), in, false, expected);
        }
    }

    protected final ExternalLibrary.Item importDocument(Context context, Uri uri, boolean system) throws IOException {
        String name = displayName(context, uri);
        try (InputStream in=context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Could not open game file");
            return installStream(context, name, SourceIdentity.key(uri), in, system, null);
        }
    }
    protected final ExternalLibrary.Item installStream(Context context, String name, String source, InputStream in) throws IOException {
        return installStream(context, name, source, in, false, null);
    }
    final ExternalLibrary.Item installStream(Context context, String name, String source, InputStream in,
                                            boolean system, NewPackage expected) throws IOException {
        File root = root(context);
        if (expected != null && !expected.packages.equals(root)) return null;
        Files.createDirectories(root.toPath());
        File tmp = Files.createTempDirectory(root.toPath(), ".import-").toFile();
        try {
            File content = new File(tmp,"import");
            String sourceHash = SourceIdentity.copyAndHash(in, content);
            if (expected != null && (!expected.sha256.equals(sourceHash)
                    || !canInstall(context, expected))) return null;
            Properties info = new Properties();
            if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                try { GameArtwork.extractArchive(content, tmp, null, false); }
                catch (IOException | IllegalArgumentException e) { android.util.Log.d("ManagedGameLibrary", "Archive artwork unavailable", e); }
            }
            String id = expected == null ? inspect(context, content, name, info)
                    : inspectNew(context, content, name, info);
            if (expected != null && (!expected.sha256.equals(id) || platformId(info) != expected.platform
                    || !Files.notExists(new File(root, id).toPath(), LinkOption.NOFOLLOW_LINKS))) return null;
            if (system && !isSystemImage(id, info))
                throw new IOException(context.getString(ru.playsoftware.j2meloader.R.string.setup_wrong_system));
            info.setProperty("source",source);
            info.setProperty("archiveSha256",sourceHash);
            File dir = new File(root, id);
            File game = new File(dir, filename(info));
            boolean refresh = expected == null && refreshContentOnImport(info) && new File(dir, "card.properties").isFile();
            if (expected == null && (game.isFile() || refresh)) {
                if (refresh) Files.move(content.toPath(), game.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                mergePackage(tmp, dir);
                Properties existing = load(dir);
                existing.setProperty("source",source);
                if (refresh || (!sourceHash.equals(existing.getProperty("archiveSha256"))
                        && game.length() == content.length() && SourceIdentity.sha256(game).equals(SourceIdentity.sha256(content)))) {
                    existing.setProperty("archiveSha256",sourceHash);
                }
                updateImport(existing, info);
                store(dir,existing);
                for (String art : new String[]{"cover.png", "icon.png"}) {
                    File found = new File(tmp, art);
                    if (found.isFile()) Files.move(found.toPath(), new File(dir, art).toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                imported(context, id, existing);
                return new Card(dir,existing,stableId(context,id));
            }
            int dot = name.lastIndexOf('.');
            if (!info.containsKey("title")) info.setProperty("title", dot > 0 ? name.substring(0,dot) : name);
            Files.move(content.toPath(), new File(tmp, filename(info)).toPath());
            store(tmp, info);
            if (expected != null) {
                if (!canInstall(context, expected) || !publishNew(tmp, dir)) return null;
            } else if (!tmp.renameTo(dir) && !game.isFile()) throw new IOException("Cannot install game");
            imported(context, id, info);
            backfillArt(context, dir, game);
            return new Card(dir,load(dir),stableId(context,id));
        } finally {
            if (tmp.exists()) removeTree(tmp);
        }
    }

    private boolean canInstall(Context context, NewPackage expected) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        return expected.isCurrent.getAsBoolean() && expected.packages.equals(root(context))
                && Files.notExists(new File(expected.packages, expected.sha256).toPath(), LinkOption.NOFOLLOW_LINKS);
    }

    static boolean publishNew(File stage, File target) throws IOException {
        // A directory rename can replace an empty directory created after the last check.
        // Claim the name exclusively and make the card visible only after all its files.
        File[] files = stage.listFiles();
        if (files == null) throw new IOException("Cannot read staged package");
        try {
            Files.createDirectory(target.toPath());
        } catch (FileAlreadyExistsException occupied) {
            return false;
        }
        for (File file : files) {
            if (!file.getName().equals("card.properties"))
                Files.move(file.toPath(), new File(target, file.getName()).toPath());
        }
        Files.move(new File(stage, "card.properties").toPath(), new File(target, "card.properties").toPath());
        return true;
    }

    protected static void removeTree(File file) throws IOException {
        if (!Files.isSymbolicLink(file.toPath()) && file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("Cannot read package directory");
            for (File child : children) removeTree(child);
        }
        Files.delete(file.toPath());
    }
    protected static Properties load(File dir) throws IOException {
        Properties p = new Properties();
        try (InputStream in = new AtomicFile(new File(dir,"card.properties")).openRead()) { p.load(in); }
        return p;
    }
    protected static void store(File dir, Properties p) throws IOException {
        AtomicFile file = new AtomicFile(new File(dir,"card.properties"));
        FileOutputStream out = file.startWrite();
        try { p.store(out,null); file.finishWrite(out); }
        catch (IOException e) { file.failWrite(out); throw e; }
    }
    @Override public List<AppItem> read(Context c) throws IOException {
        List<AppItem> games = new ArrayList<>();
        File[] dirs = root(c).listFiles();
        if (dirs != null) for (File dir : dirs) {
            if (!dir.getName().matches("[a-f0-9]{64}")) continue;
            try {
                Properties info = load(dir);
                File game = new File(dir, filename(info));
                if (game.isFile()) {
                    backfillArt(c, dir, game);
                    games.add(new Card(dir, info, stableId(c,dir.getName())));
                }
            } catch (IOException | IllegalArgumentException e) {
                android.util.Log.w("ManagedGameLibrary","Cannot read card " + dir.getName(),e);
            }
        }
        return games;
    }
    /** Return the fingerprint of the actual imported artifact only when the provider retains it. */
    protected String archiveDigest(File directory, Properties properties) { return properties.getProperty("archiveSha256"); }

    private int stableId(Context c, String hash) {
        synchronized (ManagedGameLibrary.class) {
            android.content.SharedPreferences ids = c.getSharedPreferences(engine + "-card-ids", Context.MODE_PRIVATE);
            if (ids.contains(hash)) return ids.getInt(hash,0);
            int next = ids.getInt("next",firstCardId());
            ids.edit().putInt(hash,next).putInt("next",next+1).apply();
            return next;
        }
    }

    private final class Card extends ExternalLibrary.Item {
        private final File dir;
        private final int platform;
        private final String importedTitle, controls, activityName, format;
        Card(File dir, Properties p, int id) {
            super(engine + "/" + dir.getName(), p.getProperty("title"), platformName(p), variant(p));
            format = p.getProperty("format", "");
            activityName = activityName(p);
            controls = p.getProperty("controlLayout", engine);
            importedTitle = p.getProperty("importedTitle", getTitle());
            platform = ManagedGameLibrary.this.platformId(p);
            this.dir=dir; setSourceHash(archiveDigest(dir, p)); setId(id); setSourceKey(p.getProperty("source"));
            setLastPlayedAt(Long.parseLong(p.getProperty("last","0")));
            setPlayCount(Integer.parseInt(p.getProperty("count","0")));
            setFavorite(Boolean.parseBoolean(p.getProperty("favorite","false")));
        }
        @Override public String archiveTitle() { return importedTitle; }
        @Override public int platformId() { return platform; }
        @Override public String missingSystemFile(Context context) {
            return ManagedGameLibrary.this.missingSystemFile(context, dir.getName(), format);
        }
        @Override public void launch(Activity activity, boolean settings) {
            if (!settings && ru.playsoftware.j2meloader.applist.SetupDialog.offer(activity, this)) return;
            start(activity, settings, false);
        }
        @Override public void launchTrial(Activity activity) {
            if (missingSystemFile(activity) != null) throw new IllegalStateException("System file missing");
            start(activity, false, true);
        }
        private void start(Activity activity, boolean settings, boolean trial) {
            if (!settings) {
                try {
                    Properties p=load(dir);
                    p.setProperty("last",Long.toString(System.currentTimeMillis()));
                    p.setProperty("count",Integer.toString(Integer.parseInt(p.getProperty("count","0")) + 1));
                    store(dir,p);
                } catch(IOException e) { android.util.Log.w("ManagedGameLibrary","Cannot save play history",e); }
            }
            activity.startActivity(new Intent().setClassName(activity,activityName)
                    .putExtra("settings_trial", trial)
                    .putExtra("artworkEngine", engine).putExtra("installed",dir.getName()).putExtra("title",getTitle()));
        }
        @Override public void favorite() {
            try {
                Properties p=load(dir); boolean favorite=!isFavorite();
                p.setProperty("favorite",Boolean.toString(favorite)); store(dir,p); setFavorite(favorite);
            } catch(IOException e) { android.util.Log.w("ManagedGameLibrary","Cannot save favorite",e); }
        }
        @Override public void rename(String title) throws IOException {
            Properties p=load(dir); p.setProperty("importedTitle",importedTitle); p.setProperty("title",title); store(dir,p); setTitle(title);
        }
        @Override public File getArtworkDirectory() { return dir; }
        private String artwork(String... names) {
            for (String name : names) {
                File f = new File(dir, name);
                if (f.isFile()) return f.getPath();
            }
            return null;
        }
        @Override public String getImagePathExt() { return artwork(GameArtwork.USER_ICON, "icon.png", "cover.png", "preview.png"); }
        @Override public String getCoverPathExt() { return artwork(GameArtwork.USER_COVER, "cover.png", "preview.png"); }
        @Override public boolean supportsGameSettings() { return true; }
        @Override public ProfileModel loadGameSettings() throws IOException {
            File config=new File(Config.getConfigsDir(),engine + "-" + dir.getName());
            ProfileModel profile=ProfilesManager.loadGameConfig(config);
            ru.playsoftware.j2meloader.config.SharedProfiles.bindControls(profile, ru.playsoftware.j2meloader.input.PlatformControls.forEngine(controls));
            configureProfile(profile);
            return profile;
        }
        @Override public void removePackage() throws IOException {
            removeTree(dir);
        }
    }
}
