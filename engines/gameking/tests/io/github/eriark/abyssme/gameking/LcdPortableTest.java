// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.catalog.BrickSet;
import ru.playsoftware.j2meloader.catalog.MicrovisionCatalog;
import ru.playsoftware.j2meloader.catalog.LcdMachineSet;
import ru.playsoftware.j2meloader.catalog.RZoneCartridge;

import static org.junit.Assert.*;

public final class LcdPortableTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private File work;

    @Before public void setUp() throws IOException {
        work = Files.createTempDirectory(context.getCacheDir().toPath(), "lcd test ").toFile();
    }

    @After public void tearDown() throws IOException {
        for (File f : work.listFiles()) Files.delete(f.toPath());
        Files.delete(work.toPath());
    }

    private static void checkCommand(File command, String expected) throws IOException {
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(command.toPath()));
    }

    private void checkWiring(long crc, String software, int length, String wiring) throws IOException {
        MicrovisionCatalog entry = MicrovisionCatalog.find(context, crc);
        assertNotNull(entry);
        assertEquals(software, entry.software);
        File game = new File(work, "test µ.mv");
        Files.write(game.toPath(), new byte[length]);
        File command = MicrovisionGameActivity.portableCommand(work, game, entry);
        checkCommand(command, "microvsn\n" + wiring + "\n" + game.getCanonicalPath() + "\n");
    }

    @Test public void softwareListRetainsRawMasksAndResetsOmittedFeatures() throws IOException {
        checkWiring(0xb1632712L, "alienrdr", 2048, "500000,1,1,2730");
        checkWiring(0xbdd8660bL, "connect4o", 1024, "3000000,0,1,2730");
        checkWiring(0x796660e3L, "sprblock", 2048, "500000,1,1,3067");
        checkWiring(0x77a8f71bL, "seaduel", 2048, "350000,1,0,0");
        checkWiring(0x475a093dL, "microbrd", 1024, "3000000,0,0,0");
        checkWiring(0xbadbd0f8L, "bomber", 2048, "0,0,0,0");
    }

    @Test public void rawCartridgesUseDefaultsAndRejectOtherLengthsAndLineBreaks() throws IOException {
        File game = new File(work, "raw.bin");
        for (int length : new int[]{1024, 2048}) {
            Files.write(game.toPath(), new byte[length]);
            MicrovisionCatalog entry = MicrovisionCatalog.identify(context, game);
            assertNull(entry);
            File command = MicrovisionGameActivity.portableCommand(work, game, entry);
            checkCommand(command, "microvsn\n0,0,0,0\n" + game.getCanonicalPath() + "\n");
        }
        for (int length : new int[]{0, 1023, 1025, 2047, 2049}) {
            Files.write(game.toPath(), new byte[length]);
            assertThrows(IOException.class, () -> MicrovisionCatalog.identify(context, game));
        }
        for (String name : new String[]{"bad\nline", "bad\rline"}) {
            File bad = new File(work, name);
            Files.write(bad.toPath(), new byte[1024]);
            assertThrows(IOException.class, () -> MicrovisionGameActivity.portableCommand(work, bad, null));
        }
    }

    private static void region(ZipOutputStream zip, String name, int length, int value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        byte[] chunk = new byte[4096];
        Arrays.fill(chunk, (byte) value);
        for (int i = 0; i < length; i += chunk.length) zip.write(chunk, 0, Math.min(length - i, chunk.length));
        zip.closeEntry();
    }

    private File machine(int bin, int sound, int svg, String prefix) throws IOException {
        File file = new File(work, "installed.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            region(zip, "brke23p2.svg", svg, 3);
            if (sound >= 0) region(zip, prefix + "e23plusmarkii96in1.srom", sound, 2);
            region(zip, "brke23p2.bin", bin, 1);
        }
        return file;
    }

    @Test public void packedImagePreservesRegionOrderAndInstalledBytes() throws IOException {
        File source = machine(4096, 640, 1, "");
        BrickSet.normalize(source);
        byte[] installed = Files.readAllBytes(source.toPath());
        File command = LcdGameActivity.portableCommand(work, BrickSet.MACHINE, BrickSet.REGIONS, source);
        File packed = new File(work, "brke23p2.packed");
        checkCommand(command, "brke23p2\n\n" + packed.getCanonicalPath() + "\n");
        byte[] expected = new byte[4737];
        Arrays.fill(expected, 0, 4096, (byte) 1);
        Arrays.fill(expected, 4096, 4736, (byte) 2);
        expected[4736] = 3;
        assertArrayEquals(expected, Files.readAllBytes(packed.toPath()));
        assertArrayEquals(installed, Files.readAllBytes(source.toPath()));

        // Corrupt a stored program byte and retry with the previous scratch files still present.
        installed[2048] ^= 1;
        Files.write(source.toPath(), installed);
        reject(source);
    }

    private void checkSharp(String machine, LcdMachineSet set, String program, String melody) throws IOException {
        File game = new File(work, machine + ".zip");
        String first = null;
        for (boolean nested : new boolean[]{true, false}) {
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(game))) {
                if (nested) {
                    region(zip, "card/" + machine + ".SVG", 9, 3);
                    region(zip, "folder/" + program.toUpperCase(java.util.Locale.ROOT), 4096, 1);
                    if (melody != null) region(zip, melody, 256, 2);
                } else {
                    region(zip, program, 4096, 1);
                    if (melody != null) region(zip, melody, 256, 2);
                    region(zip, machine + ".svg", 9, 3);
                }
            }
            String id = set.normalize(game);
            if (first == null) first = id;
            assertEquals(first, id);
            byte[] before = Files.readAllBytes(game.toPath());
            File command = LcdGameActivity.portableCommand(work, machine, set, game);
            File packed = new File(work, machine + ".packed");
            checkCommand(command, machine + "\n\n" + packed.getCanonicalPath() + "\n");
            int offset = melody == null ? 4096 : 4352;
            byte[] expected = new byte[offset + 9];
            Arrays.fill(expected, 0, 4096, (byte) 1);
            Arrays.fill(expected, 4096, offset, (byte) 2);
            Arrays.fill(expected, offset, expected.length, (byte) 3);
            assertArrayEquals(expected, Files.readAllBytes(packed.toPath()));
            assertArrayEquals(before, Files.readAllBytes(game.toPath()));
            before[1024] ^= 1;
            Files.write(game.toPath(), before);
            assertThrows(IOException.class, () -> LcdGameActivity.portableCommand(work, machine, set, game));
            assertFalse(command.exists());
            assertFalse(packed.exists());
        }
    }

    @Test public void sharpLayoutsKeepTheirOriginalIdentityAndRejectChangedPayloads() throws IOException {
        checkSharp("tbatmana", LcdMachineSet.TIGER_BATMAN, "n81.program", "n81.melody");
        checkSharp("rzbatfor", RZoneCartridge.BATMAN.regions, "12_02.program", "12_02.melody");
        checkSharp("rztoshden", RZoneCartridge.TOSHINDEN.regions, "ml4", null);
        checkSharp("rzindy500", RZoneCartridge.INDY.regions, "10_22", null);
    }

    @Test public void tigerPrintedBackgroundLeavesDarkSegmentsVisible() {
        int[] pixels = {0xffd5d9c7, 0xff000000, 0xff6a6c63, 0xffffffff};
        int[] backing = {0xff85391a, 0xff123456, 0xff123456, 0xff123456};
        TigerArtwork.apply(backing, pixels);
        assertArrayEquals(new int[]{0xff85391a, 0xff000000, 0xff08192a, 0xff123456}, pixels);
        assertEquals(0xff123456, backing[2]);
    }

    private void reject(File source) {
        assertThrows(IOException.class, () -> LcdGameActivity.portableCommand(work, BrickSet.MACHINE, BrickSet.REGIONS, source));
        assertArrayEquals(new String[]{source.getName()}, work.list());
    }

    @Test public void refusesInvalidRegionsWithoutLeavingPartialFiles() throws IOException {
        reject(machine(4096, -1, 1, ""));
        reject(machine(4096, 640, 1, "nested/"));
        reject(machine(4095, 640, 1, ""));
        reject(machine(4097, 640, 1, ""));
        reject(machine(4096, 639, 1, ""));
        reject(machine(4096, 641, 1, ""));
        reject(machine(4096, 640, 0, ""));
        reject(machine(4096, 640, 2097153, ""));
    }
}
