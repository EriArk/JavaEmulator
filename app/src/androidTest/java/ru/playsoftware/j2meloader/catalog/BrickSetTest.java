/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BrickSetTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    private File fixture(Path root, String name, String prefix, boolean includeMelody) throws IOException {
        File file = root.resolve(name).toFile();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            List<String> entries = Arrays.asList("brke23p2.bin", "e23plusmarkii96in1.srom", "brke23p2.svg");
            if (!prefix.isEmpty()) Collections.reverse(entries);
            for (String entry : entries) {
                if (!includeMelody && entry.endsWith(".srom")) continue;
                zip.putNextEntry(new ZipEntry(prefix + entry));
                zip.write(new byte[entry.endsWith(".bin") ? 4096 : entry.endsWith(".srom") ? 640 : 80]);
                zip.closeEntry();
            }
        }
        return file;
    }

    @Test public void repackedMachineSharesIdentityAndRestoresWithState() throws Exception {
        Path root = Files.createTempDirectory(context.getCacheDir().toPath(), "brick-test");
        try {
            File one = fixture(root, "brke23p2.zip", "", true);
            String id = BrickSet.normalize(one);
            assertEquals(id, BrickSet.normalize(fixture(root, "repacked.zip", "machine/", true)));
            File lib = root.resolve("library").toFile(), restored = root.resolve("restore").toFile();
            HandheldBackup card = new HandheldBackup(lib, "brick", id, new Properties());
            Path dir = Files.createDirectories(new File(lib, card.card()).toPath());
            Files.copy(one.toPath(), dir.resolve("brke23p2.zip"));
            Files.write(dir.resolve("card.properties"), new byte[0]);
            byte[] state = {5, 3, 8};
            Files.write(Files.createDirectories(new File(lib, card.data()).toPath()).resolve("slot.gamekingstate"), state);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            AtomicBoolean cancel = new AtomicBoolean();
            LibraryArchive archive = new LibraryArchive(cancel);
            assertEquals(1, archive.write(lib, Collections.emptyList(), bytes));
            File stage = archive.unpack(new ByteArrayInputStream(bytes.toByteArray()), root.toFile());
            HandheldBackup.list(stage).get(0).restore(restored, cancel);
            assertArrayEquals(Files.readAllBytes(one.toPath()), Files.readAllBytes(new File(restored, card.card() + "/brke23p2.zip").toPath()));
            assertArrayEquals(state, Files.readAllBytes(new File(restored, card.data() + "/slot.gamekingstate").toPath()));
        } finally { LibraryArchive.remove(root.toFile()); }
    }

    @Test public void incompleteMachineReportsMissingRegion() throws Exception {
        Path root = Files.createTempDirectory(context.getCacheDir().toPath(), "brick-test");
        try {
            File missing = fixture(root, "missing.zip", "", false);
            try (ZipFile zip = new ZipFile(missing)) { assertTrue(BrickSet.recognizes(zip)); }
            try { BrickSet.normalize(missing); fail("Expected a missing region"); }
            catch (IOException error) { assertTrue(error.getMessage().contains("e23plusmarkii96in1.srom")); }
        } finally { LibraryArchive.remove(root.toFile()); }
    }
}
