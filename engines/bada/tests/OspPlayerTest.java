// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.eriark.abyssme.bada.bridge.BuildConfig;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.catalog.BadaPackage;

import static org.junit.Assert.*;
import static org.junit.Assume.*;

public final class OspPlayerTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final BadaLibrary library = new BadaLibrary();
    private File work;

    @Before public void setUp() throws IOException {
        work = Files.createTempDirectory(context.getCacheDir().toPath(), "bada test ").toFile();
    }
    @After public void tearDown() { BadaRuntime.remove(work); }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
    private static byte[] utf(String text) { return text.getBytes(StandardCharsets.UTF_8); }

    private File archive(String filename, String prefix, byte[] program, String extra) throws IOException {
        String title = program != null && !extra.endsWith(".s3e")
                ? "<English>Native sample</English>" : "Marmalade sample";
        return archive(filename, prefix, program, extra, title);
    }

    private File archive(String filename, String prefix, byte[] program, String extra, String title) throws IOException {
        File file = new File(work, filename);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            if (program != null) put(zip, prefix + "Bin/Probe.exe", program);
            put(zip, prefix + "Info/application.xml", utf("<Application><Name>" + title + "</Name></Application>"));
            put(zip, prefix + "Info/manifest.xml", utf("<Manifest/>"));
            if (!extra.isEmpty()) put(zip, extra, new byte[]{1,2,3});
        }
        return file;
    }

    private String inspect(File file, Properties info) throws IOException {
        return library.inspect(context, file, file.getName(), info);
    }
    private void reject(File file) throws IOException {
        try {
            inspect(file, new Properties());
            fail("Invalid package accepted");
        } catch (IOException expected) { assertNotNull(expected.getMessage()); }
    }
    private static byte[] header() {
        byte[] elf = new byte[52];
        elf[0] = 127;
        elf[1] = 'E'; elf[2] = 'L'; elf[3] = 'F';
        elf[4] = elf[5] = elf[6] = 1;
        elf[16] = 3;
        elf[18] = 40;
        return elf;
    }

    @Test public void mixedPackagesKeepMarmaladePriorityAndIdentity() throws Exception {
        File mixed = archive("mixed.oap", "Folder/", header(), "Folder/Data/engine.s3e");
        try (ZipFile zip = new ZipFile(mixed)) {
            BadaPackage match = BadaPackage.inspect(zip);
            assertEquals("Folder/", match.marmaladeRoot);
            assertNull(match.nativeExecutable);
        }
        if (!BuildConfig.HAS_MARMALADE) { reject(mixed); return; }
        Properties info = new Properties();
        String original = inspect(archive("old.zip", "", null, "Data/engine.s3e"), new Properties());
        // The pre-OSP card ID also names the existing save and settings directories.
        assertEquals("a2568a3566db53c73be98fc71d9ddcdc963e40bc4f5c1cdb0ce0fccb9825fd11", original);
        assertEquals(original, inspect(mixed, info));
        assertEquals("Marmalade sample", info.getProperty("title"));
        assertEquals("Marmalade", library.variant(info));
        assertEquals(BadaActivity.class.getName(), library.activityName(info));
        assertEquals(67, library.platformId(info));
    }

    @Test public void mixedPackageWithTranslatedNameStillUsesMarmalade() throws IOException {
        File mixed = archive("translated.oap", "", header(), "Data/engine.s3e",
                "<French>Exemple</French><English>Sample</English>");
        if (!BuildConfig.HAS_MARMALADE) { reject(mixed); return; }
        Properties info = new Properties();
        inspect(mixed, info);
        assertEquals("Sample", info.getProperty("title"));
        assertEquals(BadaActivity.class.getName(), library.activityName(info));
    }

    @Test public void rejectsUnrelatedOrIncompletePrograms() throws IOException {
        File unrelated = new File(work, "other.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(unrelated))) {
            put(zip, "A/Info/manifest.xml", utf("<Manifest/>"));
            put(zip, "B/Bin/Other.exe", header());
        }
        reject(unrelated);
        reject(archive("truncated.oap", "Outer/", header(), ""));
    }

    private File sample(String name) {
        String folder = InstrumentationRegistry.getArguments().getString("badaFixtures");
        assumeNotNull(folder);
        return new File(new File(context.getExternalFilesDir(null), folder), name + ".exe");
    }

    private Thread start(OspPlayer player, File binary, File resources, File home, AtomicReference<Throwable> failed) {
        Thread thread = new Thread(() -> {
            try { player.play(binary, resources, home); }
            catch (Throwable error) { failed.compareAndSet(null, error); }
        });
        thread.start();
        return thread;
    }

    @Test public void replacementWaitsForPreviousSessionAndReadsItsLastSave() throws Exception {
        assumeTrue(BuildConfig.HAS_OSP);
        File binary = sample("hard");
        File res = Files.createDirectory(work.toPath().resolve("Res")).toFile();
        File home = Files.createDirectory(work.toPath().resolve("home")).toFile();
        OspPlayer first = new OspPlayer(), next = new OspPlayer();
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread old = start(first, binary, res, home, failed);
        Thread replacement = null;
        try {
            first.pause(false);
            await(first, failed, 0xffff0000);
            first.pause(true);
            next.pause(false);
            replacement = start(next, binary, res, home, failed);
            // Give the replacement a chance to enter play before the last save.
            long start = System.nanoTime();
            while (replacement.getState() != Thread.State.BLOCKED && next.presented() == 0
                    && failed.get() == null && System.nanoTime() - start < 6000000000L) Thread.sleep(5);
            assertEquals(0, next.presented());
            first.touch(true, false, 321, 219);
            first.pause(false);
            await(first, failed, 0xff00ff00);
            first.close();
            await(next, failed, 0xff00ff00);
        } finally {
            first.close();
            next.close();
            old.join(4000);
            if (replacement != null) replacement.join(4000);
        }
        assertFalse(old.isAlive());
        assertFalse(replacement.isAlive());
        if (failed.get() != null) throw new AssertionError(failed.get());
    }

    @Test public void bothArmCallConventionsAndInput() throws Exception {
        assumeTrue(BuildConfig.HAS_OSP);
        for (String name : new String[]{"hard","softfp"}) {
            byte[] program = Files.readAllBytes(sample(name).toPath());
            File raw = archive(name + ".oap", "Wave/", program, "Wave/Res/demo.bin");
            Properties info = new Properties();
            String id = inspect(raw, info);
            assertEquals(64, id.length());
            assertEquals(name.equals("hard") ? "hard" : "soft", info.getProperty("badaFloat"));
            assertEquals("Native sample", info.getProperty("title"));
            assertEquals("Native OSP", library.variant(info));
            assertEquals(OspActivity.class.getName(), library.activityName(info));
            assertEquals(67, library.platformId(info));
            assertEquals(id, inspect(archive("copy.zip", "", program, "Res/demo.bin"), new Properties()));
            assertNotEquals(id, inspect(archive("different.zip", "", program, ""), new Properties()));
            reject(archive("bad.zip", "", program, "Res/../../outside"));
            reject(archive("many.zip", "", program, "Bin/Other.exe"));
            File session = Files.createTempDirectory(work.toPath(), "session").toFile();
            File home = Files.createTempDirectory(work.toPath(), "home").toFile();
            File binary = OspArchive.stage(raw, session);
            assertArrayEquals(program, Files.readAllBytes(binary.toPath()));
            assertArrayEquals(new byte[]{1,2,3}, Files.readAllBytes(new File(session, "Res/demo.bin").toPath()));
            for (int turn = 0; turn < 2; ++turn) {
                OspPlayer player = new OspPlayer();
                AtomicReference<Throwable> failed = new AtomicReference<>();
                Thread thread = start(player, binary, new File(session, "Res"), home, failed);
                try {
                    player.pause(false);
                    await(player, failed, turn == 0 ? 0xffff0000 : 0xff00ff00);
                    assertFalse(player.canType());
                    player.pause(true);
                    player.speed(125);
                    player.touch(true, false, 321, 219);
                    player.touch(false, true, 321, 219);
                    player.pause(false);
                    await(player, failed, turn == 0 ? 0xff00ff00 : 0xff0000ff);
                    assertTrue(player.presented() >= 2);
                } finally {
                    player.close();
                    thread.join(4000);
                }
                assertFalse(thread.isAlive());
                if (failed.get() != null) throw new AssertionError(failed.get());
                assertArrayEquals(new byte[]{(byte)(turn+1),0,0,0},
                        Files.readAllBytes(new File(home, "test.bin").toPath()));
                assertFalse(new File(session, "Res/forbidden").exists());
                assertFalse(new File(work, "outside").exists());
            }
        }
    }

    private void await(OspPlayer player, AtomicReference<Throwable> failed, int color) throws Exception {
        long start = System.nanoTime();
        int[] pixels = new int[OspArchive.WIDTH * OspArchive.HEIGHT];
        while (System.nanoTime() - start < 6000000000L) {
            if (failed.get() != null) throw new AssertionError(failed.get());
            if (player.read(pixels) && pixels[0] == color && pixels[pixels.length-1] == color) return;
            Thread.sleep(5);
        }
        fail("Expected bada frame missing");
    }
}
