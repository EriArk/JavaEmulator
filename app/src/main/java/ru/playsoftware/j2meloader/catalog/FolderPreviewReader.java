// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;

import org.apache.commons.compress.MemoryLimitException;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import ru.playsoftware.j2meloader.catalog.FolderPreview.Kind;
import ru.playsoftware.j2meloader.catalog.FolderPreview.Reason;

/** Bounded, read-only probes. The installer owns package validation, conversion and prompts. */
final class FolderPreviewReader {
    private static final int MAX_PACKAGE = 16 << 20;
    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_DESCRIPTOR = 64 << 10;
    private static final int MAX_ICON = 512 << 10;
    private final Context context;
    private final FolderPreviewCache cache;

    static final class Info {
        FolderPreviewManifest metadata;
        String imagePath, archiveEntry;
        Reason reason = Reason.NONE;
    }

    /** Share one bounded provider read with native format detection. Never store this file URI. */
    static final class Source implements AutoCloseable {
        final Uri uri;
        private File file;
        private Reason failure = Reason.NONE;

        Source(Uri uri) { this.uri = uri; }

        Uri detectionUri() { return file == null ? uri : Uri.fromFile(file); }

        String exenTitle(String displayName) throws InterruptedIOException {
            return failure == Reason.NONE ? FolderPreviewReader.exenTitle(file, displayName) : null;
        }

        @Override public void close() {
            if (file != null) file.delete();
        }
    }

    private static final class Limit extends IOException { }

    FolderPreviewReader(Context context, File appDir) {
        this.context = context;
        cache = new FolderPreviewCache(appDir);
    }

    FolderPreviewManifest readJad(Uri uri) throws InterruptedIOException {
        FolderPreviewManifest failed = new FolderPreviewManifest();
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Unavailable descriptor");
            return FolderPreviewManifest.parse(new String(read(in, MAX_DESCRIPTOR), StandardCharsets.UTF_8), true);
        } catch (InterruptedIOException cancelled) {
            throw cancelled;
        } catch (Limit large) {
            failed.reason = Reason.LIMIT;
        } catch (IOException | RuntimeException unavailable) {
            failed.reason = Reason.UNREADABLE;
        }
        GameFolderIndexer.checkCancelled();
        return failed;
    }

    Source open(Uri uri, Kind kind) throws InterruptedIOException {
        return open(uri, kind, "");
    }

    Source open(Uri uri, Kind kind, String displayName) throws InterruptedIOException {
        Source source = new Source(uri);
        if (kind != Kind.JAR && kind != Kind.ZIP && kind != Kind.SEVEN_Z && kind != Kind.KJX
                && !(kind == Kind.NATIVE && displayName.toLowerCase(Locale.ROOT).endsWith(".exn"))) return source;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Unavailable package");
            source.file = stage(in);
        } catch (InterruptedIOException cancelled) {
            source.close();
            throw cancelled;
        } catch (Limit large) {
            source.failure = Reason.LIMIT;
        } catch (IOException | RuntimeException unavailable) {
            source.failure = Reason.UNREADABLE;
        }
        return source;
    }

    /** Only for a loose IPA. Never extract a nested application or stage the full game. */
    void iphone(Uri uri, Info info) throws InterruptedIOException {
        GameFolderIndexer.checkCancelled();
        try (AssetFileDescriptor fd = context.getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (fd == null || fd.getStartOffset() != 0 || fd.getLength() <= 0) return;
            try (FileInputStream in = fd.createInputStream()) {
                FileChannel file = in.getChannel();
                if (file.size() != fd.getLength()) return;
                ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(24);
                if (provider instanceof ExternalLibrary.BundleMetadata) {
                    iphone(file, (ExternalLibrary.BundleMetadata) provider, info);
                }
            }
        } catch (InterruptedIOException cancelled) {
            throw cancelled;
        } catch (IOException | RuntimeException | LinkageError unavailable) {
            // A streaming provider or missing artwork must not prevent installation.
            GameFolderIndexer.checkCancelled();
        }
    }

    private void iphone(FileChannel file, ExternalLibrary.BundleMetadata provider, Info info) throws IOException {
        // Read the central directory, then seek only to the manifest and selected icon.
        try (org.apache.commons.compress.archivers.zip.ZipFile zip =
                     org.apache.commons.compress.archivers.zip.ZipFile.builder()
                             .setSeekableByteChannel(new FolderPreviewChannel(file, 2 << 20, MAX_ENTRIES * 8))
                             .setIgnoreLocalFileHeader(true).get()) {
            Listing listing = new Listing();
            Set<String> files = new HashSet<>();
            ZipArchiveEntry plist = null;
            for (Enumeration<ZipArchiveEntry> entries = zip.getEntries(); entries.hasMoreElements();) {
                ZipArchiveEntry entry = entries.nextElement();
                String name = entry.getName();
                listing.add(name, entry.isDirectory(), entry.getSize());
                if (entry.isDirectory()) continue;
                if (entry.isUnixSymlink() || name.toLowerCase(Locale.ROOT).endsWith(".ipa")) return;
                files.add(name);
                if (!provider.isManifest(name)) continue;
                if (plist != null) return;
                plist = entry;
            }
            if (plist == null) return;
            Properties metadata = new Properties();
            provider.readManifest(plist.getName(), new ByteArrayInputStream(read(zip, plist, MAX_DESCRIPTOR)),
                    files::contains, metadata);
            String title = FolderPreviewManifest.label(metadata.getProperty("title", "").trim());
            if (title.isEmpty()) return;
            info.metadata = new FolderPreviewManifest();
            info.metadata.title = title;
            String version = metadata.getProperty("version", "");
            if (!"IPA".equals(version)) info.metadata.version = FolderPreviewManifest.label(version);
            String path = metadata.getProperty("icon");
            if (files.contains(path)) info.imagePath = cache.store(read(zip, zip.getEntry(path), MAX_ICON));
        }
    }

    private static byte[] read(org.apache.commons.compress.archivers.zip.ZipFile zip, ZipArchiveEntry entry,
                               int limit) throws IOException {
        if (entry == null || entry.getSize() > limit || entry.getCompressedSize() > limit
                || (entry.getMethod() != ZipEntry.STORED && entry.getMethod() != ZipEntry.DEFLATED)
                || !zip.canReadEntryData(entry)) throw new Limit();
        return checked(zip.getInputStream(entry), entry, limit);
    }

    /** Only after native detection has selected ExEn. A title never authorizes installation. */
    static String exenTitle(File staged, String displayName) throws InterruptedIOException {
        GameFolderIndexer.checkCancelled();
        if (staged == null) return null;
        try {
            String lower = displayName.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".exn")) return exenTitle(staged);
            if (lower.endsWith(".zip") && staged.length() <= MAX_PACKAGE) return exenZipTitle(staged);
            return null;
        } catch (InterruptedIOException cancelled) {
            throw cancelled;
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    private static String exenZipTitle(File file) throws IOException {
        try (ZipFile archive = new ZipFile(file)) {
            Listing listing = new Listing();
            ZipEntry image = null;
            for (Enumeration<? extends ZipEntry> entries = archive.entries(); entries.hasMoreElements();) {
                ZipEntry entry = entries.nextElement();
                listing.add(entry.getName(), entry.isDirectory(), entry.getSize());
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".exn")) continue;
                // CartridgeLibrary counts all matching names, even if one has a bad header.
                if (image != null) return null;
                image = entry;
            }
            if (listing.game != null || image == null || image.getSize() > ExenPackage.MAX_BYTES) return null;
            try (CheckedInputStream in = new CheckedInputStream(archive.getInputStream(image), new CRC32())) {
                File game = stage(in, file.getParentFile());
                try {
                    if (game.length() != image.getSize() || in.getChecksum().getValue() != image.getCrc()) return null;
                    return exenTitle(game);
                } finally {
                    game.delete();
                }
            }
        }
    }

    private static String exenTitle(File file) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            String name = ExenPackage.name(in, file.length());
            if (name == null || name.trim().isEmpty()) return null;
            for (int i = 0; i < name.length(); i++) {
                if (Character.isISOControl(name.charAt(i))) return null;
            }
            // Match ExenLibrary.inspectImage without starting the native artwork provider.
            return name.replaceAll("(?<=[a-z])(?=[A-Z])", " ");
        }
    }

    Info inspect(Source source, Kind kind, FolderPreviewManifest jad) throws InterruptedIOException {
        Info info = new Info();
        info.metadata = jad;
        if (kind == Kind.JAD) {
            info.reason = jad.reason == Reason.NONE ? Reason.MISSING_JAR : jad.reason;
            return info;
        }
        if (kind != Kind.JAR && kind != Kind.KJX && kind != Kind.ZIP && kind != Kind.SEVEN_Z) return info;
        if (source.failure != Reason.NONE) {
            info.reason = source.failure;
            return info;
        }
        try {
            if (kind == Kind.JAR) jar(source.file, kind, info);
            else if (kind == Kind.ZIP) zip(source.file, info);
            else if (kind == Kind.SEVEN_Z) seven(source.file, info);
            else try (InputStream in = new FileInputStream(source.file)) {
                game(in, kind, info);
            }
        } catch (InterruptedIOException cancelled) {
            throw cancelled;
        } catch (Limit | MemoryLimitException large) {
            info.reason = Reason.LIMIT;
        } catch (IOException | RuntimeException invalidPackage) {
            info.reason = Reason.CORRUPT;
        }
        GameFolderIndexer.checkCancelled();
        return info;
    }

    private void game(InputStream input, Kind kind, Info info) throws IOException {
        if (kind == Kind.KJX) {
            DataInputStream in = new DataInputStream(input);
            if (in.readUnsignedByte() != 'K' || in.readUnsignedByte() != 'J' || in.readUnsignedByte() != 'X')
                throw new IOException("Missing KJX signature");
            in.readUnsignedByte();
            in.readFully(new byte[in.readUnsignedByte()]);
            byte[] bytes = new byte[in.readUnsignedShort()];
            in.readFully(new byte[in.readUnsignedByte()]);
            in.readFully(bytes);
            String jad = new String(bytes, StandardCharsets.UTF_8);
            if (jad.indexOf('\ufffd') >= 0) jad = new String(bytes, Charset.forName("Windows-31J"));
            info.metadata = FolderPreviewManifest.parse(jad, true);
        }
        File file = stage(input);
        try {
            jar(file, kind, info);
        } finally {
            file.delete();
        }
    }

    private void jar(File file, Kind kind, Info info) throws IOException {
        try (ZipFile jar = new ZipFile(file)) {
            if (jar.size() > MAX_ENTRIES) throw new Limit();
            ZipEntry entry = find(jar, JarFile.MANIFEST_NAME);
            if (entry == null) throw new IOException("Missing JAR manifest");
            String text = new String(read(jar, entry, MAX_DESCRIPTOR), StandardCharsets.UTF_8);
            FolderPreviewManifest manifest = FolderPreviewManifest.parse(text, false);
            FolderPreviewManifest jad = info.metadata;
            info.metadata = manifest;
            info.reason = manifest.reason;
            if (jad != null && jad.conflicts(manifest, kind == Kind.KJX ? jad.jarSize : file.length())) {
                info.reason = Reason.CONFLICT;
                jad = null;
            }
            if (jad != null) {
                if (jad.reason != Reason.NONE) info.reason = jad.reason;
                if (manifest.title.isEmpty()) manifest.title = jad.title;
                if (manifest.author.isEmpty()) manifest.author = jad.author;
                if (manifest.version.isEmpty()) manifest.version = jad.version;
            }
            Set<String> icons = new LinkedHashSet<>();
            if (jad != null) icons.add(jad.icon);
            icons.add(manifest.icon);
            if (jad != null) icons.add(jad.firstIcon);
            icons.add(manifest.firstIcon);
            icons.remove(null);
            for (String icon : icons) {
                GameFolderIndexer.checkCancelled();
                try {
                    ZipEntry image = find(jar, icon);
                    if (image == null || image.isDirectory()) continue;
                    info.imagePath = cache.store(read(jar, image, MAX_ICON));
                    if (info.imagePath != null) break;
                } catch (InterruptedIOException cancelled) {
                    throw cancelled;
                } catch (IOException | RuntimeException invalidArtwork) {
                    // A bad icon or unavailable thumbnail directory must not affect eligibility.
                }
            }
        }
    }

    private static ZipEntry find(ZipFile zip, String name) throws InterruptedIOException {
        ZipEntry match = zip.getEntry(name);
        if (match != null) return match;
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            GameFolderIndexer.checkCancelled();
            ZipEntry entry = entries.nextElement();
            if (!name.equalsIgnoreCase(entry.getName())) continue;
            if (match != null) return null;
            match = entry;
        }
        return match;
    }

    /** Count all installer candidates before looking at any of their contents. */
    private static final class Listing {
        final Set<String> paths = new HashSet<>();
        String game;
        boolean multiple, jad;
        long expanded;

        void add(String name, boolean directory, long size) throws IOException {
            GameFolderIndexer.checkCancelled();
            if (paths.size() >= MAX_ENTRIES || (name != null && name.length() > 1024)) throw new Limit();
            if (name == null || size < 0) throw new IOException("Invalid archive entry");
            String path = name.replace('\\', '/').toLowerCase(Locale.ROOT);
            if (path.isEmpty() || path.startsWith("/") || path.contains(":") || ("/" + path + "/").contains("/../")
                    || !paths.add(path)) throw new IOException("Invalid archive path");
            for (int i = 0; i < path.length(); i++) {
                if (Character.isISOControl(path.charAt(i))) throw new IOException("Invalid archive name");
            }
            if (size > (1L << 30) - expanded) throw new Limit();
            expanded += size;
            if (directory) return;
            Kind kind = FolderPreview.kind(path);
            if (kind == Kind.JAD) jad = true;
            if (kind != Kind.JAR && kind != Kind.MPN && kind != Kind.KJX) return;
            if (game != null) multiple = true;
            game = name;
        }

        boolean select(Info info) {
            if (multiple) info.reason = Reason.AMBIGUOUS;
            else if (game == null) info.reason = jad ? Reason.MISSING_JAR : Reason.UNSUPPORTED;
            else {
                info.archiveEntry = game;
                info.reason = Reason.NONE;
                return true;
            }
            return false;
        }
    }

    private void zip(File file, Info info) throws IOException {
        try (ZipFile archive = new ZipFile(file)) {
            Listing listing = new Listing();
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                listing.add(entry.getName(), entry.isDirectory(), entry.getSize());
            }
            if (!listing.select(info)) return;
            ZipEntry game = archive.getEntry(listing.game);
            if (game.getSize() > MAX_PACKAGE) throw new Limit();
            Kind kind = FolderPreview.kind(listing.game);
            if (kind == Kind.MPN) return;
            if (kind == Kind.JAR && listing.jad) {
                String stem = listing.game.substring(0, listing.game.length() - 4);
                ZipEntry companion = find(archive, stem + ".jad");
                if (companion != null) {
                    String text = new String(read(archive, companion, MAX_DESCRIPTOR), StandardCharsets.UTF_8);
                    FolderPreviewManifest jad = FolderPreviewManifest.parse(text, true);
                    String path = listing.game.replace('\\', '/');
                    String leaf = path.substring(path.lastIndexOf('/') + 1);
                    if (jad.localTarget && leaf.equalsIgnoreCase(jad.jarName)) info.metadata = jad;
                }
            }
            try (CheckedInputStream in = new CheckedInputStream(archive.getInputStream(game), new CRC32())) {
                game(in, kind, info);
                if (in.getChecksum().getValue() != game.getCrc()) info.reason = Reason.CORRUPT;
            }
        }
    }

    private void seven(File file, Info info) throws IOException {
        try (SevenZFile archive = SevenZFile.builder().setFile(file)
                .setMaxMemoryLimitKb(MAX_PACKAGE / 1024).get()) {
            Listing listing = new Listing();
            SevenZArchiveEntry selected = null;
            for (SevenZArchiveEntry entry : archive.getEntries()) {
                listing.add(entry.getName(), entry.isDirectory(), entry.getSize());
                if (entry.getName().equals(listing.game)) selected = entry;
            }
            if (!listing.select(info) || selected == null) return;
            // A solid block can require decoding all the preceding entries.
            if (listing.expanded > MAX_PACKAGE) throw new Limit();
            Kind kind = FolderPreview.kind(listing.game);
            if (kind == Kind.MPN) return;
            try (InputStream in = archive.getInputStream(selected)) {
                game(in, kind, info);
            }
        }
    }

    /** Temporary files permit central-directory reads without inflating unrelated entries. */
    private File stage(InputStream input) throws IOException {
        return stage(input, context.getCacheDir());
    }

    private static File stage(InputStream input, File cacheDir) throws IOException {
        File temp = File.createTempFile("folder-preview-", ".tmp", cacheDir);
        try (OutputStream out = new FileOutputStream(temp)) {
            copy(input, out, MAX_PACKAGE);
            return temp;
        } catch (IOException | RuntimeException error) {
            temp.delete();
            throw error;
        }
    }

    private static byte[] read(ZipFile zip, ZipEntry entry, int limit) throws IOException {
        if (entry.getSize() > limit) throw new Limit();
        return checked(zip.getInputStream(entry), entry, limit);
    }

    private static byte[] checked(InputStream input, ZipEntry entry, int limit) throws IOException {
        try (CheckedInputStream in = new CheckedInputStream(input, new CRC32())) {
            byte[] bytes = read(in, limit);
            if (entry.getSize() != bytes.length || entry.getCrc() != in.getChecksum().getValue())
                throw new IOException("Damaged ZIP entry");
            return bytes;
        }
    }

    private static byte[] read(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy(in, out, limit);
        return out.toByteArray();
    }

    private static void copy(InputStream in, OutputStream out, int limit) throws IOException {
        byte[] buffer = new byte[16384];
        while (true) {
            GameFolderIndexer.checkCancelled();
            int count = in.read(buffer, 0, Math.min(buffer.length, limit + 1));
            if (count == -1) return;
            if (count == 0) throw new IOException("No progress reading source");
            if ((limit -= count) < 0) throw new Limit();
            out.write(buffer, 0, count);
        }
    }
}
