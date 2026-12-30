// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.net.Uri;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

import static org.junit.Assert.*;
import static ru.playsoftware.j2meloader.applist.FolderPlatforms.*;

public class FolderPlatformsTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test public void javaAndCarrierPlaceholdersNeedNoProviderOrContext() {
        List<AppItem> rows = new ArrayList<>();
        for (String path : new String[]{"pending_abc", "pending_33_abc", "pending_34_abc",
                "pending_50_abc", "pending_51_abc", "pending_999_abc"}) {
            AppItem row = new AppItem(path, "Test", "", "");
            row.setSourceKey("file:///games/" + path);
            row.setPreparationState("indexed");
            rows.add(row);
        }
        assertTrue(installedForRemoval(null, rows).isEmpty());
        assertTrue(inspect(null, Collections.emptyList()).installed().isEmpty());
    }

    @Test public void onlySharedPackageDirectoriesShareAShelfRead() {
        assertEquals(shelf(6), shelf(7));
        assertEquals(shelf(13), shelf(84));
        assertNotEquals(shelf(19), shelf(20));
        assertNotEquals(shelf(25), shelf(26));
        assertNotEquals(shelf(63), shelf(64));
        assertNotEquals(shelf(85), shelf(86));
    }

    @Test public void directGamePackagesUseTheirOwnStorageAndExactExtension() {
        assertEquals("dingoo", engine(6, "demo.APP"));
        assertEquals("dingoo", engine(7, "demo.c2s"));
        assertEquals("supervision", engine(10, "demo.SV"));
        assertEquals("megaduck", engine(11, "demo.md2"));
        assertEquals("mre", engine(17, "demo.vxp"));
        assertEquals("tizen", engine(35, "demo.wgt"));
        assertEquals("snowfish", engine(70, "demo.app"));
        assertEquals("prizm", engine(86, "demo.g3a"));
        assertEquals("zune", engine(90, "demo.ccgame"));
        assertNull(engine(6, "demo.cc"));
        assertNull(engine(7, "demo.app"));
        assertNull(engine(10, "demo.sv.bak"));
        assertNull(engine(85, "demo.g3a"));
        assertNull(engine(90, "demo.zcp"));
        assertNull(engine(17, null));
    }

    @Test public void gp32AllowsOnlyLoosePortableGxbWithoutSetup() {
        String enabled = BuildConfig.GP32_PROBE && BuildConfig.GP32_PORTABLE ? "gp32" : null;
        assertEquals(enabled, engine(9, "Program.GxB"));
        assertEquals(enabled, engine(9, "demo.v1.gxb"));
        assertEquals(OK, dependency(9, folder.getRoot()));
        assertArrayEquals(new String[0], folder.getRoot().list());
        for (String name : new String[]{".gxb", "demo.gxb.bak", "demo.gxb ", "demo.gxb.zip",
                "games.zip/demo.gxb", "dir\\demo.gxb", "bios.bin", "raw.fxe", "game.fpk", "card.smc"}) {
            assertNull(name, engine(9, name));
        }
        for (int id = 0; id < LibraryQuery.PLATFORMS.length; id++) {
            if (id != 9) assertNull(engine(id, "demo.gxb"));
        }
    }

    @Test public void archivesJavaFirmwareAndTargetChoicesNeverGetAnAutomaticRoute() {
        for (int id = 0; id < LibraryQuery.PLATFORMS.length; id++) {
            for (String ext : new String[]{"jar", "jad", "jam", "kjx", "mpn", "zip", "7z", "rar",
                    "rom", "bin", "gk", "gam", "gm", "egpc", "u1", "pfi", "swf", "hex", "deb", "py"}) {
                assertNull(id + " / " + ext, engine(id, "game." + ext));
            }
        }
    }

    @Test public void providerMustOptInWithoutFallingBackToInteractiveInstall() throws IOException {
        ExternalLibrary.PackageProvider interactive = new ExternalLibrary.PackageProvider() {
            @Override public List<AppItem> read(Context context) { return Collections.emptyList(); }
            @Override public ExternalLibrary.Item install(Context context, Uri uri) {
                throw new AssertionError("Interactive install can replace an existing package");
            }
        };
        String digest = newPackageId(folder.getRoot(), "supervision", new ByteArrayInputStream(new byte[]{1}));
        ExternalLibrary.NewPackage expected = new ExternalLibrary.NewPackage(10, "game.sv",
                new File(folder.getRoot(), "supervision/packages"), digest, () -> true);
        assertNull(interactive.installNew(null, null, expected));
        assertArrayEquals(new String[0], folder.getRoot().list());
    }

    @Test public void dependencyChecksDoNotCreateOrSelectSystemFiles() throws IOException {
        File root = folder.getRoot();
        assertEquals(OK, dependency(10, root));
        assertEquals(MISSING, dependency(59, root));
        assertEquals(MISSING, dependency(73, root));
        assertEquals(MISSING, dependency(77, root));
        assertArrayEquals(new String[0], root.list());

        File gnex = new File(folder.newFolder("gnex", "system"), "Kingston-2.12.rom");
        File exen = new File(folder.newFolder("exen", "system"), "gensimu.exe");
        File wqx = new File(folder.newFolder("wqx", "system"), "obj_lu.bin");
        // Generated sparse files exercise only the providers' presence and length checks.
        length(gnex, 1);
        length(exen, 405504);
        length(wqx, 24 * 1024 * 1024);
        assertEquals(OK, dependency(59, root));
        assertEquals(OK, dependency(73, root));
        assertEquals(OK, dependency(77, root));
        length(gnex, 0);
        length(exen, 405503);
        length(wqx, 1024);
        assertEquals(MISSING, dependency(59, root));
        assertEquals(REVIEW, dependency(73, root));
        assertEquals(MISSING, dependency(77, root));
        assertEquals(405503, exen.length());
    }

    private static void length(File file, int bytes) throws IOException {
        try (RandomAccessFile data = new RandomAccessFile(file, "rw")) {
            data.setLength(bytes);
        }
    }

    @Test public void otherUriCannotReplaceSameContentOrAnIncompletePackage() throws IOException {
        byte[] bytes = new byte[65537];
        bytes[bytes.length - 1] = 42;
        File copy = folder.newFile("copy.sv");
        Files.write(copy.toPath(), bytes);
        File root = folder.getRoot();
        String id = SourceIdentity.sha256(copy);
        assertEquals(id, newPackageId(root, "supervision", new ByteArrayInputStream(bytes)));
        File target = folder.newFolder("supervision", "packages", id);
        assertNull(newPackageId(root, "supervision", new ByteArrayInputStream(bytes)));
        File card = new File(target, "card.properties");
        byte[] original = {1, 2, 3};
        Files.write(card.toPath(), original);
        assertNull(newPackageId(root, "supervision", new ByteArrayInputStream(bytes)));
        assertArrayEquals(original, Files.readAllBytes(card.toPath()));
        assertEquals(id, newPackageId(root, "megaduck", new ByteArrayInputStream(bytes)));
        bytes[bytes.length - 1]++;
        String changed = newPackageId(root, "supervision", new ByteArrayInputStream(bytes));
        assertNotNull(changed);
        assertNotEquals(id, changed);
    }

    @Test public void cancellationDoesNotCreateAPackage() {
        Thread.currentThread().interrupt();
        try {
            assertThrows(InterruptedIOException.class, () -> newPackageId(folder.getRoot(),
                    "supervision", new ByteArrayInputStream(new byte[]{1})));
        } finally {
            Thread.interrupted();
        }
        assertArrayEquals(new String[0], folder.getRoot().list());
    }
}
