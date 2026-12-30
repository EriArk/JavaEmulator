// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.graphics.Bitmap;
import android.graphics.ImageDecoder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** Content-addressed thumbnails shared across scans and overlapping tree grants. */
final class FolderPreviewCache {
    static final String PREFIX = ".folder-previews/";
    private static final int MAX_EDGE = 192;
    private static final int MAX_FILES = 4096;
    private static final long MAX_BYTES = 32L << 20;
    private final Path directory;
    private int files;
    private long bytes;
    private static long generation;
    private long countedAt = -1;

    FolderPreviewCache(File appDir) {
        directory = new File(appDir, PREFIX).toPath();
    }

    String store(byte[] encoded) throws IOException {
        Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(encoded)),
                (decoder, info, source) -> {
                    int width = info.getSize().getWidth(), height = info.getSize().getHeight();
                    int edge = Math.max(width, height);
                    if (width <= 0 || height <= 0 || edge > 1024)
                        throw new IllegalArgumentException("Invalid preview dimensions");
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    if (edge > MAX_EDGE) decoder.setTargetSize(Math.max(1, width * MAX_EDGE / edge),
                            Math.max(1, height * MAX_EDGE / edge));
                });
        byte[] png;
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) return null;
            png = output.toByteArray();
        } finally {
            bitmap.recycle();
        }
        GameFolderIndexer.checkCancelled();
        try {
            String name = SourceIdentity.hex(MessageDigest.getInstance("SHA-256").digest(png)) + ".png";
            synchronized (FolderPreviewCache.class) {
                return save(name, png) ? PREFIX + name : null;
            }
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private boolean save(String name, byte[] png) throws IOException {
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return false;
        Path target = directory.resolve(name);
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            // A collision or a changed file must never replace somebody else's artwork.
            return Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                    && Files.size(target) == png.length && Arrays.equals(Files.readAllBytes(target), png);
        }
        // Count once per scan, unless another scan wrote to the cache in the meantime.
        if (countedAt != generation) {
            files = 0;
            bytes = 0;
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory)) {
                for (Path entry : entries) {
                    GameFolderIndexer.checkCancelled();
                    if (++files >= MAX_FILES) break;
                    if (Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) bytes += Files.size(entry);
                    if (bytes >= MAX_BYTES) break;
                }
            }
            countedAt = generation;
        }
        if (files >= MAX_FILES || bytes + png.length > MAX_BYTES) return false;
        Path temp = Files.createTempFile(directory, "icon-", ".tmp");
        try {
            Files.write(temp, png);
            GameFolderIndexer.checkCancelled();
            Files.move(temp, target);
            files++;
            bytes += png.length;
            countedAt = ++generation;
            return true;
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
