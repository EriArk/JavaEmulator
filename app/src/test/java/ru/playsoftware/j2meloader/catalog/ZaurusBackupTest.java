// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import com.google.gson.JsonObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class ZaurusBackupTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final LibraryArchive archive = new LibraryArchive(cancelled);
    private static final String ID = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    static final String CARD = "zaurus/packages/" + ID + "/";
    static final String MACHINE = CARD + "machine/";
    static final String DISK = MACHINE + ZaurusDiskBackup.PORTABLE;
    static final String RAW = MACHINE + "microdrive.img";
    private static final String NAND = MACHINE + "nand.frondnand";
    private static final String SESSION = MACHINE + "machine.frond";
    private static final String IDENTITY = MACHINE + "microdrive.id";
    private static final String PENDING = MACHINE + ".microdrive.id.pending";
    private static final String JOURNAL = MACHINE + "microdrive.journal-" + ID.substring(0, 32);
    private static final byte[] MARKER = {7, 8, 9};

    static Path put(File root, String name, byte[] bytes) throws IOException {
        Path file = root.toPath().resolve(name);
        Files.createDirectories(file.getParent());
        return Files.write(file, bytes);
    }

    static void packageFiles(File root) throws IOException {
        put(root, CARD + "card.properties", "title=Generated\n".getBytes(StandardCharsets.US_ASCII));
        put(root, CARD + "game.ipk", MARKER);
    }

    static void checkpoint(File root) throws IOException {
        put(root, SESSION, MARKER);
        put(root, NAND, new byte[]{4});
        put(root, IDENTITY, ID.substring(0, 32).getBytes(StandardCharsets.US_ASCII));
        put(root, JOURNAL, new byte[]{2});
        put(root, MACHINE + "extra/notes", new byte[]{0});
        Files.createDirectories(root.toPath().resolve(MACHINE + "extra/empty"));
    }

    private static byte[] extents(long... offsets) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(0x5a4d4431);
            for (long offset : offsets) {
                out.writeLong(offset);
                byte[] block = new byte[65536];
                block[510] = 0x55;
                block[511] = (byte) 0xaa;
                out.write(block);
            }
            out.writeLong(-1);
        }
        return bytes.toByteArray();
    }

    private File original() throws IOException {
        File root = temporary.newFolder();
        packageFiles(root);
        checkpoint(root);
        put(root, DISK, extents(0));
        return root;
    }

    private byte[] export(File root) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertEquals(1, archive.export(root, Collections.emptyList(), temporary.getRoot(), () -> out));
        return out.toByteArray();
    }

    private HandheldBackup unpack(byte[] bytes) throws IOException {
        File stage = archive.unpack(new ByteArrayInputStream(bytes), temporary.getRoot());
        assertEquals(2, LibraryArchive.readManifest(stage).get("version").getAsInt());
        List<HandheldBackup> cards = HandheldBackup.list(stage);
        assertEquals(1, cards.size());
        return cards.get(0);
    }

    private static Map<String, String> tree(File root) throws IOException {
        Path machine = root.toPath().resolve(MACHINE);
        Map<String, String> values = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(machine)) {
            for (Iterator<Path> it = paths.iterator(); it.hasNext();) {
                Path path = it.next();
                values.put(machine.relativize(path).toString(), Files.isDirectory(path) ? "dir"
                        : SourceIdentity.sha256(path.toFile()));
            }
        }
        return values;
    }

    private static void noPending(File root) throws IOException {
        try (Stream<Path> paths = Files.walk(root.toPath())) {
            assertFalse(paths.anyMatch(path -> path.getFileName().toString().startsWith(".restore-")));
        }
    }

    @Test public void freshAbsentAndEmptyMachinesRestoreAsAUnitAndReexportBeforeLaunch() throws Exception {
        File source = original();
        Map<String, String> expected = tree(source);
        HandheldBackup card = unpack(export(source));
        for (String state : new String[]{"new", "absent", "empty"}) {
            File dest = temporary.newFolder();
            if (!state.equals("new")) put(dest, CARD + "card.properties", new byte[]{1});
            if (state.equals("empty")) Files.createDirectories(dest.toPath().resolve(MACHINE));
            card.restore(dest, cancelled);
            assertEquals(expected, tree(dest));
            assertArrayEquals(MARKER, Files.readAllBytes(dest.toPath().resolve(CARD + "game.ipk")));
            if (!state.equals("new"))
                assertArrayEquals(new byte[]{1}, Files.readAllBytes(dest.toPath().resolve(CARD + "card.properties")));
            card.restore(dest, cancelled);
            assertEquals(expected, tree(dest));
            assertEquals(expected, tree(unpack(export(dest)).root));
            assertEquals(expected, tree(card.root));
            noPending(dest);
        }
    }

    @Test public void liveDiskSessionPendingCompactAndUnknownFilesEachPreventAllMachineMerges() throws Exception {
        File source = original();
        put(source, CARD + "icon.png", MARKER);
        put(source, "zaurus/data/" + ID + "/existing", MARKER);
        put(source, "zaurus/system/existing", MARKER);
        HandheldBackup card = unpack(export(source));
        for (String local : new String[]{RAW, DISK, SESSION, NAND, PENDING,
                MACHINE + "unknown", MACHINE + "extra/current"}) {
            File dest = temporary.newFolder();
            byte[] old = {6};
            put(dest, local, local.equals(DISK) ? extents(0, 65536) : old);
            put(dest, CARD + "game.ipk", old);
            put(dest, "zaurus/data/" + ID + "/existing", old);
            put(dest, "zaurus/system/existing", old);
            Map<String, String> before = tree(dest);
            card.restore(dest, cancelled);
            assertEquals(local, before, tree(dest));
            assertArrayEquals(old, Files.readAllBytes(dest.toPath().resolve(CARD + "game.ipk")));
            assertArrayEquals(old, Files.readAllBytes(dest.toPath().resolve("zaurus/data/" + ID + "/existing")));
            assertArrayEquals(old, Files.readAllBytes(dest.toPath().resolve("zaurus/system/existing")));
            assertArrayEquals(MARKER, Files.readAllBytes(dest.toPath().resolve(CARD + "icon.png")));
            noPending(dest);
        }
    }

    @Test public void matchingDiskAloneCannotInheritASessionOrJournalOnRetry() throws Exception {
        HandheldBackup card = unpack(export(original()));
        File dest = temporary.newFolder();
        card.restore(dest, cancelled);
        Files.delete(dest.toPath().resolve(SESSION));
        Files.delete(dest.toPath().resolve(JOURNAL));
        put(dest, NAND, new byte[]{10});
        Map<String, String> before = tree(dest);
        card.restore(dest, cancelled);
        assertEquals(before, tree(dest));
    }

    @Test public void pendingIdentityTravelsWithTheCheckpointAndAnInvalidLiveIdCannotBeBypassed() throws Exception {
        File source = original(), dest = temporary.newFolder();
        Files.move(source.toPath().resolve(IDENTITY), source.toPath().resolve(PENDING));
        unpack(export(source)).restore(dest, cancelled);
        assertEquals(tree(source), tree(dest));
        put(source, IDENTITY, new byte[32]);
        assertThrows(IOException.class, () -> export(source));
        put(source, IDENTITY, MARKER);
        assertThrows(IOException.class, () -> export(source));
    }

    @Test public void unlaunchedGameAndEmptyMachineRemainExportable() throws Exception {
        File source = temporary.newFolder();
        packageFiles(source);
        for (boolean empty : new boolean[]{false, true}) {
            if (empty) Files.createDirectories(source.toPath().resolve(MACHINE));
            File dest = temporary.newFolder();
            unpack(export(source)).restore(dest, cancelled);
            assertEquals(empty, new File(dest, MACHINE).isDirectory());
            assertTrue(new File(dest, CARD + "game.ipk").isFile());
        }
    }

    @Test public void sidecarsOutsideTheMachineKeepTheirOriginalNames() throws Exception {
        File source = original();
        put(source, CARD + "other/microdrive.img", MARKER);
        put(source, CARD + "other/microdrive.extents", new byte[]{1});
        HandheldBackup card = unpack(export(source));
        File dest = temporary.newFolder();
        card.restore(dest, cancelled);
        assertArrayEquals(MARKER, Files.readAllBytes(dest.toPath().resolve(CARD + "other/microdrive.img")));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(dest.toPath().resolve(CARD + "other/microdrive.extents")));
    }

    @Test public void missingBackingOrDamagedDiskDoesNotOpenTheProvider() throws Exception {
        for (String missing : new String[]{DISK, NAND, SESSION, IDENTITY, "corrupt", "short raw"}) {
            File root = original();
            if (missing.equals("corrupt")) put(root, DISK, MARKER);
            else if (missing.equals("short raw")) put(root, RAW, MARKER);
            else Files.delete(root.toPath().resolve(missing));
            assertThrows(IOException.class, () -> archive.export(root, Collections.emptyList(), temporary.getRoot(),
                    () -> { throw new AssertionError("Provider was opened"); }));
        }
    }

    // A self-consistent ZIP exercises machine checks beyond the ordinary manifest check.
    private static byte[] crafted(Map<String, byte[]> files, boolean validHash) throws Exception {
        JsonObject manifest = new JsonObject(), hashes = new JsonObject();
        manifest.addProperty("version", 2);
        manifest.addProperty("id", UUID.randomUUID().toString());
        manifest.add("games", new JsonObject());
        manifest.add("files", hashes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue());
                zip.closeEntry();
                hashes.addProperty(file.getKey(), validHash || !file.getKey().equals(DISK)
                        ? SourceIdentity.hex(MessageDigest.getInstance("SHA-256").digest(file.getValue())) : "wrong");
            }
            zip.putNextEntry(new ZipEntry(LibraryArchive.MANIFEST));
            zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private void rejectZip(Map<String, byte[]> files, boolean validHash) throws Exception {
        byte[] bytes = crafted(files, validHash);
        File cache = temporary.newFolder();
        assertThrows(IOException.class, () -> archive.unpack(new ByteArrayInputStream(bytes), cache));
        assertArrayEquals(new String[0], cache.list());
    }

    @Test public void orphanCheckpointsWithDifferentNamesAndDualDisksAreRejected() throws Exception {
        for (String name : new String[]{"machine.frond", "session.frond", "saved.frond"}) {
            Map<String, byte[]> files = new HashMap<>();
            files.put(CARD + "card.properties", MARKER);
            files.put(MACHINE + name, MARKER);
            files.put(DISK, extents(0));
            files.put(IDENTITY, ID.substring(0, 32).getBytes(StandardCharsets.US_ASCII));
            rejectZip(files, true);
            files.put(NAND, MARKER);
            assertTrue(new File(unpack(crafted(files, true)).root, MACHINE + name).isFile());
            files.remove(DISK);
            rejectZip(files, true);
            files.put(DISK, extents(0));
            files.put(RAW, MARKER);
            rejectZip(files, true);
            files.remove(RAW);
            files.put(NAND, new byte[0]);
            rejectZip(files, true);
        }
    }

    @Test public void corruptCompactDataFailsEvenWithRecalculatedChecksums() throws Exception {
        Map<String, byte[]> files = new HashMap<>();
        files.put(CARD + "card.properties", MARKER);
        byte[] valid = extents(0);
        files.put(DISK, valid);
        rejectZip(files, false);
        for (byte[] corrupt : new byte[][]{new byte[12], Arrays.copyOf(valid, 65), Arrays.copyOf(valid, valid.length - 1),
                Arrays.copyOf(valid, valid.length + 1), extents(0, 0), extents(65536, 0), extents(-2), extents(1),
                extents(ZaurusDiskBackup.SIZE)}) {
            files.put(DISK, corrupt);
            rejectZip(files, true);
        }
    }

    @Test public void changedAddedAndLostFilesAfterPreviewCannotLeavePartialSaves() throws Exception {
        File source = original();
        put(source, "zaurus/system/marker", MARKER);
        put(source, "zaurus/data/" + ID + "/marker", MARKER);
        HandheldBackup card = unpack(export(source));
        for (boolean fresh : new boolean[]{false, true}) {
            File dest = temporary.newFolder();
            Path live = dest.toPath().resolve(MACHINE);
            if (!fresh) Files.createDirectories(live);
            for (String path : new String[]{SESSION, JOURNAL, DISK, MACHINE + "added", MACHINE + "extra/empty"}) {
                Path file = card.root.toPath().resolve(path);
                if (path.equals(JOURNAL) || path.endsWith("/empty")) Files.delete(file);
                else put(card.root, path, path.equals(DISK) ? extents(65536) : new byte[]{1, 2, 3});
                assertThrows(IOException.class, () -> card.restore(dest, cancelled));
                if (fresh) assertFalse(new File(dest, CARD).exists());
                else assertArrayEquals(new String[0], live.toFile().list());
                assertFalse(new File(dest, "zaurus/system/marker").exists());
                assertFalse(new File(dest, "zaurus/data/" + ID + "/marker").exists());
                noPending(dest);
                if (path.endsWith("/added")) Files.delete(file);
                else if (path.endsWith("/empty")) Files.createDirectory(file);
                else put(card.root, path, Files.readAllBytes(source.toPath().resolve(path)));
            }
            card.restore(dest, cancelled);
            assertEquals(tree(source), tree(dest));
        }
    }

    // Act at the destination recheck after the ordinary missing game file arrives.
    // No background writer, timers or dependence on the order of machine entries.
    private static File onCardCopy(File root, Runnable action) throws IOException {
        return new File(root.getCanonicalPath()) {
            @Override public File getCanonicalFile() { return this; }
            @Override public Path toPath() {
                if (new File(root, CARD + "game.ipk").isFile()) action.run();
                return super.toPath();
            }
        };
    }

    @Test public void lateCancellationOrANewLocalSavePreventsPublication() throws Exception {
        HandheldBackup card = unpack(export(original()));
        File dest = temporary.newFolder();
        put(dest, CARD + "card.properties", MARKER);
        File cancelAtCopy = onCardCopy(dest, () -> cancelled.set(true));
        assertThrows(CancellationException.class, () -> card.restore(cancelAtCopy, cancelled));
        assertFalse(new File(dest, MACHINE).exists());
        noPending(dest);
        cancelled.set(false);
        Files.delete(dest.toPath().resolve(CARD + "game.ipk"));
        File saveAtCopy = onCardCopy(dest, () -> {
            try { put(dest, MACHINE + "local", MARKER); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        });
        card.restore(saveAtCopy, cancelled);
        assertArrayEquals(new String[]{"local"}, new File(dest, MACHINE).list());
        noPending(dest);
    }

    @Test public void symlinksCannotRedirectExportRestoreOrMachineStaging() throws Exception {
        File source = original(), other = temporary.newFolder(), dest = temporary.newFolder();
        Path outside = put(other, "private", MARKER);
        HandheldBackup card = unpack(export(source));
        Path live = dest.toPath().resolve(MACHINE);
        Files.createDirectories(live.getParent());
        Files.createSymbolicLink(live, other.toPath());
        assertThrows(IOException.class, () -> card.restore(dest, cancelled));
        Files.delete(live);
        Files.createSymbolicLink(live, other.toPath().resolve("missing"));
        assertThrows(IOException.class, () -> card.restore(dest, cancelled));
        Files.delete(live);
        Path inside = card.root.toPath().resolve(MACHINE + "extra/notes");
        Files.delete(inside);
        Files.createSymbolicLink(inside, outside);
        assertThrows(IOException.class, () -> card.restore(dest, cancelled));
        assertFalse(Files.exists(live));
        noPending(dest);
        Files.delete(inside);
        Path disk = source.toPath().resolve(DISK);
        Files.delete(disk);
        Files.createSymbolicLink(disk, outside);
        assertThrows(IOException.class, () -> export(source));
        Files.delete(disk);
        assertArrayEquals(MARKER, Files.readAllBytes(outside));
        assertArrayEquals(new String[]{"private"}, other.list());
    }

    @Test public void cancellationAndInterruptionAllowRetryWithTheSamePreview() throws Exception {
        File dest = temporary.newFolder();
        byte[] zip = export(original());
        HandheldBackup card = unpack(zip);
        packageFiles(dest);
        cancelled.set(true);
        assertThrows(CancellationException.class, () -> card.restore(dest, cancelled));
        assertThrows(CancellationException.class, () -> unpack(zip));
        cancelled.set(false);
        Thread.currentThread().interrupt();
        try { assertThrows(CancellationException.class, () -> card.restore(dest, cancelled)); }
        finally { Thread.interrupted(); }
        assertFalse(new File(dest, MACHINE).exists());
        noPending(dest);
        card.restore(dest, cancelled);
        assertEquals(tree(card.root), tree(dest));
    }
}
