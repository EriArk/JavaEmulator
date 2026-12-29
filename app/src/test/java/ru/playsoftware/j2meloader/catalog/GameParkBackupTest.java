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

    private static String progress(String engine) {
        return engine.startsWith("moto") ? "moto.files" : "nokia-arm-v1/gph.files";
    }

    private static String slot(String engine) {
        return engine.startsWith("moto") ? "slot.motostate" : "nokia-arm-v1/slot.gphstate";
    }

    private static void phone(Path root, String engine) throws Exception {
        byte[] sd = {8, 6, 4};
        write(root, "sd.qcow2", sd);
        write(root, "phone.legacy", MessageDigest.getInstance("SHA-256").digest(sd));
        Files.createDirectories(root.resolve(progress(engine)).getParent());
        Files.write(root.resolve(progress(engine)), new byte[]{3});
        Files.write(root.resolve(slot(engine)), new byte[]{7});
    }

    @Test public void phoneTransfersFillOnlyMatchingHistories() throws Exception {
        for (String engine : new String[]{"maemo", "meego", "motoezx", "motomagx"}) {
            HandheldBackup card = source(engine);
            Path from = card.root.toPath().resolve(card.data());
            phone(from, engine);
            for (String member : new String[]{"sd.qcow2", "phone.legacy", progress(engine), slot(engine)}) {
                File root = temporary.newFolder();
                Path to = root.toPath().resolve(card.data());
                card.restore(root, new AtomicBoolean());
                for (String name : new String[]{"sd.qcow2", "phone.legacy", progress(engine), slot(engine)})
                    assertArrayEquals(name, Files.readAllBytes(from.resolve(name)), Files.readAllBytes(to.resolve(name)));
                Files.delete(to.resolve(member));
                card.restore(root, new AtomicBoolean());
                assertArrayEquals(member, Files.readAllBytes(from.resolve(member)), Files.readAllBytes(to.resolve(member)));
                File conflict = temporary.newFolder();
                Path local = conflict.toPath().resolve(card.data());
                Files.createDirectories(local.resolve(member).getParent());
                Files.write(local.resolve(member), new byte[]{99});
                card.restore(conflict, new AtomicBoolean());
                assertArrayEquals(new byte[]{99}, Files.readAllBytes(local.resolve(member)));
                for (String name : new String[]{"sd.qcow2", "phone.legacy", progress(engine), slot(engine)})
                    if (!name.equals(member)) assertFalse(name, Files.exists(local.resolve(name)));
            }
        }
    }

    @Test public void originalPhoneDiskAndNewFilesCannotBeSplicedByRestore() throws Exception {
        for (String engine : new String[]{"maemo", "meego", "motoezx", "motomagx"}) {
            for (boolean original : new boolean[]{true, false}) {
                HandheldBackup card = source(engine);
                Path from = card.root.toPath().resolve(card.data());
                File root = temporary.newFolder();
                Path local = root.toPath().resolve(card.data());
                String incoming = original ? "sd.qcow2" : progress(engine);
                String keep = original ? progress(engine) : "sd.qcow2";
                Files.createDirectories(from.resolve(incoming).getParent());
                Files.createDirectories(local.resolve(keep).getParent());
                Files.write(from.resolve(incoming), new byte[]{5});
                Files.write(local.resolve(keep), new byte[]{6});
                card.restore(root, new AtomicBoolean());
                assertFalse(Files.exists(local.resolve(incoming)));
                assertArrayEquals(new byte[]{6}, Files.readAllBytes(local.resolve(keep)));
            }
        }
    }

    @Test public void badPhoneTransfersFailBeforePublication() throws Exception {
        for (String engine : new String[]{"maemo", "meego", "motoezx", "motomagx"}) {
            HandheldBackup card = source(engine);
            File root = temporary.newFolder();
            Path from = card.root.toPath().resolve(card.data());
            for (String name : new String[]{"sd.qcow2", "phone.legacy", progress(engine)}) {
                phone(from, engine);
                Files.delete(from.resolve(name));
                assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
            }
            phone(from, engine);
            write(from, "sd.qcow2", (byte) 88);
            assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
            phone(from, engine);
            write(from, "sd.new", (byte) 9);
            assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
            assertFalse(new File(root, card.data()).exists());
            assertFalse(new File(root, card.card()).exists());
        }
    }

    @Test public void invalidNestedNokiaDirectoryCannotAcceptFiles() throws Exception {
        HandheldBackup card = source("maemo");
        Path from = card.root.toPath().resolve(card.data());
        File root = temporary.newFolder();
        Path local = root.toPath().resolve(card.data());
        phone(from, "maemo");
        write(local, "nokia-arm-v1", (byte) 1);
        assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
        assertFalse(Files.exists(local.resolve("sd.qcow2")));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(local.resolve("nokia-arm-v1")));
    }

    @Test public void aForeignBackupCannotInvalidateALocalTransfer() throws Exception {
        for (String engine : new String[]{"maemo", "motomagx"}) {
            HandheldBackup card = source(engine);
            Path from = card.root.toPath().resolve(card.data());
            File root = temporary.newFolder();
            Path local = root.toPath().resolve(card.data());
            phone(local, engine);
            write(from, "unrelated", (byte) 1);
            card.restore(root, new AtomicBoolean());
            assertFalse(Files.exists(local.resolve("unrelated")));
            assertArrayEquals(new byte[]{3}, Files.readAllBytes(local.resolve(progress(engine))));
        }
    }

    @Test public void linksCannotSupplyOrRedirectRestoredSaves() throws Exception {
        HandheldBackup card = source("maemo");
        Path from = card.root.toPath().resolve(card.data());
        File root = temporary.newFolder();
        Path local = root.toPath().resolve(card.data());
        phone(from, "maemo");
        Path outside = temporary.newFile().toPath();
        Files.createSymbolicLink(from.resolve("unexpected"), outside);
        assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
        assertFalse(Files.exists(local));
        Files.delete(from.resolve("unexpected"));
        Files.createDirectories(local);
        Files.createSymbolicLink(local.resolve("nokia-arm-v1"), outside);
        assertThrows(IOException.class, () -> card.restore(root, new AtomicBoolean()));
        assertFalse(Files.exists(local.resolve("sd.qcow2")));
        assertEquals(0, Files.size(outside));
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
