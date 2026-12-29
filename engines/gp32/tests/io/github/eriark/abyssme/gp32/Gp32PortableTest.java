/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import static javax.microedition.lcdui.Canvas.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public final class Gp32PortableTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private File work;

    @Before public void setUp() throws Exception {
        work = Files.createTempDirectory(context.getCacheDir().toPath(), "gp32 test ").toFile();
    }

    @After public void tearDown() throws Exception {
        try (java.util.stream.Stream<Path> paths = Files.walk(work.toPath())) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))
                Files.delete(path);
        }
    }

    private Context isolatedLibrary() {
        return new ContextWrapper(context) {
            @Override public File getFilesDir() { return work; }
            @Override public File getExternalFilesDir(String type) { return work; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return context.getSharedPreferences(work.getName(), mode);
            }
        };
    }

    @Test public void rawReimportKeepsInstalledFilenameAndSaves() throws Exception {
        assumeTrue(BuildConfig.GP32_PORTABLE);
        Context isolated = isolatedLibrary();
        try {
            Gp32Library library = new Gp32Library();
            File legacy = new File(work, "raw.fxe");
            Files.write(legacy.toPath(), program());
            String id = SourceIdentity.sha256(legacy);
            ExternalLibrary.Item first = library.install(isolated, Uri.fromFile(legacy));
            first.rename("My buttons");
            Path data = Files.createDirectories(work.toPath().resolve("gp32/data/" + id));
            Path slot = Files.write(data.resolve("slot.gp32st"), new byte[]{1, 2, 3});
            File zip = new File(work, "upgrade.zip");
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
                out.putNextEntry(new ZipEntry("Demo/Buttons.GXB"));
                out.write(program());
            }
            ExternalLibrary.Item again = library.install(isolated, Uri.fromFile(zip));
            assertEquals(first.getId(), again.getId());
            assertEquals("My buttons", again.getTitle());
            assertEquals(1, library.read(isolated).size());
            File installed = library.installed(isolated, id);
            assertEquals("game.fxe", installed.getName());
            assertArrayEquals(program(), Files.readAllBytes(installed.toPath()));
            Files.write(installed.toPath(), new byte[1]);
            library.install(isolated, Uri.fromFile(legacy));
            assertArrayEquals(program(), Files.readAllBytes(installed.toPath()));
            assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(slot));
        } finally {
            context.deleteSharedPreferences(work.getName());
        }
    }

    // Same program as Arm().finish() in tools/gp32-probe/test.py.
    // Sets the LCD mode and continuously copies the two key ports into video memory.
    private static byte[] program() {
        int[] words = {
            0xea000006, 0x0c000000, 0x0c000088, 0x0c000088, 0x0c000088, 0, 0, 0,
            0xe59f804c, 0xe59f904c, 0xe59fa04c, 0xe59f004c, 0xe58a0000, 0xe3a00001,
            0xe58a0010, 0xe59f0040, 0xe58a0014, 0xe3a000f0, 0xe58a001c, 0xe598000c,
            0xe1a00420, 0xe20000ff, 0xe1a00080, 0xe5890030, 0xe5980030, 0xe20000ff,
            0xe1a00080, 0xe5890034, 0xeafffff5, 0x15600000, 0x0c004000, 0x14a00000,
            0x00000379, 0x06002000
        };
        ByteBuffer bytes = ByteBuffer.allocate(words.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int word : words) bytes.putInt(word);
        return bytes.array();
    }

    @Test public void looseAndZippedHomebrewHaveTheSameIdentity() throws Exception {
        assumeTrue(BuildConfig.GP32_PORTABLE);
        Context context = isolatedLibrary();
        File file = new File(work, "buttons.gxb");
        Files.write(file.toPath(), program());
        Gp32Library library = new Gp32Library();
        Properties info = new Properties();
        String id = library.inspect(context, file, file.getName(), info);
        assertEquals("game.gxb", library.filename(info));
        File zip = new File(work, "buttons.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
            out.putNextEntry(new ZipEntry("Demo/Buttons.GXB"));
            out.write(program());
            out.closeEntry();
        }
        assertEquals(id, library.inspect(context, zip, zip.getName(), info));
        assertEquals("Buttons", info.getProperty("title"));
        assertArrayEquals(program(), Files.readAllBytes(zip.toPath()));
        assertEquals(id, library.inspect(context, file, "raw.fxe", info));
        Files.write(file.toPath(), new byte[512]);
        try {
            library.inspect(context, file, file.getName(), info);
            fail("invalid GXB accepted");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("GXB"));
        }
    }

    @Test public void portableGeometryMatchesTheNativeCardReader() throws Exception {
        int[] models = {0xe3, 0xe6, 0x73, 0x75, 0x76, 0x79};
        for (int i = 0; i < models.length; i++) {
            long bytes = 8192L * 528 << i;
            Gp32Library.checkCard(new byte[0], bytes);
            Gp32Library.checkCard(new byte[]{(byte)0xec, (byte)models[i]}, 1024 + bytes);
            try {
                Gp32Library.checkCard(new byte[]{(byte)0xec, 0}, 1024 + bytes);
                fail("mismatched geometry");
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("SmartMedia"));
            }
        }
    }

    private static int[] frame(int[] last) throws Exception {
        int[] next = new int[320 * 240];
        long start = System.nanoTime();
        while (System.nanoTime() - start < 3000000000L) {
            if (Gp32Core.frame(next) && !java.util.Arrays.equals(next, last)) return next;
            Thread.sleep(10);
        }
        throw new AssertionError("No new GP32 frame");
    }

    private static int port(int[] pixels, int row) {
        int rgb = pixels[row * 320];
        return ((rgb >>> 6) & 0xe0) | ((rgb >>> 3) & 31);
    }

    @Test public void keysAndStateDoNotOverwriteLegacyFiles() throws Exception {
        assumeTrue(BuildConfig.GP32_PORTABLE);
        File game = new File(work, "buttons.gxb");
        Files.write(game.toPath(), program());
        File old = new File(work, "slot.gp32st");
        Files.write(old.toPath(), new byte[]{1,2,3});
        String directory = work.getPath();
        assertTrue(Gp32Core.start(game.getPath(), directory));
        try {
            assertFalse(Gp32Core.start(game.getPath(), directory));
            Gp32Core.speed(125);
            Gp32Core.pause(false);
            LibretroKeys keys = new LibretroKeys() {
                @Override protected void button(int id, boolean down) { Gp32Core.button(id, down); }
            };
            int[] idle = frame(null);
            // GP32 PBDAT bits 8–15 and PEDAT bits 6–7 are active low.
            int[] codes = {KEY_LEFT, KEY_DOWN, KEY_RIGHT, KEY_UP, '*', KEY_SOFT_RIGHT, KEY_FIRE, '#', '9', '7'};
            for (int i = 0; i < codes.length; i++) {
                keys.press(codes[i]);
                int[] held = frame(idle);
                assertEquals(i < 8 ? 255 ^ (1 << i) : 255, port(held, 215));
                assertEquals(i < 8 ? 0xcc : 0xcc ^ (1 << (i - 2)), port(held, 213));
                keys.release(codes[i]);
                assertArrayEquals(idle, frame(held));
            }
            Gp32Core.pause(true);
            assertFalse(Gp32Core.checkpoint(work.getParent(), true));
            assertTrue(Gp32Core.checkpoint(directory, true));
            assertFalse(Gp32Core.exited());
        } finally {
            Gp32Core.stop();
        }
        File slot = new File(work, "slot.gp32portable");
        assertTrue(slot.length() > 8388608);
        assertTrue(Gp32Core.start(game.getPath(), directory));
        try {
            assertTrue(Gp32Core.checkpoint(directory, false));
            Files.write(slot.toPath(), new byte[32]);
            assertFalse(Gp32Core.checkpoint(directory, false));
        } finally {
            Gp32Core.stop();
        }
        assertArrayEquals(new byte[]{1,2,3}, Files.readAllBytes(old.toPath()));
    }
}
