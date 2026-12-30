/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Managed handheld packages are already portable. Publish each card after its dependencies. */
final class HandheldBackup {
    static final List<String> ENGINES = Arrays.asList("wipi", "dingoo", "piece", "gp32", "supervision", "megaduck", "cybiko", "flash", "gamate", "gameking", "palm", "mre", "webos", "firefox", "kaios", "portfolio", "pocketpc", "gizmondo", "iphone", "arduboy", "gamebuino", "pokitto", "hartung", "epoch", "thumby", "thumby_color", "espboy", "tizen", "makecode", "microvision", "brick", "tamagotchi", "gamewatch", "tigerlcd", "rzone", "brew", "zeebo", "gp2x", "wiz", "caanoo", "gnex", "blackberry", "pmb887x", "nokiageos", "maemo", "meego", "sailfish", "wp7", "bada", "hiptop", "picosystem", "snowfish", "mythroad", "lavax", "bbk", "wqx", "zaurus", "didj", "explorer", "bb10", "gamebuinometa", "tinyarcade", "casio", "prizm", "motoezx", "motomagx", "nspire", "zune", "spmp8000", "coolbar", "exen", "leapster", "vsmile", "gamecom", "playdate", "pewpew", "picopad", "psion", "newton", "zodiac");
    final String engine, id, title, format;
    final File root;
    final String firmwarePackage;
    HandheldBackup(File root, String engine, String id, Properties metadata) {
        this.root = root; this.engine = engine; this.id = id;
        title = metadata.getProperty("title", id);
        format = metadata.getProperty("format", metadata.getProperty("carrier", "")).toUpperCase(Locale.ROOT);
        switch (engine) {
            case "psion": firmwarePackage = "EPOC32".equals(metadata.getProperty("runtime")) ? "source" : null; break;
            case "newton": firmwarePackage = "game.pkg"; break;
            case "zodiac": firmwarePackage = "true".equals(metadata.getProperty("bundle")) ? "game.zip" : "game.prc"; break;
            default: firmwarePackage = null;
        }
    }
    String card() { return engine + "/packages/" + id; }
    String data() { return engine + "/data/" + id; }
    String config() { return "configs/" + engine + "-" + id; }
    static boolean handheldPath(String[] p) {
        return p.length >= 3 && ENGINES.contains(p[0]) && (p[1].equals("system") ||
                p.length == 3 && p[1].equals("firmware") && firmwareName(p[0], p[2]) ||
                p.length >= 4 && (p[1].equals("packages") || p[1].equals("data")) && p[2].matches("[0-9a-f]{64}"));
    }
    static void checkPath(File root, File file) throws IOException {
        Path base = root.toPath().toAbsolutePath(), path = file.toPath().toAbsolutePath();
        if (!path.startsWith(base) || !path.equals(path.normalize()) || Files.isSymbolicLink(base))
            throw new IOException("Unsafe library path");
        for (Path part : base.relativize(path)) {
            base = base.resolve(part);
            if (Files.isSymbolicLink(base)) throw new IOException("Linked library path");
        }
    }
    static List<HandheldBackup> list(File root) throws IOException {
        List<HandheldBackup> result = new ArrayList<>();
        for (String engine : ENGINES) {
            File packages = new File(root, engine + "/packages");
            checkPath(root, packages);
            if (!packages.exists()) continue;
            File[] cards = packages.listFiles();
            if (cards == null) throw new IOException("Cannot read " + packages);
            for (File card : cards) {
                if (!card.getName().matches("[a-f0-9]{64}")) continue;
                Properties meta = new Properties();
                File info = new File(card, "card.properties");
                checkPath(root, info);
                if (!info.isFile() || firmwareEngine(engine) && info.length() > 1024 * 1024)
                    throw new IOException("Missing or oversized handheld card metadata");
                try (InputStream in = Files.newInputStream(info.toPath(), LinkOption.NOFOLLOW_LINKS)) { meta.load(in); }
                result.add(new HandheldBackup(root,engine,card.getName(),meta));
            }
        }
        return result;
    }
    static void migratePieceBase(Context c, File root) throws IOException {
        File marker = new File(root, "piece/system/base");
        String id = c.getSharedPreferences("piece",0).getString("base", "");
        if (marker.exists() || !id.matches("[0-9a-f]{64}") || !new File(root,"piece/packages/"+id+"/image.pfi").isFile()) return;
        Files.createDirectories(marker.getParentFile().toPath());
        try { Files.write(marker.toPath(), id.getBytes(StandardCharsets.US_ASCII), StandardOpenOption.CREATE_NEW); }
        catch (FileAlreadyExistsException ignored) { }
    }

    // The importer passes the same unpacked directory through preview, selection and retry.
    // Keep verified metadata with that directory, never in global state or the live library.
    interface VerifiedStage {
        Map<String, String> firmwareHashes(HandheldBackup card, AtomicBoolean cancelled) throws IOException;
        void restoreSelection(HandheldBackup card, File destination) throws IOException;
        Map<String, String> zaurusHashes(String id);
    }

    static final List<String> FIRMWARE_ENGINES = Collections.unmodifiableList(Arrays.asList("psion", "newton", "zodiac"));

    static boolean firmwareEngine(String engine) { return FIRMWARE_ENGINES.contains(engine); }

    static boolean firmwareName(String engine, String name) {
        if (engine.equals("zodiac")) return name.equals("zodiac.rom");
        return firmwareEngine(engine) && name.matches("[a-f0-9]{64}\\.rom");
    }

    static int firmwareLimit(String engine) {
        switch (engine) {
            case "psion": return 16 * 1024 * 1024;
            case "newton": return 8 * 1024 * 1024;
            case "zodiac": return 8 * 1024 * 1024 - 0x1000;
            default: throw new IllegalArgumentException("Unknown firmware");
        }
    }

    // Match the installed raw images accepted by EpocActivity, NewtonLibrary and ZodiacMedia.
    // Updaters, temporary imports and arbitrary files beside an image are never portable.
    static void validateFirmware(String engine, File file, String hash) throws IOException {
        Path path = file.toPath();
        boolean zodiac = engine.equals("zodiac");
        if (!firmwareName(engine, file.getName()) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                || !zodiac && hash != null && !file.getName().equals(hash + ".rom"))
            throw new IOException("Invalid " + engine + " firmware identity");
        try {
            if (((Number) Files.getAttribute(path, "unix:nlink", LinkOption.NOFOLLOW_LINKS)).longValue() != 1)
                throw new IOException("Linked firmware file");
        } catch (UnsupportedOperationException | IllegalArgumentException unsupported) {
            throw new IOException("Cannot verify firmware file links on this storage", unsupported);
        }
        long length = Files.size(path);
        if (zodiac ? length < 0x10000 || length > firmwareLimit(engine) : length != firmwareLimit(engine))
            throw new IOException("Invalid " + engine + " firmware size");
        byte[] head = new byte[24];
        try (DataInputStream in = new DataInputStream(Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))) {
            in.readFully(head);
        }
        boolean valid = zodiac ? head[8] == (byte) 0xef && head[9] == (byte) 0xbe
                && head[10] == (byte) 0xed && head[11] == (byte) 0xfe
                && "PalmCard".equals(new String(head, 16, 8, StandardCharsets.US_ASCII))
                : head[engine.equals("psion") ? 3 : 0] == (byte) 0xea;
        if (!valid) throw new IOException("Invalid " + engine + " firmware header");
    }

    // Hash the same bytes we copy, with no link following, growth past the checked size or
    // replacement of an existing file. Only a private, unpublished directory receives copies.
    private static String fingerprint(File file, Path copy, AtomicBoolean cancelled) throws IOException {
        checkCancelled(cancelled);
        Path path = file.toPath();
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid backup file");
        long remaining = Files.size(path);
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        try (InputStream in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS);
             OutputStream out = copy == null ? null : Files.newOutputStream(copy, StandardOpenOption.CREATE_NEW)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) {
                checkCancelled(cancelled);
                remaining -= n;
                if (remaining < 0) throw new IOException("Backup file grew while reading");
                digest.update(buffer, 0, n);
                if (out != null) out.write(buffer, 0, n);
            }
        }
        if (remaining != 0) throw new IOException("Incomplete backup file");
        return SourceIdentity.hex(digest.digest());
    }

    static String firmwareHash(String engine, File file, Path copy, AtomicBoolean cancelled) throws IOException {
        validateFirmware(engine, file, null);
        String hash = fingerprint(file, copy, cancelled);
        validateFirmware(engine, copy == null ? file : copy.toFile(), hash);
        return hash;
    }

    String metadataHash(AtomicBoolean cancelled) throws IOException {
        File file = new File(root, card() + "/card.properties");
        checkPath(root, file);
        if (file.length() > 1024 * 1024) throw new IOException("Oversized handheld card metadata");
        return fingerprint(file, null, cancelled);
    }

    static List<File> firmwareFiles(File root, String engine, boolean strict) throws IOException {
        File dir = new File(root, engine + "/firmware");
        checkPath(root, dir);
        if (Files.notExists(dir.toPath(), LinkOption.NOFOLLOW_LINKS)) return Collections.emptyList();
        File[] files = dir.listFiles();
        if (files == null) throw new IOException("Cannot read " + engine + " firmware directory");
        List<File> images = new ArrayList<>();
        for (File file : files) {
            if (Files.isSymbolicLink(file.toPath())) throw new IOException("Linked firmware path");
            if (firmwareName(engine, file.getName())) images.add(file);
            else if (strict) throw new IOException("Unexpected file in " + engine + " firmware backup");
        }
        Collections.sort(images);
        return images;
    }

    private static void checkCancelled(AtomicBoolean cancelled) {
        if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    private void restoreFirmware(File destination, AtomicBoolean cancelled) throws IOException {
        checkCancelled(cancelled);
        VerifiedStage stage = root instanceof VerifiedStage ? (VerifiedStage) root : null;
        List<File> incoming = firmwareFiles(root, engine, true);
        File metadata = new File(root, card() + "/card.properties");
        checkPath(root, metadata);
        Map<String, String> expected = stage == null ? null : stage.firmwareHashes(this, cancelled);
        if (expected != null && incoming.size() != expected.size())
            throw new IOException("Firmware changed after backup preview");
        if (incoming.isEmpty()) return; // Older backups and games installed before firmware setup.
        File payload = new File(root, card() + "/" + firmwarePackage);
        if (!metadata.isFile() || !id.equals(fingerprint(payload, null, cancelled)))
            throw new IOException("Missing or changed " + engine + " package for firmware");

        File target = new File(destination, engine + "/firmware");
        List<File> local = firmwareFiles(destination, engine, false);
        if (!local.isEmpty() && local.size() != incoming.size()) throw firmwareConflict();
        Path pending = null;
        if (local.isEmpty()) {
            if (target.exists() && !emptyDirectory(target)) throw firmwareConflict();
            Files.createDirectories(target.getParentFile().toPath());
            pending = Files.createTempDirectory(target.getParentFile().toPath(), ".restore-firmware-");
        }
        try {
            for (int i = 0; i < incoming.size(); i++) {
                File file = incoming.get(i);
                String name = file.getName();
                Path copy = pending == null ? null : pending.resolve(name);
                String hash = firmwareHash(engine, file, copy, cancelled);
                if (expected != null && !hash.equals(expected.get(name)))
                    throw new IOException("Firmware changed after backup preview");
                if (pending == null && (!local.get(i).getName().equals(name)
                        || !hash.equals(firmwareHash(engine, local.get(i), null, cancelled)))) throw firmwareConflict();
            }
            checkCancelled(cancelled);
            if (pending != null) {
                checkPath(destination, target);
                if (target.exists() && !emptyDirectory(target)) throw firmwareConflict();
                // Rename as a unit. A concurrent nonempty directory cannot be replaced by this rename.
                Files.move(pending, target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                pending = null;
            }
        } finally {
            if (pending != null) LibraryArchive.remove(pending.toFile());
        }
        if (stage != null) stage.restoreSelection(this, destination);
    }

    private static boolean emptyDirectory(File file) {
        String[] children = file.list();
        return children != null && children.length == 0;
    }

    private IOException firmwareConflict() {
        return new IOException("Different " + engine + " firmware is already installed. "
                + "Local firmware and saves were kept. Restore this game in a separate library.");
    }

    static void merge(File source, File target, AtomicBoolean cancelled) throws IOException {
        if (Files.isSymbolicLink(source.toPath()) || Files.isSymbolicLink(target.toPath()))
            throw new IOException("Linked backup or restore path: " + source.getName());
        if (!source.exists()) return;
        if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
        if (!target.getCanonicalFile().equals(target.getAbsoluteFile().toPath().normalize().toFile()))
            throw new IOException("Linked restore destination: " + target.getName());
        if (source.isDirectory()) {
            Files.createDirectories(target.toPath());
            File[] files = source.listFiles();
            if (files == null) throw new IOException("Cannot read " + source);
            for (File f : files) merge(f, new File(target,f.getName()), cancelled);
        } else if (!target.exists()) {
            Files.createDirectories(target.getParentFile().toPath());
            File tmp = File.createTempFile(".restore-", ".tmp",target.getParentFile());
            try {
                Files.copy(source.toPath(),tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
                if (!target.exists()) Files.move(tmp.toPath(),target.toPath());
            } finally { tmp.delete(); }
        }
    }
    void restore(File destination, AtomicBoolean cancelled) throws IOException {
        if (!ENGINES.contains(engine) || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid handheld card");
        checkPath(root, new File(root, card()));
        checkPath(root, new File(root, data()));
        checkPath(destination, new File(destination, card()));
        checkPath(destination, new File(destination, data()));
        destination = destination.getCanonicalFile();
        if (engine.equals("zaurus")) {
            restoreZaurus(destination, cancelled);
            return;
        }
        if (firmwarePackage != null) restoreFirmware(destination, cancelled);
        File system = new File(root, engine + "/system");
        if (engine.equals("piece") && !new File(destination, "piece/system/base").exists()) {
            File marker = new File(system, "base");
            if (marker.isFile()) {
                if (marker.length() != 64) throw new IOException("Invalid P/ECE base selection");
                String base = new String(Files.readAllBytes(marker.toPath()), StandardCharsets.US_ASCII);
                if (!base.matches("[0-9a-f]{64}")) throw new IOException("Invalid P/ECE base identity");
                String dependency = "piece/packages/" + base;
                if (new File(root, dependency + "/image.pfi").isFile())
                    restoreCard(new File(root, dependency), new File(destination, dependency), cancelled);
                // A base card can be removed independently of games that already contain its flash.
                if (new File(destination, dependency + "/image.pfi").isFile())
                    merge(marker, new File(destination, "piece/system/base"), cancelled);
            }
        } else if (!engine.equals("piece")) {
            merge(system, new File(destination, engine + "/system"), cancelled);
        }
        if (engine.equals("gamecom")) {
            File marker = new File(root, data() + "/slot2");
            if (marker.isFile() && marker.length() == 64) {
                String other = new String(Files.readAllBytes(marker.toPath()), StandardCharsets.US_ASCII);
                if (other.matches("[a-f0-9]{64}") && !id.equals(other)) {
                    String peer = engine + "/packages/" + other;
                    if (new File(root, peer + "/game.bin").isFile())
                        restoreCard(new File(root, peer), new File(destination, peer), cancelled);
                }
            }
        }
        File saves = new File(root, data()), local = new File(destination, data());
        switch (engine) {
            case "gp32":
                if (format.equals("BIN") || format.equals("FPK")) merge(saves, local, cancelled);
                else restoreGp32(destination, saves, local, cancelled);
                break;
            case "gp2x": case "wiz": case "caanoo":
                LinuxSaves.GAMEPARK.restore(saves, local, cancelled);
                break;
            case "maemo": case "meego":
                LinuxSaves.NOKIA.restore(saves, local, cancelled);
                break;
            case "motoezx": case "motomagx":
                LinuxSaves.MOTOROLA.restore(saves, local, cancelled);
                break;
            default:
                merge(saves, local, cancelled);
        }
        restoreCard(new File(root, card()), new File(destination, card()), cancelled);
    }

    // A portable slot records both the presence of SmartMedia and its CRC.
    // Direct boot ignores the original core's files. With raw images, card.smc
    // backs both cores until the portable core has its own copy.
    private List<List<String>> gp32Histories(File saves, File local) {
        if (format.equals("GXB") || format.equals("FXE"))
            return Collections.singletonList(Arrays.asList("homebrew.portable.smc", "slot.gp32portable"));
        if (format.equals("SMC")) {
            if (new File(local, "card.portable.smc").isFile()
                    || !new File(local, "card.smc").exists() && !new File(saves, "card.smc").exists())
                return Arrays.asList(Arrays.asList("card.smc", "slot.gp32st"),
                        Arrays.asList("card.portable.smc", "slot.gp32portable"));
            return Collections.singletonList(Arrays.asList("card.smc", "card.portable.smc", "slot.gp32st", "slot.gp32portable"));
        }
        // Without a recognized launch format, account for both possible card paths.
        return Collections.singletonList(Arrays.asList("card.smc", "card.portable.smc", "homebrew.portable.smc",
                "slot.gp32st", "slot.gp32portable"));
    }

    private void restoreGp32(File destination, File saves, File local, AtomicBoolean cancelled) throws IOException {
        checkCancelled(cancelled);
        if (Files.notExists(saves.toPath(), LinkOption.NOFOLLOW_LINKS)) return;
        File[] files = saves.listFiles();
        if (files == null || !local.getCanonicalFile().equals(local) || local.exists() && !local.isDirectory())
            throw new IOException("Invalid GP32 save directory");
        boolean clean = !local.exists() || emptyDirectory(local);
        Set<String> members = new HashSet<>(), existing = new HashSet<>();
        List<String> missing = new ArrayList<>();
        for (List<String> history : gp32Histories(saves, local)) {
            members.addAll(history);
            List<String> add = new ArrayList<>();
            for (String name : history) {
                File incoming = new File(saves, name), current = new File(local, name);
                if (Files.isSymbolicLink(incoming.toPath()) || incoming.exists() && !incoming.isFile()
                        || Files.isSymbolicLink(current.toPath()) || current.exists() && !current.isFile())
                    throw new IOException("Invalid GP32 save file " + name);
                if (current.isFile()) existing.add(name);
                else if (incoming.isFile()) add.add(name);
            }
            // Fill a partial set only when every local member also occurs unchanged in the backup.
            if (add.isEmpty()) continue;
            for (String name : history) {
                if (!existing.contains(name)) continue;
                File current = new File(local, name), incoming = new File(saves, name);
                if (!incoming.isFile() || current.length() != incoming.length()
                        || !fingerprint(current, null, cancelled).equals(fingerprint(incoming, null, cancelled))) {
                    add.clear();
                    break;
                }
            }
            missing.addAll(add);
        }
        if (!clean) {
            for (File file : files) {
                if (!members.contains(file.getName())) merge(file, new File(local, file.getName()), cancelled);
            }
            if (missing.isEmpty()) return;
        }
        Files.createDirectories(local.getParentFile().toPath());
        Path pending = Files.createTempDirectory(local.getParentFile().toPath(), ".restore-");
        try {
            if (clean) merge(saves, pending.toFile(), cancelled);
            else for (String name : missing)
                merge(new File(saves, name), pending.resolve(name).toFile(), cancelled);
            checkPath(destination, local);
            checkCancelled(cancelled);
            if (clean) {
                if (!local.exists() || emptyDirectory(local))
                    Files.move(pending, local.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } else {
                // Finish all cancellable work before publishing any part of a set.
                for (String name : members) {
                    File file = new File(local, name);
                    if (Files.isSymbolicLink(file.toPath()) || file.exists() != existing.contains(name)) return;
                }
                for (String name : missing) Files.move(pending.resolve(name), local.toPath().resolve(name));
            }
        } finally { LibraryArchive.remove(pending.toFile()); }
    }

    // A .frond checkpoint loads its writable NAND from the same folder. The shared
    // factory NAND in zaurus/system cannot fill in for that file or for this disk.
    static void checkZaurusMachine(File folder, boolean exporting) throws IOException {
        if (!Files.isDirectory(folder.toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid Zaurus machine folder");
        File[] files = folder.listFiles();
        if (files == null) throw new IOException("Cannot read Zaurus machine");
        boolean session = false, nand = false, disk = false, needsDisk = false;
        for (File file : files) {
            String name = file.getName();
            if (Files.isSymbolicLink(file.toPath())) throw new IOException("Linked Zaurus machine file");
            if (!name.equals(".nomedia")) needsDisk = true;
            if (name.endsWith(".frond")) session = true;
            else if (name.equals("nand.frondnand")) nand = true;
            else if (name.equals("microdrive.img")) {
                if (!exporting) throw new IOException("Expected a compact Zaurus disk in backup");
                disk = true;
            } else if (name.equals("microdrive.extents")) {
                if (exporting && file.isFile() && new File(folder, "microdrive.img").isFile()) continue;
                disk = true;
            }
            else continue;
            if (!file.isFile() || file.length() == 0)
                throw new IOException("Invalid Zaurus machine file " + name);
        }
        if (needsDisk && !disk) throw new IOException("Missing Zaurus Microdrive");
        if (session != nand) throw new IOException("Incomplete Zaurus checkpoint and NAND");

        // Frond stores this identity in the PCMCIA state. The first save may have
        // published its checkpoint before renaming the pending ID.
        File identity = new File(folder, "microdrive.id");
        if (!identity.exists()) identity = new File(folder, ".microdrive.id.pending");
        if (session || identity.exists()) {
            if (!identity.isFile() || identity.length() != 32
                    || !new String(Files.readAllBytes(identity.toPath()), StandardCharsets.US_ASCII).matches("[0-9a-f]{32}"))
                throw new IOException("Missing or invalid Zaurus Microdrive identity");
        }
    }

    // Keep the extracted copy reusable on retry. Verify the bytes actually written to
    // the private directory, including journals and files unknown to this app version.
    private static void copyMachine(File source, Path pending, String prefix, Map<String, String> hashes,
                                    AtomicBoolean cancelled) throws IOException {
        checkCancelled(cancelled);
        if (!Files.isDirectory(source.toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid Zaurus machine directory");
        Files.createDirectory(pending);
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Cannot read Zaurus machine");
        if (hashes != null && (children.length == 0 || hashes.containsKey(prefix))) {
            if (!"directory".equals(hashes.remove(prefix))) throw new IOException("Zaurus machine changed after preview");
        }
        for (File file : children) {
            String name = prefix + file.getName();
            Path copy = pending.resolve(file.getName());
            if (Files.isDirectory(file.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                copyMachine(file, copy, name + "/", hashes, cancelled);
            } else {
                String expected = hashes == null ? null : hashes.remove(name);
                if (hashes != null && expected == null) throw new IOException("Unexpected Zaurus machine file");
                String hash = fingerprint(file, copy, cancelled);
                if (expected != null && !hash.equals(expected))
                    throw new IOException("Zaurus machine changed after preview");
            }
        }
    }

    private void restoreZaurus(File destination, AtomicBoolean cancelled) throws IOException {
        checkCancelled(cancelled);
        File source = new File(root, card()), target = new File(destination, card());
        File machine = new File(source, "machine"), live = new File(target, "machine");
        checkPath(root, machine);
        checkPath(destination, live);
        boolean incoming = !Files.notExists(machine.toPath(), LinkOption.NOFOLLOW_LINKS);
        if (incoming) checkZaurusMachine(machine, false);
        if (live.exists() && !live.isDirectory()) throw new IOException("Invalid local Zaurus machine");
        boolean fresh = !target.exists();
        boolean install = !live.exists() || emptyDirectory(live);
        File[] members = source.listFiles();
        if (members == null || !Files.isRegularFile(new File(source, "card.properties").toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Missing Zaurus card");
        if (!target.getCanonicalFile().equals(target) || !fresh && !target.isDirectory())
            throw new IOException("Invalid Zaurus card destination");
        Files.createDirectories(target.getParentFile().toPath());
        File staging = Files.createTempDirectory(target.getParentFile().toPath(), ".restore-").toFile();
        try {
            File pending = new File(staging, "machine");
            if (install) {
                Map<String, String> hashes = root instanceof VerifiedStage
                        ? new HashMap<>(((VerifiedStage) root).zaurusHashes(id)) : null;
                if (incoming) copyMachine(machine, pending.toPath(), "", hashes, cancelled);
                if (hashes != null && !hashes.isEmpty()) throw new IOException("Incomplete Zaurus machine after preview");
            }
            merge(new File(root, "zaurus/system"), new File(destination, "zaurus/system"), cancelled);
            merge(new File(root, data()), new File(destination, data()), cancelled);
            for (File file : members) {
                if (file.equals(machine)) continue;
                if (file.getName().equalsIgnoreCase("machine")) throw new IOException("Ambiguous Zaurus machine path");
                merge(file, new File(fresh ? staging : target, file.getName()), cancelled);
            }
            checkPath(destination, live);
            checkCancelled(cancelled);
            // A nonempty local machine wins even when it contains only a disk, a
            // pending restore or a single sidecar. Never fill holes across histories.
            if (fresh) {
                Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } else if (incoming && install && (!live.exists() || emptyDirectory(live))) {
                Files.move(pending.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE);
            }
        } finally { LibraryArchive.remove(staging); }
    }

    // The original disk, transfer record and portable files form one save history.
    // Never fill a hole with a different history, even inside the Nokia subdirectory.
    private enum LinuxSaves {
        GAMEPARK("gph.legacy", "gph.files", "slot.gphstate"),
        NOKIA("phone.legacy", "nokia-arm-v1/gph.files", "nokia-arm-v1/slot.gphstate"),
        MOTOROLA("phone.legacy", "moto.files", "slot.motostate");

        final String receipt, progress, slot;
        final List<String> members;

        LinuxSaves(String receipt, String progress, String slot) {
            this.receipt = receipt;
            this.progress = progress;
            this.slot = slot;
            this.members = Arrays.asList("sd.qcow2", "sd.new", progress, slot, receipt);
        }

        private void checkPaths(File folder) throws IOException {
            if (Files.isSymbolicLink(folder.toPath()) || !folder.isDirectory())
                throw new IOException("Invalid save directory for " + folder.getName());
            if (this == NOKIA) {
                File nested = new File(folder, "nokia-arm-v1");
                if (Files.isSymbolicLink(nested.toPath()) || nested.exists() && !nested.isDirectory())
                    throw new IOException("Invalid Nokia save directory");
            }
            for (String name : members) {
                File file = new File(folder, name);
                if (Files.isSymbolicLink(file.toPath()) || file.exists() && !file.isFile())
                    throw new IOException("Invalid save file " + name);
            }
        }

        private void restore(File source, File target, AtomicBoolean cancelled) throws IOException {
            if (Files.notExists(source.toPath(), LinkOption.NOFOLLOW_LINKS)) return;
            if (Files.isSymbolicLink(target.toPath()) || !target.getCanonicalFile().equals(target))
                throw new IOException("Invalid save destination");
            if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
            checkPaths(source);
            File sd = new File(source, "sd.qcow2"), record = new File(source, receipt);
            boolean files = new File(source, progress).isFile(), state = new File(source, slot).isFile();
            if (new File(source, "sd.new").exists()
                    || record.exists() != (sd.exists() && (files || state))
                    || record.exists() && (!files || record.length() != 32
                    || !SourceIdentity.hex(Files.readAllBytes(record.toPath())).equals(SourceIdentity.sha256(sd))))
                throw new IOException("Incomplete or mismatched virtual SD card and saves in backup");
            if (!target.exists()) {
                restoreCard(source, target, cancelled);
                return;
            }
            checkPaths(target);
            boolean add = false;
            for (String name : members) {
                if (new File(source, name).isFile() && !new File(target, name).exists()) add = true;
            }
            if (add) {
                for (String name : members) {
                    if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
                    File current = new File(target, name), incoming = new File(source, name);
                    if (!current.exists()) continue;
                    if (!incoming.isFile() || current.length() != incoming.length()
                            || !SourceIdentity.sha256(current).equals(SourceIdentity.sha256(incoming))) {
                        add = false;
                        break;
                    }
                }
            }
            File[] children = source.listFiles();
            if (children == null) throw new IOException("Cannot read handheld saves");
            // An unrelated file alongside a transferred card prevents a safe launch.
            if (this == GAMEPARK || !(new File(target, "sd.qcow2").exists()
                    || new File(target, receipt).exists() || add && sd.exists())) {
                for (File file : children) {
                    String name = file.getName();
                    if (members.contains(name) || this == NOKIA && name.equals("nokia-arm-v1")) continue;
                    merge(file, new File(target, name), cancelled);
                }
            }
            if (add) {
                // Publish the receipt last. An interrupted transfer stays detectable on restart.
                for (String name : members)
                    merge(new File(source, name), new File(target, name), cancelled);
            }
        }
    }

    private static void restoreCard(File source, File target, AtomicBoolean cancelled) throws IOException {
        if (!target.getCanonicalFile().equals(target))
            throw new IOException("Linked package destination: " + target.getName());
        if (target.isDirectory()) {
            merge(source, target, cancelled);
            return;
        }
        Files.createDirectories(target.getParentFile().toPath());
        File staging = Files.createTempDirectory(target.getParentFile().toPath(), ".restore-").toFile();
        try {
            merge(source, staging.getCanonicalFile(), cancelled);
            if (!staging.renameTo(target) && !target.isDirectory()) throw new IOException("Cannot restore " + target.getName());
        } finally { LibraryArchive.remove(staging); }
    }
}
