// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import androidx.test.platform.app.InstrumentationRegistry;
import io.github.eriark.abyssme.gameking.bridge.BuildConfig;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.catalog.BrickSet;
import ru.playsoftware.j2meloader.catalog.LcdMachineSet;
import ru.playsoftware.j2meloader.catalog.RZoneCartridge;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public final class PortableCoreTest {
    private File work;

    @Before public void setUp() throws Exception {
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        work = Files.createTempDirectory(cache.toPath(), "pocket test ").toFile();
    }

    @After public void tearDown() throws Exception {
        for (File f : work.listFiles()) Files.delete(f.toPath());
        Files.delete(work.toPath());
    }

    @Test public void onlySupportedMachinesUseTheNewCoreAndKeepOldSessions() throws Exception {
        String[] supported = {"gameking", "hartung", "epoch", "microvision", "brick", "tigerlcd", "rzone", "gamecom"};
        assertFalse(GameKingGameActivity.hasOnlyLegacyState(work));
        for (String name : supported)
            assertEquals(BuildConfig.HAS_PORTABLE, GameKingGameActivity.usePortable(name, work));
        assertEquals(!BuildConfig.HAS_MAME, GameKingGameActivity.usePortable("vsmile", work));
        assertEquals(!BuildConfig.HAS_MAME, GameKingGameActivity.usePortable("leapster", work));
        assertFalse(GameKingGameActivity.usePortable("gamewatch", work));
        File legacy = new File(work, "slot.gamekingstate");
        Files.write(legacy.toPath(), new byte[]{1});
        assertTrue(GameKingGameActivity.hasOnlyLegacyState(work));
        assertEquals(!BuildConfig.HAS_MAME, GameKingGameActivity.usePortable("vsmile", work));
        for (String name : supported)
            assertEquals(!BuildConfig.HAS_MAME, GameKingGameActivity.usePortable(name, work));
        Files.write(new File(work, "slot.pocketstate").toPath(), new byte[]{2});
        assertEquals(BuildConfig.HAS_PORTABLE, GameKingGameActivity.usePortable("vsmile", work));
        assertFalse(GameKingGameActivity.hasOnlyLegacyState(work));
        for (String name : supported)
            assertEquals(BuildConfig.HAS_PORTABLE, GameKingGameActivity.usePortable(name, work));
        Files.delete(legacy.toPath());
        assertEquals(BuildConfig.HAS_PORTABLE, GameKingGameActivity.usePortable("vsmile", work));
        for (String name : supported)
            assertEquals(BuildConfig.HAS_PORTABLE, GameKingGameActivity.usePortable(name, work));
    }

    private int[] frame(int[] previous) throws InterruptedException {
        return frame(48 * 32, previous);
    }

    private int[] frame(int size, int[] previous) throws InterruptedException {
        int[] pixels = new int[size];
        long start = System.nanoTime();
        do {
            if (PocketCore.frame(pixels) && !java.util.Arrays.equals(previous, pixels)) return pixels;
            Thread.sleep(10);
        } while (System.nanoTime() - start < 3000000000L);
        throw new AssertionError("No new handheld frame");
    }

    @Test public void vSmilePresentsCompletedFramesAndProtectsLastSaveOnFault() throws Exception {
        assumeTrue(BuildConfig.HAS_PORTABLE);
        String dir = work.getAbsolutePath();
        File boot = new File(work, "system file.bin");
        File cart = new File(work, "test.u3");
        File command = new File(work, "vsmile.portable");
        File portable = new File(work, "slot.pocketstate");
        File legacy = new File(work, "slot.gamekingstate");
        Files.write(legacy.toPath(), new byte[]{17});
        String fields = "vsmile\n" + boot.getAbsolutePath() + "\n";
        Files.write(command.toPath(), (fields + "\n").getBytes(StandardCharsets.UTF_8));
        assertFalse(PocketCore.start(command.getPath(), dir));
        // Original unSP program. Point the first bitmap line at a green pixel and loop.
        ByteBuffer system = ByteBuffer.allocate(2 << 20).order(ByteOrder.LITTLE_ENDIAN);
        system.putShort(2 * 0xfff7, (short) 0x4000);
        system.position(2 * 0x4000);
        for (int word : new int[]{
                0x9308, 0x6000, 0xd319, 0x0200,
                0x9308, 0x0200, 0xd319, 0x2814,
                0x9308, 0x0300, 0xd319, 0x2815,
                0x9308, 0x0089, 0xd319, 0x2813, 0xee41}) system.putShort((short) word);
        system.putShort(2 * 0x6000, (short) 0x03e0);
        Files.write(boot.toPath(), system.array());
        int[] pixels = new int[320 * 240];
        assertTrue(PocketCore.start(command.getPath(), dir));
        try {
            assertNull(PocketCore.error());
            assertFalse(PocketCore.frame(pixels));
            PocketCore.pause(false);
            assertEquals(0xff00ff00, frame(pixels.length, null)[0]);
            assertFalse(PocketCore.frame(new int[1]));
            assertEquals(0xff00ff00, frame(pixels.length, null)[0]);
            PocketCore.pause(true);
            assertTrue(PocketCore.checkpoint(dir, true));
            PocketCore.frame(pixels);
            assertFalse(PocketCore.frame(pixels));
            assertTrue(PocketCore.checkpoint(dir, false));
        } finally {
            PocketCore.stop();
        }
        byte[] saved = Files.readAllBytes(portable.toPath());
        ByteBuffer invalid = ByteBuffer.allocate(0x20000).order(ByteOrder.LITTLE_ENDIAN);
        invalid.putShort(2 * 0xfff7, (short) 0x4000);
        invalid.putShort(2 * 0x4000, (short) 0x5040);
        Files.write(cart.toPath(), invalid.array());
        Files.write(command.toPath(), (fields + cart.getAbsolutePath() + "\n").getBytes(StandardCharsets.UTF_8));
        assertTrue(PocketCore.start(command.getPath(), dir));
        try {
            assertFalse(PocketCore.checkpoint(dir, false));
            PocketCore.pause(false);
            long start = System.nanoTime();
            while (PocketCore.error() == null && System.nanoTime() - start < 3000000000L)
                Thread.sleep(5);
            assertEquals("V.Smile stopped at word 0x004000 (unsupported opcode 0x5040).", PocketCore.error());
            assertFalse(PocketCore.frame(pixels));
            assertFalse(PocketCore.checkpoint(dir, true));
        } finally {
            PocketCore.stop();
        }
        assertNull(PocketCore.error());
        assertFalse(PocketCore.frame(pixels));
        assertArrayEquals(saved, Files.readAllBytes(portable.toPath()));
        assertArrayEquals(new byte[]{17}, Files.readAllBytes(legacy.toPath()));
    }

    @Test public void gameComNeedsBothSystemFilesAndKeepsSlotPairsSeparate() throws Exception {
        assumeTrue(BuildConfig.HAS_PORTABLE);
        String dir = work.getAbsolutePath();
        File command = new File(work, "gamecom.portable");
        File primary = new File(work, "player one.tgc");
        File secondary = new File(work, "player two.bin");
        File legacy = new File(work, "slot.gamekingstate");
        Files.write(legacy.toPath(), new byte[]{17});
        byte[] internal = new byte[4096];
        internal[0x20] = (byte) 0x98; // JP $0020
        internal[0x22] = 0x20;
        Files.write(new File(work, "internal.bin").toPath(), internal);
        Files.write(command.toPath(), GameComActivity.portableCommand(work, null, null)
                .getBytes(StandardCharsets.UTF_8));
        assertFalse(PocketCore.start(command.getAbsolutePath(), dir));
        Files.write(new File(work, "external.bin").toPath(), new byte[262144]);
        Files.write(primary.toPath(), new byte[32768]);
        Files.write(secondary.toPath(), new byte[524288]);
        for (File[] slots : new File[][]{{null, null}, {primary, null}, {primary, secondary}, {secondary, primary}}) {
            Files.write(command.toPath(), GameComActivity.portableCommand(work, slots[0], slots[1])
                    .getBytes(StandardCharsets.UTF_8));
            assertTrue(PocketCore.start(command.getAbsolutePath(), dir));
            try {
                if (slots[0] != null) assertFalse(PocketCore.checkpoint(dir, false));
                PocketCore.pause(false);
                frame(200 * 160, null);
                PocketCore.pause(true);
                assertTrue(PocketCore.checkpoint(dir, true));
                assertTrue(PocketCore.checkpoint(dir, false));
            } finally {
                PocketCore.stop();
            }
            assertEquals(0, PocketCore.displaySlot());
            assertArrayEquals(new byte[]{17}, Files.readAllBytes(legacy.toPath()));
        }
    }

    @Test public void lcdMachinesOpenSynchronouslyAndKeepSeparateStates() throws Exception {
        assumeTrue(BuildConfig.HAS_PORTABLE);
        String dir = work.getPath();
        File game = new File(work, "diagnostic µ.mv");
        File state = new File(work, "slot.pocketstate");
        for (int size : new int[]{1024, 2048}) {
            Files.write(game.toPath(), new byte[size]);
            File command = MicrovisionGameActivity.portableCommand(work, game, null);
            assertTrue(PocketCore.start(command.getPath(), dir));
            try {
                if (state.exists()) assertFalse(PocketCore.checkpoint(dir, false));
                PocketCore.paddle(31);
                PocketCore.pause(false);
                assertEquals(0xffffffff, frame(16 * 16, null)[0]);
                PocketCore.pause(true);
                assertTrue(PocketCore.checkpoint(dir, true));
                assertTrue(PocketCore.checkpoint(dir, false));
            } finally {
                PocketCore.stop();
            }
        }
        // Write one LCD bit on COM0 SEG39. The external screen paints a small black mark.
        File image = new File(work, "display.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(image.toPath()))) {
            zip.putNextEntry(new ZipEntry("brke23p2.bin"));
            zip.write(new byte[]{0x50, 11, 0x71, 5, (byte) 0xe0, 4});
            zip.write(new byte[4096 - 6]);
            zip.putNextEntry(new ZipEntry("e23plusmarkii96in1.srom"));
            zip.write(new byte[640]);
            zip.putNextEntry(new ZipEntry("brke23p2.svg"));
            zip.write(("<svg width='252' height='360'><rect width='2' height='2'>"
                    + "<title>0.39</title></rect></svg>").getBytes(StandardCharsets.UTF_8));
        }
        for (int pass = 0; pass < 2; pass++) {
            File command = LcdGameActivity.portableCommand(work, BrickSet.MACHINE, BrickSet.REGIONS, image);
            assertTrue(PocketCore.start(command.getPath(), dir));
            try {
                Files.delete(command.toPath());
                Files.delete(new File(work, "brke23p2.packed").toPath());
                assertEquals(pass > 0, PocketCore.checkpoint(dir, false));
                PocketCore.pause(false);
                int[] pixels = frame(252 * 360, null);
                assertEquals(0xff000000, pixels[0]);
                assertEquals(0xffb3b5b8, pixels[pixels.length - 1]);
                PocketCore.pause(true);
                assertTrue(PocketCore.checkpoint(dir, true));
            } finally {
                PocketCore.stop();
            }
        }
    }

    private void sharp(String machine, LcdMachineSet regions, int width, String name, String melody)
            throws Exception {
        // Drive segment A0 directly from Start or the serial On pin.
        boolean tiger = regions == LcdMachineSet.TIGER_BATMAN;
        byte[] program = new byte[4096];
        int[] setup = tiger ? new int[]{0x5f, 0x60}
                : melody == null ? new int[]{0x63, 0x5f, 0x60}
                : new int[]{0x63, 0x62, 0x62, 0x62, 0x6d, 0x5f, 0x60};
        int pc = 0;
        for (int op : setup) {
            program[0xdc0 + pc] = (byte) op;
            pc = (pc >> 1) | ((pc & 3) % 3 == 0 ? 32 : 0);
        }
        for (int op : new int[]{melody == null ? 0x6a : 0x50, 0x10, 0x80 | pc}) {
            program[0xdc0 + pc] = (byte) op;
            pc = (pc >> 1) | ((pc & 3) % 3 == 0 ? 32 : 0);
        }
        File zip = new File(work, machine + ".zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
            out.putNextEntry(new ZipEntry("test/" + machine + ".svg"));
            out.write(("<svg width='" + width + "' height='360'><rect width='3' height='3'>"
                    + "<title>0.0." + (tiger ? 3 : 0) + "</title></rect></svg>").getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new ZipEntry(name));
            out.write(program);
            if (melody != null) {
                out.putNextEntry(new ZipEntry(melody));
                out.write(new byte[256]);
            }
        }
        regions.normalize(zip);
        String directory = work.getPath();
        int size = width * 360;
        for (int launch = 0; launch < 2; ++launch) {
            File command = LcdGameActivity.portableCommand(work, machine, regions, zip);
            assertTrue(PocketCore.start(command.getPath(), directory));
            try {
                Files.delete(command.toPath());
                Files.delete(new File(work, machine + ".packed").toPath());
                assertEquals(launch != 0, PocketCore.checkpoint(directory, false));
                PocketCore.pause(false);
                int[] idle = frame(size, null);
                assertEquals(tiger ? 0xffd5d9c7 : 0xff000000, idle[0]);
                PocketCore.button(tiger ? 3 : 12, true);
                int[] held = frame(size, idle);
                assertEquals(tiger ? 0xff000000 : 0xffff333a, held[0]);
                PocketCore.button(tiger ? 3 : 12, false);
                assertArrayEquals(idle, frame(size, held));
                PocketCore.pause(true);
                assertTrue(PocketCore.checkpoint(directory, true));
            } finally {
                PocketCore.stop();
            }
        }
    }

    @Test public void tigerProgramsUseTheStandaloneFrontendAndRejectOtherCartridges() throws Exception {
        assumeTrue(BuildConfig.HAS_PORTABLE);
        sharp("tbatmana", LcdMachineSet.TIGER_BATMAN, 493, "n81.program", "n81.melody");
        sharp("rztoshden", RZoneCartridge.TOSHINDEN.regions, 464, "ml4", null);
        sharp("rzbatfor", RZoneCartridge.BATMAN.regions, 456, "12_02.program", "12_02.melody");
        sharp("rzindy500", RZoneCartridge.INDY.regions, 475, "10_22", null);
    }

    @Test public void inputAndStateUseTheStandaloneFrontend() throws Exception {
        assumeTrue(BuildConfig.HAS_PORTABLE);
        File program = new File(work, "test.bin");
        // An original 65C02 loop selects LCD base $0200 and copies keys to the first byte.
        byte[] boot = new byte[524288];
        int[] code = {0x78,0xd8,0xa9,2,0x85,0x41,0xa5,1,0x8d,0,2,0x4c,6,0x40};
        for (int i = 0; i < code.length; ++i) boot[0x4000 + i] = (byte) code[i];
        boot[0x7ffd] = 0x40;
        Files.write(program.toPath(), boot);
        File command = new File(work, "gameking.portable");
        Files.write(command.toPath(), ("gameking\n" + program.getCanonicalPath() + "\n\n")
                .getBytes(StandardCharsets.UTF_8));
        File legacy = new File(work, "slot.gamekingstate");
        Files.write(legacy.toPath(), new byte[]{1,2,3});
        File slot = new File(work, "slot.pocketstate");
        String directory = work.getPath();
        assertTrue(PocketCore.start(command.getPath(), directory));
        try {
            assertFalse(PocketCore.start(command.getPath(), directory));
            PocketCore.speed(125);
            PocketCore.pause(false);
            int[] up = frame(null);
            PocketCore.button(7, true);
            int[] down = frame(up);
            assertNotEquals(up[31 * 48], down[31 * 48]);
            PocketCore.button(7, false);
            assertArrayEquals(up, frame(down));
            PocketCore.pause(true);
            assertFalse(PocketCore.checkpoint(work.getParent(), true));
            assertTrue(PocketCore.checkpoint(directory, true));
            assertFalse(PocketCore.exited());
            PocketCore.button(7, true);
        } finally {
            PocketCore.stop();
        }
        assertTrue(slot.length() > 28);
        // The same system bytes and state size must not allow cross-model loads.
        File color = new File(work, "gamekin3.portable");
        Files.write(color.toPath(), ("gamekin3\n" + program.getCanonicalPath() + "\n\n")
                .getBytes(StandardCharsets.UTF_8));
        byte[] original = Files.readAllBytes(slot.toPath());
        assertTrue(PocketCore.start(color.getPath(), directory));
        try {
            assertFalse(PocketCore.checkpoint(directory, false));
            assertArrayEquals(original, Files.readAllBytes(slot.toPath()));
        } finally {
            PocketCore.stop();
        }
        assertTrue(PocketCore.start(command.getPath(), directory));
        try {
            PocketCore.pause(false);
            assertEquals(0xff000000, frame(null)[31 * 48]);
            PocketCore.pause(true);
            assertTrue(PocketCore.checkpoint(directory, false));
            byte[] data = Files.readAllBytes(slot.toPath());
            data[data.length - 1] ^= 1;
            Files.write(slot.toPath(), data);
            assertFalse(PocketCore.checkpoint(directory, false));
            assertArrayEquals(data, Files.readAllBytes(slot.toPath()));
        } finally {
            PocketCore.stop();
        }
        assertArrayEquals(new byte[]{1,2,3}, Files.readAllBytes(legacy.toPath()));
    }
}
