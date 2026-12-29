/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.mre;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.eriark.abyssme.mre.bridge.BuildConfig;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Properties;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

public final class MrePortableTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private File work;

    @Before public void setUp() throws Exception {
        work = Files.createTempDirectory(context.getCacheDir().toPath(), "mre test ").toFile();
    }

    @After public void tearDown() throws Exception {
        Files.walkFileTree(work.toPath(), new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                if (error != null) throw error;
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    @Test public void firstRunCopiesDrivesOnceAndKeepsOldCheckpoint() throws Exception {
        File first = MreStorage.prepare(work, false);
        long newest = 0;
        for (String drive : new String[]{"c", "d", "e"}) {
            Path file = first.toPath().resolve("fs/" + drive + "/Title/Data.bin");
            Files.createDirectories(file.getParent());
            Files.write(file, new byte[]{1,2,3});
            newest = Math.max(newest, Files.getLastModifiedTime(file).toMillis() / 1000);
        }
        Path slot = first.toPath().resolve("slot.mrestate");
        Files.write(slot, new byte[]{4,5});
        File next = MreStorage.prepare(work, true);
        Path clock = next.toPath().resolve("fs/.rtc");
        assertEquals(newest, Integer.toUnsignedLong(ByteBuffer.wrap(Files.readAllBytes(clock))
                .order(ByteOrder.LITTLE_ENDIAN).getInt()));
        assertFalse(new File(first, "fs/.rtc").exists());
        assertFalse(new File(next, "slot.mrestate").exists());
        for (String drive : new String[]{"c", "d", "e"}) {
            String path = "fs/" + drive + "/Title/Data.bin";
            Path copy = next.toPath().resolve(path);
            assertArrayEquals(new byte[]{1,2,3}, Files.readAllBytes(copy));
            Files.write(copy, new byte[]{9});
            assertEquals(next, MreStorage.prepare(work, true));
            assertArrayEquals(new byte[]{9}, Files.readAllBytes(copy));
            assertArrayEquals(new byte[]{1,2,3}, Files.readAllBytes(first.toPath().resolve(path)));
        }
        assertArrayEquals(new byte[]{4,5}, Files.readAllBytes(slot));
    }

    @Test public void damagedFilesystemDoesNotHideSavesOnRetry() throws Exception {
        Path fs = work.toPath().resolve("fs");
        Files.write(fs, new byte[]{7});
        try {
            MreStorage.prepare(work, true);
            fail("damaged filesystem treated as a fresh game");
        } catch (IOException expected) {
            assertFalse(new File(work, "portable").exists());
            assertArrayEquals(new byte[]{7}, Files.readAllBytes(fs));
        }
        Files.delete(fs);
        Files.createDirectories(fs.resolve("c"));
        Files.write(fs.resolve("c/save"), new byte[]{8});
        File next = MreStorage.prepare(work, true);
        assertArrayEquals(new byte[]{8}, Files.readAllBytes(next.toPath().resolve("fs/c/save")));
    }

    @Test public void partialDriveCopyDoesNotBecomeAValidSession() throws Exception {
        Files.createDirectories(work.toPath().resolve("fs"));
        Path damaged = work.toPath().resolve("fs/d");
        Files.write(damaged, new byte[]{3});
        try {
            MreStorage.prepare(work, true);
            fail("malformed drive accepted");
        } catch (IOException expected) {
            assertFalse(new File(work, "portable").exists());
            assertArrayEquals(new byte[]{3}, Files.readAllBytes(damaged));
            assertEquals(1, work.listFiles().length);
        }
    }

    private static void awaitPixel(int color) throws Exception {
        int[] frame = new int[240 * 320];
        long start = System.nanoTime();
        while (System.nanoTime() - start < 3000000000L) {
            if (MreCore.frame(frame) && frame[0] == color) return;
            Thread.sleep(10);
        }
        fail("No MRE frame with the expected color");
    }

    @Test public void syntheticVxpThroughJavaAndJni() throws Exception {
        assumeTrue(BuildConfig.PORTABLE);
        String input = InstrumentationRegistry.getArguments().getString("mreSynthetic");
        assumeNotNull(input);
        File game = new File(context.getExternalFilesDir(null), input);
        MreLibrary library = new MreLibrary();
        library.inspectImage(game, game.getName(), new Properties());
        File directory = MreStorage.prepare(work, true);
        File slot = new File(directory, "slot.mrestate");
        String saves = directory.getPath();
        assertTrue(MreCore.start(game.getPath(), saves));
        try {
            assertFalse(MreCore.start(game.getPath(), saves));
            MreCore.speed(150);
            MreCore.pause(false);
            awaitPixel(0xffff0000);
            MreCore.key(-5, true);
            MreCore.key(-5, false);
            awaitPixel(0xff00ff00);
            MreCore.pause(true);
            assertFalse(MreCore.checkpoint(work.getPath(), true));
            assertTrue(MreCore.checkpoint(saves, true));
            assertTrue(slot.isFile());
            MreCore.pause(false);
            MreCore.pen(1, 10, 20);
            MreCore.pen(2, 10, 20);
            awaitPixel(0xff0000ff);
            assertFalse(MreCore.exited());
        } finally {
            MreCore.stop();
        }
        assertTrue(MreCore.start(game.getPath(), saves));
        try {
            // A tap queued while paused belongs to the discarded timeline.
            MreCore.pen(1, 10, 20);
            MreCore.pen(2, 10, 20);
            assertTrue(MreCore.checkpoint(saves, false));
            // Load must publish the restored frame even before the next guest tick.
            int[] restored = new int[240 * 320];
            assertTrue(MreCore.frame(restored));
            assertEquals(0xff00ff00, restored[0]);
            MreCore.pause(false);
            awaitPixel(0xff00ff00);
            MreCore.pause(true);
            try (RandomAccessFile out = new RandomAccessFile(slot, "rw")) { out.setLength(10); }
            assertFalse(MreCore.checkpoint(saves, false));
            assertEquals(10, slot.length());
        } finally {
            MreCore.stop();
        }
    }
}
