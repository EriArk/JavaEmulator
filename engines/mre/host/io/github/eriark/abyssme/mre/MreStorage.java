/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.mre;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;

/** Seed the portable phone's private drives once. Never migrate a CPU state. */
final class MreStorage {
    private MreStorage() {}

    static File prepare(File original, boolean portable) throws IOException {
        Path root = original.toPath();
        Files.createDirectories(root);
        Path target = portable ? root.resolve("portable") : root;
        if (portable && Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
            Path fs = root.resolve("fs");
            if (!Files.notExists(fs, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(fs, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Invalid MRE drive directory");
            Path stage = Files.createTempDirectory(root, ".portable-");
            try {
                long[] newest = {0};
                for (String drive : new String[]{"c", "d", "e"}) {
                    Path from = fs.resolve(drive);
                    Path to = stage.resolve("fs").resolve(drive);
                    Files.createDirectories(to);
                    if (Files.notExists(from, LinkOption.NOFOLLOW_LINKS)) continue;
                    if (!Files.isDirectory(from, LinkOption.NOFOLLOW_LINKS))
                        throw new IOException("Invalid MRE drive " + drive);
                    Files.walkFileTree(from, new SimpleFileVisitor<Path>() {
                        @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                            Files.createDirectories(to.resolve(from.relativize(dir)));
                            return FileVisitResult.CONTINUE;
                        }
                        @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                            if (!attrs.isRegularFile()) throw new IOException("Unsupported item in MRE drive");
                            Files.copy(file, to.resolve(from.relativize(file)), LinkOption.NOFOLLOW_LINKS);
                            long seconds = attrs.lastModifiedTime().toMillis() / 1000;
                            if (seconds <= 0xffffffffL) newest[0] = Math.max(newest[0], seconds);
                            return FileVisitResult.CONTINUE;
                        }
                    });
                }
                // Some games require a later second than their last save. Use the
                // same bounded restart rule as drives_open, even on first import.
                if (newest[0] > 0) Files.write(stage.resolve("fs/.rtc"),
                        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int)newest[0]).array());
                Files.move(stage, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                if (Files.exists(stage)) Files.walkFileTree(stage, new SimpleFileVisitor<Path>() {
                    @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        Files.delete(file);
                        return FileVisitResult.CONTINUE;
                    }
                    @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                        if (error != null) throw error;
                        Files.delete(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        }
        if (portable && (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)
                || Files.isSymbolicLink(target.resolve("fs"))))
            throw new IOException("Check the portable MRE save directory");
        for (String drive : new String[]{"c", "d", "e"})
            Files.createDirectories(target.resolve("fs").resolve(drive));
        return target.toFile();
    }
}
