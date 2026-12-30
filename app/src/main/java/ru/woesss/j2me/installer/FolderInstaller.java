// SPDX-License-Identifier: GPL-3.0-only
package ru.woesss.j2me.installer;

import android.app.Application;
import android.net.Uri;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.catalog.HandheldFormat;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.ConverterException;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.woesss.j2me.jar.Descriptor;

/** One synchronous Java installation. The caller owns the queue, progress and interaction. */
public final class FolderInstaller {
    private FolderInstaller() { }

    public enum Status { INSTALLED, SKIPPED, REVIEW }
    public enum Reason { NONE, ARCHIVE, DESCRIPTOR, DEPENDENCY, CONFLICT, DUPLICATE, UNSUPPORTED, INVALID }

    public static final class Result {
        public final Status status;
        public final Reason reason;
        @Nullable public final AppItem app;

        private Result(Status status, Reason reason, @Nullable AppItem app) {
            this.status = status;
            this.reason = reason;
            this.app = app;
        }
    }

    private static Result review(Reason reason) {
        return new Result(Status.REVIEW, reason, null);
    }

    // Only a review in this library can authorize a retry. Never retain a grant or staged files.
    private static final Map<AppRepository, Map<String, Duplicate>> reviews = new WeakHashMap<>();

    static final class Duplicate {
        final int id, installedId;
        final String path, key, installedPath, fingerprint, packageHash, jadHash;
        @Nullable final Uri pairedJad;

        Duplicate(AppItem pending, AppItem installed, String fingerprint, File source, @Nullable Uri pairedJad,
                  File jad) throws IOException {
            id = pending.getId();
            path = pending.getPathExt();
            key = pending.getSourceKey();
            installedId = installed.getId();
            installedPath = installed.getPathExt();
            this.fingerprint = fingerprint;
            this.pairedJad = pairedJad;
            packageHash = packageHash(source);
            jadHash = pairedJad == null ? null : SourceIdentity.sha256(jad);
        }

        private static String packageHash(File source) throws IOException {
            // The fingerprint already covers the exact JAR. Also bind any outer package.
            return source.getName().endsWith(".jar") ? null : SourceIdentity.sha256(source);
        }

        boolean matchesFiles(File source, File jad) throws IOException {
            return Objects.equals(packageHash, packageHash(source))
                    && (pairedJad == null || jadHash.equals(SourceIdentity.sha256(jad)));
        }
    }

    /**
     * Pass the indexed JAR as source even when a sibling JAD was found. Only the two
     * supplied documents may be opened. A review never grants permission to replace a game.
     */
    @WorkerThread
    public static Result install(Application application, AppRepository repository, Uri source,
                                 @Nullable Uri pairedJad) throws IOException, ConverterException {
        return install(application, repository, source, pairedJad, null);
    }

    /** Retry one reviewed duplicate after explicit consent. Never create or replace a card. */
    @WorkerThread
    public static Result installSeparately(Application application, AppRepository repository, Uri source,
                                           @Nullable Uri pairedJad, int expectedPendingId)
            throws IOException, ConverterException {
        return install(application, repository, source, pairedJad, expectedPendingId);
    }

    private static Result install(Application application, AppRepository repository, Uri source,
                                  @Nullable Uri pairedJad, @Nullable Integer expectedPendingId)
            throws IOException, ConverterException {
        if (Looper.myLooper() == Looper.getMainLooper())
            throw new IllegalStateException("Folder installation requires a worker thread");
        if (!local(source)) return review(Reason.DEPENDENCY);
        Duplicate approved;
        synchronized (reviews) {
            Map<String, Duplicate> pending = reviews.get(repository);
            approved = pending == null ? null : pending.remove(source.toString());
        }
        if (pairedJad != null && !local(pairedJad)) return review(Reason.DEPENDENCY);
        if (expectedPendingId == null) {
            approved = null;
        } else if (approved == null || approved.id != expectedPendingId
                || !Objects.equals(approved.pairedJad, pairedJad)) return review(Reason.CONFLICT);
        String name = HandheldFormat.name(application, source);
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jad") || lower.endsWith(".jam")) return review(Reason.DEPENDENCY);
        boolean archive = lower.endsWith(".zip") || lower.endsWith(".7z");
        if (!archive && !lower.endsWith(".jar") && !lower.endsWith(".kjx")) return review(Reason.UNSUPPORTED);
        if (pairedJad != null && !lower.endsWith(".jar")) return review(Reason.DESCRIPTOR);

        File cache = Files.createTempDirectory(application.getCacheDir().toPath(), "folder-install-").toFile();
        AppInstaller installer = new AppInstaller(source, application, repository, cache);
        try {
            Descriptor jad = null;
            File descriptor = new File(cache, "sibling.jad");
            if (pairedJad != null) {
                try {
                    copy(application, pairedJad, descriptor, 1024 * 1024);
                } catch (FileNotFoundException missing) {
                    return review(Reason.DEPENDENCY);
                }
                try {
                    jad = new Descriptor(descriptor, true);
                } catch (IOException invalid) {
                    return review(Reason.DESCRIPTOR);
                }
                if (!matchesFile(jad.getJarUrl(), name)) return review(Reason.DESCRIPTOR);
            }
            // Do not share FileUtils.getFileForUri's fixed cache filenames with a live dialog.
            File snapshot = new File(cache, "source" + lower.substring(lower.lastIndexOf('.')));
            copy(application, source, snapshot, 512L * 1024 * 1024);
            if (approved != null && !approved.matchesFiles(snapshot, descriptor)) return review(Reason.CONFLICT);
            try {
                int status = installer.loadFolder(snapshot, name, jad);
                if (status != AppInstaller.STATUS_NEW) return result(status, installer);
                Reason reason = validate(new File(installer.getJar()), installer.getNewDescriptor(),
                        installer.getManifest());
                if (reason != Reason.NONE) return review(reason);
            } catch (InterruptedIOException interrupted) {
                throw interrupted;
            } catch (IOException invalid) {
                return review(Reason.INVALID);
            }
            int status = installer.checkFolder(approved);
            if (status == AppInstaller.STATUS_NEW) status = installer.installPrepared();
            if (status == AppInstaller.STATUS_EXISTING_CHOICES && installer.canSeparateFolderCopy()) {
                Duplicate duplicate = new Duplicate(installer.getExistsApp(), installer.getExistingChoices().get(0),
                        installer.folderFingerprint(), snapshot, pairedJad, descriptor);
                synchronized (reviews) {
                    reviews.computeIfAbsent(repository, ignored -> new HashMap<>()).put(source.toString(), duplicate);
                }
            }
            return result(status, installer);
        } finally {
            installer.deleteTemp();
            installer.clearCache();
        }
    }

    private static Result result(int status, AppInstaller installer) {
        switch (status) {
            case AppInstaller.STATUS_SUCCESS:
                return new Result(Status.INSTALLED, Reason.NONE, installer.getExistsApp());
            case AppInstaller.STATUS_EQUAL:
            case AppInstaller.STATUS_REUSED:
                return new Result(Status.SKIPPED, Reason.NONE, installer.getExistsApp());
            case AppInstaller.STATUS_ARCHIVE_CHOICE: return review(Reason.ARCHIVE);
            case AppInstaller.STATUS_EXISTING_CHOICES: return review(Reason.DUPLICATE);
            case AppInstaller.STATUS_NEED_JAD: return review(Reason.DEPENDENCY);
            case AppInstaller.STATUS_UNMATCHED: return review(Reason.DESCRIPTOR);
            case AppInstaller.STATUS_ADDITIONAL_GAME:
            case AppInstaller.STATUS_UNSUPPORTED: return review(Reason.UNSUPPORTED);
            default: return review(Reason.CONFLICT);
        }
    }

    private static boolean local(Uri uri) {
        return uri != null && ("file".equals(uri.getScheme()) || "content".equals(uri.getScheme()));
    }

    private static void copy(Application app, Uri uri, File dest, long limit) throws IOException {
        try (InputStream input = app.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Cannot open game document");
            try (OutputStream output = Files.newOutputStream(dest.toPath())) {
                byte[] buffer = new byte[32768];
                for (int n; (n = input.read(buffer)) != -1; ) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Import cancelled");
                    if ((limit -= n) < 0) throw new IOException("Installer input exceeds size limit");
                    output.write(buffer, 0, n);
                }
            }
        }
    }

    private static boolean matchesFile(String url, String name) {
        Uri reference = Uri.parse(url);
        if (reference.getScheme() != null || reference.getAuthority() != null
                || reference.getQuery() != null || reference.getFragment() != null) return false;
        String path = reference.getPath();
        if (path == null) return false;
        if (path.startsWith("./")) path = path.substring(2);
        return path.indexOf('/') < 0 && path.indexOf('\\') < 0 && path.equalsIgnoreCase(name);
    }

    private static Reason validate(File jar, Descriptor descriptor, Descriptor manifest) throws IOException {
        if (descriptor.getName().isEmpty() || descriptor.getVendor().isEmpty()
                || descriptor.getVersion().isEmpty()) return Reason.INVALID;
        String entry = mainClass(descriptor);
        if (manifest != null) {
            if (!manifest.equals(descriptor) || !manifest.getVersion().equals(descriptor.getVersion())
                    || jar.length() != Integer.parseInt(descriptor.getAttrs().get("MIDlet-Jar-Size")))
                return Reason.DESCRIPTOR;
            String declared = mainClass(manifest);
            if (entry == null) entry = declared;
            else if (declared != null && !entry.equals(declared)) return Reason.DESCRIPTOR;
        }
        if (entry == null || entry.isEmpty() || dependencies(descriptor)
                || manifest != null && dependencies(manifest)) return Reason.DEPENDENCY;
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry main = zip.getEntry(entry.replace('.', '/') + ".class");
            if (main == null || main.isDirectory() || main.getSize() == 0) return Reason.DEPENDENCY;
        }
        return Reason.NONE;
    }

    private static String mainClass(Descriptor descriptor) {
        String entry = descriptor.getAttrs().get("MIDlet-1");
        return entry == null ? null : entry.substring(entry.lastIndexOf(',') + 1).trim();
    }

    private static boolean dependencies(Descriptor descriptor) {
        for (Map.Entry<String, String> attribute : descriptor.getAttrs().entrySet()) {
            String key = attribute.getKey().toLowerCase(Locale.ROOT);
            if ((key.startsWith("midlet-dependency-") || key.startsWith("liblet-dependency-")
                    || key.equals("class-path")) && !attribute.getValue().isEmpty()) return true;
        }
        return false;
    }

    /** An indexed card can already have artwork. A prepared game or any other files need review. */
    static boolean canPromote(File target) throws IOException {
        if (!new File(Config.getAppDir()).getCanonicalFile().equals(target.getCanonicalFile().getParentFile())
                || Files.isSymbolicLink(target.toPath())) return false;
        if (!target.exists()) return true;
        File[] files = target.listFiles();
        if (files == null) return false;
        for (File file : files) {
            if (!file.isFile() || Files.isSymbolicLink(file.toPath())
                    || !Arrays.asList(GameArtwork.FILES).contains(file.getName())) return false;
        }
        return true;
    }

    /** Called under the same lock as indexing. Restore the preview if Room rejects the promotion. */
    static void publish(AppRepository repository, AppItem app, File prepared, File target) throws IOException {
        File preview = null;
        if (target.exists()) {
            if (app.getId() == 0 || !canPromote(target)) throw new IOException("Game destination changed");
            preview = new File(prepared.getPath() + ".preview");
            Files.move(target.toPath(), preview.toPath());
        }
        try {
            Files.move(prepared.toPath(), target.toPath());
            try {
                repository.saveInstalled(app);
            } catch (RuntimeException error) {
                Files.move(target.toPath(), prepared.toPath());
                throw error;
            }
        } catch (IOException | RuntimeException failure) {
            if (preview != null) Files.move(preview.toPath(), target.toPath());
            throw failure;
        }
        if (preview != null) FileUtils.deleteDirectory(preview);
    }
}
