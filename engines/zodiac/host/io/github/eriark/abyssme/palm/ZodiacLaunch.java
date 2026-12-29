// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;

/** Build one runner command and keep its writable card with the game's backup data. */
final class ZodiacLaunch {
    final File directory;
    final List<String> command = new ArrayList<>();

    ZodiacLaunch(File library, File cache, File data, File rom, File game, String entry, boolean portable)
        throws IOException {
        Files.createDirectories(data.toPath());
        directory = portable ? portableData(data.toPath()).toFile() : data;
        String runner = portable ? "libzodiac_portable.so" : "libzodiac_runner.so";
        Collections.addAll(command, new File(library, runner).getPath(), "--headless");
        if (!portable && rom.isFile())
            Collections.addAll(command, "--rom", rom.getPath());
        File ram = new File(directory, "ram");
        Files.createDirectories(ram.toPath());
        Collections.addAll(command, "--ram", ram.getPath());
        if (entry != null) {
            try (ZipFile zip = new ZipFile(game, StandardCharsets.ISO_8859_1)) {
                Files.createDirectories(cache.toPath());
                game = cached(zip, zip.getEntry(entry), cache);
                ZodiacCard.install(zip, new File(directory, "card").toPath());
                for (ZipEntry e : Collections.list(zip.entries())) {
                    if (!e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".pdb"))
                        Collections.addAll(command, "--install", cached(zip, e, cache).getPath());
                }
            }
        }
        command.add(game.getPath());
    }

    private static File cached(ZipFile zip, ZipEntry entry, File cache) throws IOException {
        if (entry == null || entry.isDirectory())
            throw new IOException("Missing Zodiac archive entry");
        String key = UUID.nameUUIDFromBytes(entry.getName().getBytes(StandardCharsets.UTF_8)).toString();
        Path path = new File(cache, key).toPath();
        if (!Files.exists(path))
            ZodiacCard.copy(zip, entry, path);
        return path.toFile();
    }

    private static Path portableData(Path root) throws IOException {
        Path target = root.resolve("portable");
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(target) ||
            Files.isSymbolicLink(target.resolve("card")) || Files.isSymbolicLink(target.resolve("ram")))
            throw new IOException("Check the Zodiac save directory");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
            return target;
        Path old = root.resolve("card");
        Path temp = Files.createTempDirectory(root, ".portable-");
        Path copy = temp.resolve("card");
        try {
            Files.createDirectory(copy);
            if (!Files.notExists(old, LinkOption.NOFOLLOW_LINKS)) {
                Files.walkFileTree(old, new SimpleFileVisitor<Path>() {
                    @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                        throws IOException {
                        Files.createDirectories(copy.resolve(old.relativize(dir)));
                        return FileVisitResult.CONTINUE;
                    }
                    @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                        throws IOException {
                        if (!attrs.isRegularFile())
                            throw new IOException("Unexpected item on Zodiac card");
                        Files.copy(file, copy.resolve(old.relativize(file)), LinkOption.NOFOLLOW_LINKS);
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
            return Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            if (Files.exists(temp))
                Files.walkFileTree(temp, new SimpleFileVisitor<Path>() {
                    @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                        throws IOException {
                        Files.delete(file);
                        return FileVisitResult.CONTINUE;
                    }
                    @Override public FileVisitResult postVisitDirectory(Path dir, IOException error)
                        throws IOException {
                        if (error != null) throw error;
                        Files.delete(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
        }
    }
}
