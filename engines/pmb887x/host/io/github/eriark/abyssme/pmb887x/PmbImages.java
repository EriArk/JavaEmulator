// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SiemensFlash;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** The fullflash alone identifies a card. ROMs are immutable package inputs. */
final class PmbImages {
    private static final String[] REGIONS = {".cfi-otp0", ".cfi-otp1", ".cfi-efa"};

    private PmbImages() {}

    static String board(String model) {
        return "C1F0".equals(model) ? "siemens-el71" : "siemens-" + model.toLowerCase(Locale.ROOT);
    }

    private static Map<String, Integer> files(Properties profiles, String board) throws IOException {
        Map<String, Integer> files = new LinkedHashMap<>();
        switch (profiles.getProperty(board, "")) {
            case "8875-5-0602":
                files.put("pmb8875-r5.brom", 8192);
                files.put("0602.prom", 163840);
                files.put("0602.drom", 98304);
                break;
            case "8876-16-0801":
                files.put("pmb8876-r16.brom", 32768);
                files.put("0801.prom", 262144);
                files.put("0801.drom", 163840);
                break;
            default:
                throw new IOException("No portable ROM profile for " + board);
        }
        return files;
    }

    private static IOException required(Map<String, Integer> files) {
        return new IOException("Reimport the phone ZIP with the fullflash and matching files named " +
                "<fullflash>." + String.join(", <fullflash>.", files.keySet()));
    }

    // ZipFile exposes the declared length. Enforce the actual length as well.
    private static void extract(ZipFile zip, ZipEntry entry, Path path, long size) throws IOException {
        if (entry.getSize() != size) throw new IOException("Wrong file size for " + path.getFileName());
        try (InputStream in = zip.getInputStream(entry);
             OutputStream out = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
            byte[] block = new byte[32768];
            while (size > 0) {
                int n = in.read(block, 0, (int) Math.min(block.length, size));
                if (n <= 0) throw new IOException("Incomplete Siemens file");
                out.write(block, 0, n);
                size -= n;
            }
            if (in.read() != -1) throw new IOException("Oversized Siemens file");
        }
    }

    static void unpack(File archive, Properties profiles) throws IOException {
        Path image = archive.toPath().resolveSibling("unpacked.bin");
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry selected = null;
            String model = null;
            Map<String, ZipEntry> sides = new HashMap<>();
            for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
                ZipEntry entry = it.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (!name.toLowerCase(Locale.ROOT).endsWith(".bin")) {
                    if ((name.contains(".cfi-") || (profiles != null && name.endsWith("rom"))) &&
                            sides.put(name, entry) != null)
                        throw new IOException("Duplicate Siemens companion file");
                    continue;
                }
                if (entry.getSize() < (8L << 20) || entry.getSize() > (256L << 20)) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    String candidate = SiemensFlash.model(in, entry.getSize());
                    if (candidate == null) continue;
                    if (selected != null) throw new IOException("Choose one phone image per archive");
                    selected = entry;
                    model = candidate;
                }
            }
            if (selected == null) throw new IOException("No Siemens fullflash found in the ZIP");
            String prefix = selected.getName();
            if (profiles != null) {
                Map<String, Integer> expected = files(profiles, board(model));
                Path dir = image.resolveSibling("roms");
                // Allow a bare card now and a matching ZIP on a later import.
                boolean supplied = false;
                for (String name : sides.keySet()) {
                    if (!name.startsWith(prefix + ".")) continue;
                    String suffix = name.substring(prefix.length() + 1);
                    if (suffix.endsWith(".brom") || suffix.endsWith(".prom") || suffix.endsWith(".drom")) {
                        if (!expected.containsKey(suffix)) throw required(expected);
                        supplied = true;
                    }
                }
                if (supplied) {
                    Files.createDirectory(dir);
                    for (String name : expected.keySet()) {
                        ZipEntry part = sides.get(prefix + "." + name);
                        if (part == null) throw required(expected);
                        extract(zip, part, dir.resolve(name), expected.get(name));
                    }
                }
            }
            for (String suffix : REGIONS) {
                ZipEntry side = sides.get(prefix + suffix);
                if (side == null) continue;
                if (side.getSize() <= 0 || side.getSize() > 131072) throw new IOException("Invalid flash sidecar");
                extract(zip, side, image.resolveSibling("original.bin" + suffix), side.getSize());
            }
            extract(zip, selected, image, selected.getSize());
        }
        Files.move(image, archive.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    static void merge(File stage, File target) throws IOException {
        Path incoming = stage.toPath().resolve("roms");
        Path installed = target.toPath().resolve("roms");
        if (Files.isDirectory(incoming, NOFOLLOW_LINKS)) {
            if (!Files.exists(installed, NOFOLLOW_LINKS)) {
                Files.move(incoming, installed);
            } else {
                // Do not silently combine revisions or switch ROMs under a live session.
                if (!Files.isDirectory(installed, NOFOLLOW_LINKS)) throw new IOException("Invalid ROM directory");
                try (DirectoryStream<Path> parts = Files.newDirectoryStream(incoming)) {
                    for (Path part : parts) {
                        Path previous = installed.resolve(part.getFileName());
                        if (!Files.isRegularFile(previous, NOFOLLOW_LINKS) || Files.size(previous) != Files.size(part) ||
                                !Arrays.equals(Files.readAllBytes(previous), Files.readAllBytes(part)))
                            throw new IOException("Different ROMs already installed for this phone");
                    }
                }
            }
        }
        for (String suffix : REGIONS) {
            Path from = stage.toPath().resolve("original.bin" + suffix);
            Path to = target.toPath().resolve("original.bin" + suffix);
            if (Files.isRegularFile(from) && !Files.exists(to)) {
                try { Files.move(from, to); } catch (FileAlreadyExistsException ignored) {}
            }
        }
    }

    static Path requireRoms(File original, String board, Properties profiles) throws IOException {
        Path dir = original.toPath().resolveSibling("roms");
        Map<String, Integer> expected = files(profiles, board);
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw required(expected);
        for (String name : expected.keySet()) {
            Path part = dir.resolve(name);
            if (!Files.isRegularFile(part, NOFOLLOW_LINKS) || Files.size(part) != expected.get(name))
                throw required(expected);
        }
        return dir.toAbsolutePath();
    }

    /** Called under the existing per-card session lock, after checking all ROM inputs. */
    static File writable(File original, File saves, boolean portable) throws IOException {
        Path root = saves.toPath();
        Path legacy = root.resolve("phone.bin");
        Path dir = portable ? root.resolve("portable") : root;
        Files.createDirectories(dir);
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw new IOException("Invalid phone data directory");
        Path flash = dir.resolve("phone.bin");
        boolean migrate = portable && !Files.exists(flash, NOFOLLOW_LINKS) && Files.exists(legacy, NOFOLLOW_LINKS);
        // Publish the flash last so an interrupted migration can finish copying its regions.
        for (String suffix : REGIONS) {
            Path source = Paths.get(original.getPath() + suffix);
            Path prior = root.resolve("phone.bin" + suffix);
            if (migrate && Files.exists(prior)) source = prior;
            if (Files.isRegularFile(source)) copyOnce(source, dir.resolve("phone.bin" + suffix));
        }
        copyOnce(migrate ? legacy : original.toPath(), flash);
        return flash.toFile();
    }

    private static void copyOnce(Path source, Path target) throws IOException {
        if (Files.isRegularFile(target, NOFOLLOW_LINKS)) return;
        if (Files.exists(target, NOFOLLOW_LINKS) || !Files.isRegularFile(source, NOFOLLOW_LINKS))
            throw new IOException("Invalid phone data file");
        Path tmp = Files.createTempFile(target.getParent(), "copy-", ".tmp");
        try {
            Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }
}
