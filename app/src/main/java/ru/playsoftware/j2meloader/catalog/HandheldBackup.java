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
        if (engine.equals("gp2x") || engine.equals("wiz") || engine.equals("caanoo")) {
            restoreGamePark(saves, local, cancelled);
        } else {
            merge(saves, local, cancelled);
        }
        restoreCard(new File(root, card()), new File(destination, card()), cancelled);
    }

    private static final List<String> GAMEPARK_SAVES = Arrays.asList(
            "sd.qcow2", "sd.new", "gph.files", "slot.gphstate", "gph.legacy");

    // The import receipt binds an SD image to a particular history of standalone saves.
    // Filling missing files from another history can make a working installation refuse to open.
    private static void restoreGamePark(File source, File target, AtomicBoolean cancelled) throws IOException {
        if (!source.exists()) return;
        if (!source.isDirectory() || !target.getCanonicalFile().equals(target))
            throw new IOException("Invalid GamePark save directory");
        if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
        File sd = new File(source, "sd.qcow2"), receipt = new File(source, "gph.legacy");
        File progress = new File(source, "gph.files"), slot = new File(source, "slot.gphstate");
        for (String name : GAMEPARK_SAVES) {
            File file = new File(source, name);
            if (Files.isSymbolicLink(file.toPath()) || file.exists() && !file.isFile())
                throw new IOException("Invalid GamePark save in backup");
        }
        if (new File(source, "sd.new").exists()
                || receipt.exists() != (sd.exists() && (progress.exists() || slot.exists()))
                || receipt.exists() && (!progress.exists() || receipt.length() != 32
                || !SourceIdentity.hex(Files.readAllBytes(receipt.toPath())).equals(SourceIdentity.sha256(sd))))
            throw new IOException("Incomplete or mismatched GamePark card and saves in backup");
        if (!target.exists()) {
            restoreCard(source, target, cancelled);
            return;
        }
        File[] files = source.listFiles();
        if (files == null || !target.isDirectory()) throw new IOException("Cannot read GamePark saves");
        boolean add = false;
        for (File file : files) {
            if (GAMEPARK_SAVES.contains(file.getName()) && !new File(target, file.getName()).exists())
                add = true;
        }
        if (add) {
            for (String name : GAMEPARK_SAVES) {
                if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
                File current = new File(target, name), incoming = new File(source, name);
                if (Files.isSymbolicLink(current.toPath())) throw new IOException("Linked GamePark save");
                if (!current.exists()) continue;
                if (!incoming.isFile() || !current.isFile() || current.length() != incoming.length()
                        || !SourceIdentity.sha256(current).equals(SourceIdentity.sha256(incoming))) {
                    add = false;
                    break;
                }
            }
        }
        for (File file : files) {
            if (add || !GAMEPARK_SAVES.contains(file.getName()))
                merge(file, new File(target, file.getName()), cancelled);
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
