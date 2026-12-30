// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

/** Host-only restore checks. Every file contains a short, generated marker. */
final class Gp32RestorePair {
    private static final String SLOT = "slot.gp32portable", HOME = "homebrew.portable.smc";
    private static final String RAW = "card.portable.smc", LEGACY = "card.smc", OLD = "slot.gp32st";
    private static final String ID = "0123456789abcdef".repeat(4);
    private final HandheldBackup backup;
    private final File destination;
    private final Path source, local;
    private final AtomicBoolean cancelled = new AtomicBoolean();

    private Gp32RestorePair(Path work, String format) throws IOException {
        Path root = Files.createTempDirectory(work, "backup-");
        Path pkg = root.resolve("gp32/packages/" + ID);
        put(pkg, "card.properties", "format=" + format);
        backup = HandheldBackup.list(root.toFile()).get(0);
        destination = Files.createTempDirectory(work, "library-").toFile();
        source = root.resolve(backup.data());
        local = destination.toPath().resolve(backup.data());
    }

    private static void put(Path dir, String name, String value) throws IOException {
        Files.writeString(Files.createDirectories(dir).resolve(name), value);
    }

    private static Map<String, String> contents(Path dir) throws IOException {
        Map<String, String> result = new TreeMap<>();
        if (Files.exists(dir)) {
            try (var files = Files.newDirectoryStream(dir)) {
                for (Path file : files)
                    result.put(file.getFileName().toString(), Files.readString(file));
            }
        }
        return result;
    }

    private static final List<String> failures = new ArrayList<>();
    private static int cases;

    private static void restore(Path work, String format, String label, Map<String, String> before,
                                Map<String, String> incoming, Map<String, String> expected) throws Exception {
        Gp32RestorePair test = new Gp32RestorePair(work, format);
        for (var entry : before.entrySet()) put(test.local, entry.getKey(), entry.getValue());
        for (var entry : incoming.entrySet()) put(test.source, entry.getKey(), entry.getValue());
        put(test.source, "notes", "missing");
        put(test.source, "keep", "foreign");
        if (!before.isEmpty()) put(test.local, "keep", "local");
        Map<String, String> wanted = new TreeMap<>(expected);
        wanted.put("notes", "missing");
        wanted.put("keep", before.isEmpty() ? "foreign" : "local");
        Map<String, String> original = contents(test.source);
        for (int run = 0; run < 2; run++) {
            test.backup.restore(test.destination, test.cancelled);
            assertEquals(original, contents(test.source));
            assertTrue(new File(test.destination, test.backup.card() + "/card.properties").isFile());
            Map<String, String> result = contents(test.local);
            if (!wanted.equals(result)) {
                failures.add(label + " expected " + wanted + " got " + result);
                break;
            }
        }
        cases++;
    }

    private static void histories(Path work) throws Exception {
        var none = Map.<String, String>of();
        var slot = Map.of(SLOT, "no card");
        var card = Map.of(HOME, "A");
        var pair = Map.of(HOME, "A", SLOT, "uses A");
        restore(work, "gxb", "local no-card slot", slot, pair, slot);
        restore(work, "fxe", "local card and slot", pair, slot, pair);
        restore(work, "gxb", "local card without slot", card, slot, card);
        restore(work, "gxb", "unrelated revisions", card, Map.of(HOME, "B", SLOT, "uses B"), card);
        restore(work, "gxb", "matching card", card, pair, pair);
        restore(work, "gxb", "incoming card only", slot, card, slot);
        restore(work, "", "unspecified launch format", slot, pair, slot);
        restore(work, "gxb", "fresh pair", none, pair, pair);
        restore(work, "gxb", "fresh slot", none, slot, slot);
        restore(work, "gxb", "fresh card", none, card, card);
        restore(work, "gxb", "only unrelated data", Map.of(".nomedia", ""), pair,
                Map.of(".nomedia", "", HOME, "A", SLOT, "uses A"));
        restore(work, "fxe", "separate original core slot", Map.of(OLD, "old"), pair,
                Map.of(OLD, "old", HOME, "A", SLOT, "uses A"));
        restore(work, "gxb", "direct boot ignores raw cards", Map.of(LEGACY, "old", RAW, "private"),
                slot, Map.of(LEGACY, "old", RAW, "private", SLOT, "no card"));
        for (String format : List.of("bin", "fpk"))
            restore(work, format, format + " ordinary merge", Map.of(OLD, "old"), slot,
                    Map.of(OLD, "old", SLOT, "no card"));
        for (String name : List.of(RAW, LEGACY)) {
            var saved = Map.of(name, "local");
            restore(work, "smc", name + " with foreign slot", saved,
                    Map.of(name, "other", SLOT, "uses other"), saved);
            restore(work, "smc", name + " over original media", Map.of(SLOT, "original"),
                    saved, Map.of(SLOT, "original"));
        }
        restore(work, "smc", "legacy slot and card", Map.of(OLD, "local"),
                Map.of(OLD, "other", LEGACY, "other"), Map.of(OLD, "local"));
        var both = Map.of(OLD, "1", LEGACY, "A", RAW, "B", SLOT, "2");
        restore(work, "smc", "both backends", none, both, both);
        restore(work, "smc", "independent legacy files", Map.of(RAW, "B", SLOT, "2"),
                Map.of(OLD, "1", LEGACY, "A"), both);
        restore(work, "smc", "keep inherited backing", Map.of(LEGACY, "A"),
                Map.of(RAW, "B", SLOT, "2"), Map.of(LEGACY, "A"));
    }

    // Trigger cancellation on the destination recheck with both files staged.
    // This needs no background thread or timing assumption.
    private File cancelBeforeMove() throws IOException {
        return new File(destination.getCanonicalPath()) {
            @Override public File getCanonicalFile() { return this; }
            @Override public Path toPath() {
                File[] pending = local.getParent().toFile().listFiles(f -> f.getName().startsWith(".restore-"));
                if (pending != null) for (File dir : pending) {
                    if (new File(dir, SLOT).isFile() && new File(dir, HOME).isFile()) cancelled.set(true);
                }
                return super.toPath();
            }
        };
    }

    private void cancellation(int initial) throws Exception {
        put(source, HOME, "card");
        put(source, SLOT, "uses card");
        if (initial > 0) Files.createDirectories(local);
        if (initial == 2) put(local, "keep", "local");
        var before = contents(local);
        assertThrows(CancellationException.class, () -> backup.restore(destination, new AtomicBoolean(true)));
        assertThrows(CancellationException.class, () -> backup.restore(cancelBeforeMove(), cancelled));
        assertEquals(initial > 0, Files.exists(local));
        assertEquals(before, contents(local));
        assertFalse(new File(destination, backup.card()).exists());
        try (var pending = Files.newDirectoryStream(local.getParent(), ".restore-*")) {
            assertFalse(pending.iterator().hasNext());
        }
        cancelled.set(false);
        backup.restore(destination, cancelled);
        before.putAll(contents(source));
        assertEquals(before, contents(local));
        cases++;
    }

    private void invalidPaths() throws Exception {
        put(source, HOME, "card");
        put(source, SLOT, "slot");
        Path outside = Files.createTempFile(destination.toPath(), "outside-", ".txt");
        Path link = Files.createSymbolicLink(Files.createDirectories(local).resolve(HOME), outside);
        try {
            assertThrows(IOException.class, () -> backup.restore(destination, cancelled));
            assertEquals(0, Files.size(outside));
            assertFalse(Files.exists(local.resolve(SLOT)));
        } finally { Files.delete(link); }
        Files.delete(source.resolve(SLOT));
        Files.createDirectory(source.resolve(SLOT));
        assertThrows(IOException.class, () -> backup.restore(destination, cancelled));
        assertTrue(contents(local).isEmpty());
        assertFalse(new File(destination, backup.card()).exists());
        cases++;
    }

    public static void main(String[] args) throws Exception {
        Path work = Files.createTempDirectory("gp32-restore-");
        try {
            histories(work);
            if (!failures.isEmpty()) throw new AssertionError(failures.size() + "/" + cases
                    + " failed\n" + String.join("\n", failures));
            for (int initial = 0; initial <= 2; initial++)
                new Gp32RestorePair(work, "gxb").cancellation(initial);
            new Gp32RestorePair(work, "gxb").invalidPaths();
            System.out.println("GP32 restore passed " + cases + " cases");
        } finally {
            LibraryArchive.remove(work.toFile());
        }
    }
}
