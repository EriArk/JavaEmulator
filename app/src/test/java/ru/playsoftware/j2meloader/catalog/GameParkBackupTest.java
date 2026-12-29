// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Properties;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class GameParkBackupTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private static final String ID = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private static void write(Path directory, String name, byte... bytes) throws IOException {
        Files.write(Files.createDirectories(directory).resolve(name), bytes);
    }

    private HandheldBackup source(String engine) throws Exception {
        HandheldBackup card = new HandheldBackup(temporary.newFolder(), engine, ID, new Properties());
        write(card.root.toPath().resolve(card.card()), "card.properties");
        return card;
    }

    private static void migrated(Path data) throws Exception {
        byte[] disk = {1, 2, 3};
        write(data, "sd.qcow2", disk);
        write(data, "gph.legacy", MessageDigest.getInstance("SHA-256").digest(disk));
        write(data, "gph.files", (byte) 4);
        write(data, "slot.gphstate", (byte) 5);
    }

    @Test public void newCardAndMatchingPartialRestoreKeepTheCompleteSet() throws Exception {
        for (String engine : new String[]{"gp2x", "wiz", "caanoo"}) {
            HandheldBackup card = source(engine);
            Path from = card.root.toPath().resolve(card.data());
            migrated(from);
            for (boolean partial : new boolean[]{false, true}) {
                File root = temporary.newFolder();
                Path to = root.toPath().resolve(card.data());
                if (partial) write(to, "sd.qcow2", Files.readAllBytes(from.resolve("sd.qcow2")));
                card.restore(root, new AtomicBoolean());
                for (String name : new String[]{"sd.qcow2", "gph.legacy", "gph.files", "slot.gphstate"})
                    assertArrayEquals(name, Files.readAllBytes(from.resolve(name)), Files.readAllBytes(to.resolve(name)));
                assertTrue(new File(root, card.card() + "/card.properties").isFile());
            }
        }
    }

    @Test public void newerLocalProgressCannotInheritAnUnrelatedCardOrReceipt() throws Exception {
        HandheldBackup card = source("wiz");
        Path from = card.root.toPath().resolve(card.data());
        migrated(from);
        write(from, "extra", (byte) 6);
        for (String local : new String[]{"sd.qcow2", "gph.files", "slot.gphstate"}) {
            File root = temporary.newFolder();
            Path to = root.toPath().resolve(card.data());
            write(to, local, (byte) 9);
            card.restore(root, new AtomicBoolean());
            assertArrayEquals(new byte[]{9}, Files.readAllBytes(to.resolve(local)));
            assertTrue(to.resolve("extra").toFile().isFile());
            assertEquals(2, to.toFile().list().length);
        }
    }

    @Test public void oldCardAndStandaloneBackupStaySeparateInBothDirections() throws Exception {
        HandheldBackup card = source("gp2x");
        Path from = card.root.toPath().resolve(card.data());
        for (String local : new String[]{"sd.qcow2", "gph.files"}) {
            File root = temporary.newFolder();
            Path to = root.toPath().resolve(card.data());
            String backup = local.equals("sd.qcow2") ? "gph.files" : "sd.qcow2";
            Files.deleteIfExists(from.resolve(local));
            write(from, backup, (byte) 1);
            write(to, local, (byte) 2);
            card.restore(root, new AtomicBoolean());
            assertFalse(Files.exists(to.resolve(backup)));
            assertArrayEquals(new byte[]{2}, Files.readAllBytes(to.resolve(local)));
        }
    }

    @Test public void badOrCancelledRestoreDoesNotPublishTheGame() throws Exception {
        HandheldBackup card = source("caanoo");
        Path from = card.root.toPath().resolve(card.data());
        File root = temporary.newFolder();
        migrated(from);
        assertThrows(CancellationException.class, () -> card.restore(root, new AtomicBoolean(true)));
        for (String file : new String[]{"sd.qcow2", "gph.legacy", "gph.files"}) {
            migrated(from);
            Files.delete(from.resolve(file));
            assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
        }
        migrated(from);
        write(from, "sd.qcow2", (byte) 99);
        assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
        assertFalse(new File(root, card.data()).exists());
        assertFalse(new File(root, card.card()).exists());
    }

    @Test public void otherPlatformsStillMergeMissingFiles() throws Exception {
        HandheldBackup card = source("gp32");
        Path from = card.root.toPath().resolve(card.data());
        File root = temporary.newFolder();
        Path to = root.toPath().resolve(card.data());
        write(from, "gph.files", (byte) 5);
        write(to, "sd.qcow2", (byte) 1);
        card.restore(root, new AtomicBoolean());
        assertArrayEquals(new byte[]{5}, Files.readAllBytes(to.resolve("gph.files")));
    }
}
