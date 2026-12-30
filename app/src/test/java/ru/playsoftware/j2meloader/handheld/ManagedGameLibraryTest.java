// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.content.Context;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import ru.playsoftware.j2meloader.catalog.ExternalLibrary.NewPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

import static org.junit.Assert.*;

public class ManagedGameLibraryTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private static final byte[] ORIGINAL = {1, 2, 3};
    private static final byte[] CHANGED = {1, 2, 4};

    private static class Probe extends ManagedGameLibrary {
        final File packages;
        int inspections;
        String inspectedId;
        boolean competingInstall;

        Probe(File packages) {
            super("probe", null);
            this.packages = packages;
        }

        @Override protected File root(Context context) { return packages; }
        @Override protected String platformName(Properties p) { return "Probe"; }
        @Override protected int platformId(Properties p) { return 10; }
        @Override protected String variant(Properties p) { return "Test"; }
        @Override protected String filename(Properties p) { return "game.sv"; }
        @Override protected int firstCardId() { throw new AssertionError("Unexpected card"); }
        @Override protected boolean refreshContentOnImport(Properties p) {
            throw new AssertionError("Unexpected reimport");
        }
        @Override protected String inspect(Context context, File file, String name, Properties p) throws IOException {
            inspections++;
            String id = inspectedId == null ? SourceIdentity.sha256(file) : inspectedId;
            if (competingInstall) existing(packages, id);
            return id;
        }
        void reject(NewPackage expected, byte[] reopened) throws IOException {
            assertNull(installStream(null, expected.displayName, "second", new ByteArrayInputStream(reopened),
                    false, expected));
        }
    }

    private String digest(byte[] bytes) throws IOException {
        File copy = folder.newFile();
        Files.write(copy.toPath(), bytes);
        return SourceIdentity.sha256(copy);
    }

    private static void existing(File packages, String id) throws IOException {
        Path dir = Files.createDirectory(packages.toPath().resolve(id));
        Files.write(dir.resolve("game.sv"), CHANGED);
        Files.write(dir.resolve("card.properties"), new byte[]{5, 6});
        Files.write(dir.resolve("save"), new byte[]{7});
    }

    private static void assertPreserved(File packages, String id) throws IOException {
        assertArrayEquals(new String[]{id}, packages.list());
        Path dir = packages.toPath().resolve(id);
        assertArrayEquals(CHANGED, Files.readAllBytes(dir.resolve("game.sv")));
        assertArrayEquals(new byte[]{5, 6}, Files.readAllBytes(dir.resolve("card.properties")));
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(dir.resolve("save")));
    }

    @Test public void changedSecondOpenIsRejectedBeforeInspectionEvenWhenItMatchesAnotherGame() throws IOException {
        Probe probe = new Probe(folder.newFolder());
        NewPackage expected = new NewPackage(10, "game.sv", probe.packages, digest(ORIGINAL), () -> true);
        probe.reject(expected, CHANGED);
        assertArrayEquals(new String[0], probe.packages.list());
        String other = digest(CHANGED);
        existing(probe.packages, other);
        probe.reject(expected, CHANGED);
        assertEquals(0, probe.inspections);
        assertPreserved(probe.packages, other);
    }

    @Test public void inspectionCannotRedirectAnApprovedImportOrMergeIntoALateInstall() throws IOException {
        Probe probe = new Probe(folder.newFolder());
        NewPackage expected = new NewPackage(10, "game.sv", probe.packages, digest(ORIGINAL), () -> true);
        probe.inspectedId = digest(CHANGED);
        probe.reject(expected, ORIGINAL);
        assertArrayEquals(new String[0], probe.packages.list());
        probe.inspectedId = null;
        probe.reject(new NewPackage(11, "game.sv", probe.packages, expected.sha256, () -> true), ORIGINAL);
        assertArrayEquals(new String[0], probe.packages.list());
        probe.competingInstall = true;
        probe.reject(expected, ORIGINAL);
        assertEquals(3, probe.inspections);
        assertPreserved(probe.packages, expected.sha256);
    }

    @Test public void changedStorageOrDocumentStopsBeforeInspection() throws IOException {
        Probe probe = new Probe(folder.newFolder());
        String hash = digest(ORIGINAL);
        probe.reject(new NewPackage(10, "game.sv", folder.newFolder(), hash, () -> true), ORIGINAL);
        probe.reject(new NewPackage(10, "game.sv", probe.packages, hash, () -> false), ORIGINAL);
        assertEquals(0, probe.inspections);
        assertArrayEquals(new String[0], probe.packages.list());
    }

    @Test public void finalClaimRejectsEvenAnEmptyDirectoryAndMovesNestedFilesOnlyToANewOne() throws IOException {
        File stage = folder.newFolder();
        Path content = Files.createDirectory(stage.toPath().resolve("content"));
        Files.write(content.resolve("game"), ORIGINAL);
        Files.write(stage.toPath().resolve("card.properties"), new byte[]{9});
        File occupied = folder.newFolder();
        assertFalse(ManagedGameLibrary.publishNew(stage, occupied));
        assertArrayEquals(new String[0], occupied.list());
        File other = folder.newFolder();
        existing(other, "existing");
        assertFalse(ManagedGameLibrary.publishNew(stage, new File(other, "existing")));
        assertPreserved(other, "existing");
        File target = new File(other, "new");
        assertTrue(ManagedGameLibrary.publishNew(stage, target));
        assertArrayEquals(ORIGINAL, Files.readAllBytes(target.toPath().resolve("content/game")));
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(target.toPath().resolve("card.properties")));
        assertArrayEquals(new String[0], stage.list());
    }
}
