/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Managed handheld packages are already portable. Publish each card after its dependencies. */
final class HandheldBackup {
    static final List<String> ENGINES = Arrays.asList("wipi", "dingoo", "piece", "gp32", "supervision", "megaduck", "cybiko", "flash", "gamate", "gameking", "palm", "mre", "webos", "firefox", "kaios", "portfolio", "pocketpc", "gizmondo", "iphone", "arduboy", "gamebuino", "pokitto", "hartung", "epoch", "thumby", "thumby_color", "espboy", "tizen", "makecode", "microvision", "brick", "tamagotchi", "gamewatch", "tigerlcd", "rzone", "brew", "zeebo", "gp2x", "wiz", "caanoo", "gnex", "blackberry", "pmb887x", "nokiageos", "maemo", "meego", "sailfish", "wp7", "bada", "hiptop", "picosystem", "snowfish", "mythroad", "lavax", "bbk", "wqx", "zaurus", "didj", "explorer", "bb10", "gamebuinometa", "tinyarcade", "casio", "prizm", "motoezx", "motomagx", "nspire", "zune", "spmp8000", "coolbar", "exen", "leapster", "vsmile", "gamecom", "playdate", "pewpew", "picopad", "psion", "newton", "zodiac");
    final String engine, id, title, format;
    final File root;
    HandheldBackup(File root, String engine, String id, Properties metadata) {
        this.root = root; this.engine = engine; this.id = id;
        title = metadata.getProperty("title", id);
        format = metadata.getProperty("format", metadata.getProperty("carrier", "")).toUpperCase(Locale.ROOT);
    }
    String card() { return engine + "/packages/" + id; }
    String data() { return engine + "/data/" + id; }
    String config() { return "configs/" + engine + "-" + id; }
    static boolean handheldPath(String[] p) {
        return p.length >= 3 && ENGINES.contains(p[0]) && (p[1].equals("system") ||
                p.length >= 4 && (p[1].equals("packages") || p[1].equals("data")) && p[2].matches("[0-9a-f]{64}"));
    }
    static List<HandheldBackup> list(File root) throws IOException {
        List<HandheldBackup> result = new ArrayList<>();
        for (String engine : ENGINES) {
            File packages = new File(root, engine + "/packages");
            if (!packages.exists()) continue;
            File[] cards = packages.listFiles();
            if (cards == null) throw new IOException("Cannot read " + packages);
            for (File card : cards) {
                if (!card.getName().matches("[a-f0-9]{64}")) continue;
                Properties meta = new Properties();
                try (InputStream in = new FileInputStream(new File(card,"card.properties"))) { meta.load(in); }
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
        destination = destination.getCanonicalFile();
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
