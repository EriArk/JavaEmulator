// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.FolderPreview;
import ru.playsoftware.j2meloader.catalog.HandheldFormat;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Worker-side inventory and non-interactive routing for one folder scan. */
final class FolderPlatforms {
    static final int OK = 0, REVIEW = 1, UNAVAILABLE = 2, DIRECT = 3, MISSING = 4, ALREADY = 5;

    private final Context application;
    private final Map<Integer, Set<String>> requested = new HashMap<>();
    private final Map<String, ExternalLibrary.Item> installed = new HashMap<>();
    private final Set<Integer> unreadable = new HashSet<>();
    private final Set<Integer> refreshed = new HashSet<>();
    private final Map<Integer, Integer> dependencies = new HashMap<>();

    private FolderPlatforms(Context application) {
        this.application = application;
    }

    static FolderPlatforms inspect(Context application, Collection<FolderPreview> previews) {
        FolderPlatforms result = new FolderPlatforms(application);
        for (FolderPreview item : previews) {
            if (item.kind == FolderPreview.Kind.NATIVE && item.uri != null) {
                result.request(item.platform, SourceIdentity.key(item.uri));
            }
        }
        result.read();
        return result;
    }

    static Set<String> installedForRemoval(Context context, List<AppItem> placeholders) {
        FolderPlatforms result = new FolderPlatforms(context);
        for (AppItem card : placeholders) {
            // Plain Java placeholders have no encoded platform. Avoid probing their app directories.
            if (HandheldFormat.indexedPlatform(card.getPath()) == 0) continue;
            result.request(LibraryQuery.platform(card), source(card));
        }
        result.read();
        return result.installed();
    }

    Set<String> installed() {
        return Collections.unmodifiableSet(installed.keySet());
    }

    private static String source(AppItem card) {
        String key = card.getSourceKey();
        return key == null || key.isEmpty() ? card.getSourceUri() : key;
    }

    // Each of these providers reads both variants from the same package directory.
    static int shelf(int platform) {
        if (platform == 7) return 6;
        if (platform == 84) return 13;
        return platform;
    }

    private void request(int platform, String source) {
        if (platform < 5 || !LibraryNavigation.usesExternalLibrary(platform)
                || source == null || source.isEmpty()) return;
        requested.computeIfAbsent(shelf(platform), ignored -> new HashSet<>())
                .add(SourceIdentity.libraryKey(source));
    }

    private void read() {
        for (int id : requested.keySet()) read(id);
    }

    private void read(int id) {
        Set<String> keys = requested.get(id);
        try {
            for (AppItem card : ExternalLibrary.readPlatform(application, id)) {
                if (!(card instanceof ExternalLibrary.Item)) continue;
                ExternalLibrary.Item game = (ExternalLibrary.Item) card;
                String key = SourceIdentity.libraryKey(source(game));
                if (keys.contains(key) && LibraryQuery.countsAsGame(game.platformId(), game)) {
                    installed.put(key, game);
                }
            }
        } catch (IOException | RuntimeException | LinkageError unavailable) {
            // A missing optional engine must not prevent checking unrelated shelves.
            unreadable.add(id);
        }
    }

    int check(FolderPreview item) {
        return validate(application, item, false);
    }

    private int validate(Context context, FolderPreview item, boolean installing) {
        if (item.kind != FolderPreview.Kind.NATIVE || item.needsReview() || item.uri == null
                || item.archiveEntry != null || item.jarUri != null || item.jadUri != null
                || item.platform <= 0) return REVIEW;
        int id = shelf(item.platform);
        if (!LibraryNavigation.available(item.platform) || unreadable.contains(id)) return UNAVAILABLE;
        String key = SourceIdentity.libraryKey(SourceIdentity.key(item.uri));
        if (!requested.getOrDefault(id, Collections.emptySet()).contains(key)) return REVIEW;
        if (installing && (StoragePaths.moving(context) || !StoragePaths.available(context))) return UNAVAILABLE;
        // Selection can stay open while another import finishes. Refresh each affected
        // shelf once, then add successful installs to the same index as the batch advances.
        if (installing && refreshed.add(id)) {
            read(id);
            if (unreadable.contains(id)) return UNAVAILABLE;
        }
        ExternalLibrary.Item game = installed.get(key);
        if (game != null) {
            return readiness(context, game, installing ? ALREADY : OK);
        }
        if (engine(item.platform, item.displayName) == null) return REVIEW;
        if (installing) return dependency(item.platform, StoragePaths.library(context));
        return dependencies.computeIfAbsent(item.platform,
                platform -> dependency(platform, StoragePaths.library(context)));
    }

    int install(Context app, FolderPreview item) throws IOException {
        int status = validate(app, item, true);
        if (status != OK) return status;
        if (!item.displayName.equals(HandheldFormat.name(app, item.uri))) return REVIEW;
        File root = StoragePaths.library(app);
        String engine = engine(item.platform, item.displayName);
        // Check the package ID as well as the URI, including old cards without a source hash.
        // The provider must repeat this check on its staged copy before publishing.
        String digest;
        try (InputStream input = app.getContentResolver().openInputStream(item.uri)) {
            if (input == null) throw new IOException("Cannot open game document");
            digest = newPackageId(root, engine, input);
        }
        if (digest == null || !item.displayName.equals(HandheldFormat.name(app, item.uri))) return REVIEW;
        if (!root.equals(StoragePaths.library(app)) || StoragePaths.moving(app)
                || !StoragePaths.available(app)) return UNAVAILABLE;
        status = dependency(item.platform, root);
        if (status != OK) return status;
        ExternalLibrary.PackageProvider provider;
        try {
            provider = ExternalLibrary.packageProvider(item.platform);
        } catch (IOException | LinkageError unavailable) {
            return UNAVAILABLE;
        }
        ExternalLibrary.Item game;
        try {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            ExternalLibrary.NewPackage expected = new ExternalLibrary.NewPackage(item.platform,
                    item.displayName, new File(root, engine + "/packages"), digest,
                    () -> item.displayName.equals(HandheldFormat.name(app, item.uri))
                            && root.equals(StoragePaths.library(app)) && !StoragePaths.moving(app)
                            && StoragePaths.available(app) && dependency(item.platform, root) == OK);
            game = provider.installNew(app, item.uri, expected);
        } catch (ExternalLibrary.EntrySelection choice) {
            return REVIEW;
        } catch (LinkageError unavailable) {
            return UNAVAILABLE;
        }
        String key = SourceIdentity.libraryKey(SourceIdentity.key(item.uri));
        if (game == null || game.platformId() != item.platform || !digest.equals(game.getSourceHash())
                || !key.equals(SourceIdentity.libraryKey(source(game)))
                || !LibraryQuery.countsAsGame(item.platform, game)) return REVIEW;
        installed.put(key, game);
        return readiness(app, game, OK);
    }

    private static int readiness(Context app, ExternalLibrary.Item game, int success) {
        try {
            return game.missingSystemFile(app) == null ? success : MISSING;
        } catch (RuntimeException | LinkageError unavailable) {
            return UNAVAILABLE;
        }
    }

    /**
     * Only direct game packages whose provider validates a single target and uses the
     * unchanged document digest as its package ID. Never infer approval from a saved
     * platform choice, a generic archive, a system image or a file picker hint.
     */
    static String engine(int platform, String name) {
        if (name == null) return null;
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return null;
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        switch (platform) {
            case 6: return ext.equals("app") ? "dingoo" : null;
            case 7: return ext.equals("cc") || ext.equals("c2s") || ext.equals("c3s") ? "dingoo" : null;
            case 9:
                // Standalone GXB boots without a BIOS. The provider validates the raw program.
                return BuildConfig.GP32_PROBE && BuildConfig.GP32_PORTABLE && ext.equals("gxb")
                        && name.indexOf('/') < 0 && name.indexOf('\\') < 0 ? "gp32" : null;
            case 10: return ext.equals("sv") ? "supervision" : null;
            case 11: return ext.equals("md1") || ext.equals("md2") || ext.equals("duck") ? "megaduck" : null;
            case 17: return ext.equals("vxp") ? "mre" : null;
            case 27: return ext.equals("pop") ? "pokitto" : null;
            case 35: return ext.equals("wgt") ? "tizen" : null;
            case 37: return ext.equals("mv") ? "microvision" : null;
            case 59: return ext.equals("sgs") ? "gnex" : null;
            case 65: return ext.equals("rpm") ? "sailfish" : null;
            case 66: return ext.equals("xap") ? "wp7" : null;
            case 69: return ext.equals("uf2") ? "picosystem" : null;
            case 70: return ext.equals("app") ? "snowfish" : null;
            case 71: return ext.equals("mrp") ? "mythroad" : null;
            case 72: return ext.equals("cbe") ? "coolbar" : null;
            case 73: return ext.equals("exn") ? "exen" : null;
            case 75: return ext.equals("lav") || ext.equals("pac") ? "lavax" : null;
            case 77: return ext.equals("fls") ? "wqx" : null;
            case 81: return ext.equals("bar") ? "bb10" : null;
            case 85: return ext.equals("g1a") ? "casio" : null;
            case 86: return ext.equals("g3a") ? "prizm" : null;
            case 88: return ext.equals("pep") || ext.equals("mgx") ? "motomagx" : null;
            case 90: return ext.equals("ccgame") ? "zune" : null;
            default: return null;
        }
    }

    static int dependency(int platform, File root) {
        switch (platform) {
            case 59:
                File rom = new File(root, "gnex/system/Kingston-2.12.rom");
                return rom.isFile() && rom.length() > 0 ? OK : MISSING;
            case 73:
                File simulator = new File(root, "exen/system/gensimu.exe");
                // Both ExEn hosts accept this size. Older hosts also allow other font images.
                if (!simulator.isFile() || simulator.length() < 0x54dd0 + 1280) return MISSING;
                return simulator.length() == 405504 ? OK : REVIEW;
            case 77:
                File system = new File(root, "wqx/system/obj_lu.bin");
                return system.isFile() && system.length() == 24 * 1024 * 1024 ? OK : MISSING;
            default: return OK;
        }
    }

    static String newPackageId(File root, String engine, InputStream input) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
        byte[] bytes = new byte[64 * 1024];
        for (int count; (count = input.read(bytes)) != -1;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            digest.update(bytes, 0, count);
        }
        StringBuilder id = new StringBuilder(64);
        for (byte b : digest.digest()) {
            id.append(Character.forDigit((b >>> 4) & 15, 16));
            id.append(Character.forDigit(b & 15, 16));
        }
        File target = new File(root, engine + "/packages/" + id);
        return Files.notExists(target.toPath(), LinkOption.NOFOLLOW_LINKS) ? id.toString() : null;
    }
}
