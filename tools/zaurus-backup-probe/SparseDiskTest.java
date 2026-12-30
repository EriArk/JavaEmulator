// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.system.Os;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.catalog.ZaurusBackupTest.*;

/** Exercise Linux SEEK_DATA on real sparse files outside the Android unit-test runner. */
public class SparseDiskTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final LibraryArchive archive = new LibraryArchive(cancelled);
    private static final long SIZE = ZaurusDiskBackup.SIZE;

    private static long allocated(RandomAccessFile file) throws IOException {
        long bytes = Os.allocated(file.getFD());
        assertTrue("allocated " + bytes, bytes >= 0 && bytes < 1 << 20);
        return bytes;
    }

    private File sparse(File root) throws IOException {
        File disk = put(root, RAW, new byte[0]).toFile();
        try (RandomAccessFile file = new RandomAccessFile(disk, "rw")) {
            file.setLength(SIZE);
            file.writeInt(0x12345678);
            file.seek(510);
            file.writeShort(0x55aa);
            file.seek(SIZE / 2 + 12000);
            file.writeInt(0x11223344);
            file.seek(SIZE - 4);
            file.writeInt(0x456789ab);
            System.out.println("Generated Microdrive bytes allocated " + allocated(file));
        }
        return disk;
    }

    private HandheldBackup roundTrip(File root) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertEquals(1, archive.export(root, Collections.emptyList(), temporary.getRoot(), () -> out));
        assertTrue(out.size() < 65536);
        System.out.println("ZIP bytes " + out.size());
        File stage = archive.unpack(new ByteArrayInputStream(out.toByteArray()), temporary.getRoot());
        assertFalse(new File(stage, RAW).exists());
        assertEquals(12 + 3 * (65536 + 8), new File(stage, DISK).length());
        return HandheldBackup.list(stage).get(0);
    }

    @Test public void occupiedChunksSurviveRetryReexportAndAChangedLiveDisk() throws Exception {
        File root = temporary.newFolder(), dest = temporary.newFolder();
        packageFiles(root);
        checkpoint(root);
        sparse(root);
        put(root, DISK, new byte[]{9}); // Stale copy after the live disk was installed.
        HandheldBackup card = roundTrip(root);
        packageFiles(dest);
        card.restore(dest, cancelled);
        card.restore(dest, cancelled);
        File again = temporary.newFolder();
        roundTrip(dest).restore(again, cancelled);
        File compact = new File(again, DISK), restored = new File(again, RAW);
        assertEquals(restored, io.github.eriark.abyssme.zaurus.StartSaved.open(again, new File(again, CARD + "game.ipk")));
        assertFalse(compact.exists());
        try (RandomAccessFile disk = new RandomAccessFile(restored, "rw")) {
            assertEquals(SIZE, disk.length());
            assertEquals(0x12345678, disk.readInt());
            disk.seek(SIZE / 4);
            assertEquals(0, disk.readInt());
            disk.seek(SIZE / 2 + 12000);
            assertEquals(0x11223344, disk.readInt());
            disk.seek(SIZE - 4);
            assertEquals(0x456789ab, disk.readInt());
            System.out.println("Decoded Microdrive bytes allocated " + allocated(disk));
            disk.seek(0);
            disk.writeInt(42);
        }
        Files.delete(new File(again, MACHINE + "machine.frond").toPath());
        card.restore(again, cancelled);
        assertFalse(compact.exists());
        assertFalse(new File(again, MACHINE + "machine.frond").exists());
        try (RandomAccessFile disk = new RandomAccessFile(restored, "r")) {
            assertEquals(42, disk.readInt());
        }
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(new File(root, DISK).toPath()));
    }

    @Test public void diskAloneWithTrailingHolesStopsAtEnxio() throws Exception {
        File root = temporary.newFolder(), dest = temporary.newFolder();
        packageFiles(root);
        File disk = put(root, RAW, new byte[0]).toFile();
        try (RandomAccessFile raw = new RandomAccessFile(disk, "rw")) {
            raw.setLength(SIZE);
            raw.writeInt(17);
            allocated(raw);
        }
        File direct = temporary.newFile();
        ZaurusDiskBackup.encode(disk, direct);
        assertEquals(12 + 65536 + 8, direct.length());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertEquals(1, archive.write(root, Collections.emptyList(), bytes));
        File stage = archive.unpack(new ByteArrayInputStream(bytes.toByteArray()), temporary.getRoot());
        HandheldBackup.list(stage).get(0).restore(dest, cancelled);
        assertArrayEquals(Files.readAllBytes(direct.toPath()), Files.readAllBytes(new File(dest, DISK).toPath()));
    }

    @Test public void cancelledEncodingDoesNotOpenProviderAndCanBeRetried() throws Exception {
        File root = temporary.newFolder();
        packageFiles(root);
        File disk = sparse(root);
        Os.cancelOnSeek = cancelled;
        try {
            assertThrows(CancellationException.class, () -> archive.export(root, Collections.emptyList(),
                    temporary.getRoot(), () -> { throw new AssertionError("Provider was opened"); }));
        } finally { Os.cancelOnSeek = null; }
        cancelled.set(false);
        assertThrows(IOException.class, () -> ZaurusDiskBackup.encode(disk, temporary.newFile(), cancelled, 65536));
        roundTrip(root);
    }
}
