// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/** Generated resource directories only. The provider's display name can differ from the staged path. */
public class ExenFolderTitleTest {
    @Rule public TemporaryFolder cache = new TemporaryFolder();

    private static byte[] game(String name) {
        ByteBuffer bytes = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN);
        bytes.putInt(0x4558454e);
        bytes.position(20);
        bytes.put(name.getBytes(StandardCharsets.ISO_8859_1));
        bytes.position(52);
        bytes.putInt(1).putInt(65).putInt(72).put((byte) 0);
        return bytes.array();
    }

    private static byte[] zip(Object... pairs) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < pairs.length; i += 2) {
                zip.putNextEntry(new ZipEntry((String) pairs[i]));
                zip.write((byte[]) pairs[i + 1]);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private String title(String displayName, byte[] data) throws IOException {
        File staged = new File(cache.getRoot(), "opaque.tmp");
        Files.write(staged.toPath(), data);
        String result = FolderPreviewReader.exenTitle(staged, displayName);
        try (DataInputStream in = new DataInputStream(Files.newInputStream(staged.toPath()))) {
            byte[] copy = new byte[data.length];
            in.readFully(copy);
            assertEquals(-1, in.read());
            assertArrayEquals(data, copy);
        }
        assertArrayEquals(new String[]{"opaque.tmp"}, cache.getRoot().list());
        return result;
    }

    @Test public void usesInstalledSpellingForLooseAndSingleNestedGame() throws Exception {
        byte[] game = game("RiverRace.GameTopLevel");
        assertEquals("River Race", title("download1.EXN", game));
        assertEquals("River Race", title("unknown.ZIP", zip("note.txt", new byte[0], "dir/a.ExN", game)));
        assertEquals("ABC2Fast Run", title("title.exn", game("ABC2FastRun")));
        assertNull(title("wrong.bin", game));
    }

    @Test public void malformedDirectoryOrUnsafeLabelKeepsFilename() throws Exception {
        byte[] game = game("RiverRace");
        assertNull(title("raw.exn", Arrays.copyOf(game, 64)));
        assertNull(title("raw.exn", Arrays.copyOf(game, 72)));
        assertNull(title("raw.exn", game("Bad\nName")));
        assertNull(title("raw.exn", game("   ")));
        game[0] = 0;
        assertNull(title("games.zip", zip("broken.exn", game)));
    }

    @Test public void neverPicksByOrderOrIgnoresAnotherCandidate() throws Exception {
        byte[] game = game("RiverRace");
        for (String second : new String[]{"b.EXN", "b.jar", "b.mpn", "b.kjx", "../unsafe.txt"}) {
            assertNull(title("games.zip", zip("a.exn", game, second, new byte[0])));
        }
        assertNull(title("games.zip", zip("b.EXN", game("Other"), "a.exn", game)));
        assertNull(title("games.zip", zip("a.exn", game, "A.EXN", game)));
        assertNull(title("games.zip", zip("note.txt", game)));
    }

    @Test public void rejectsDamagedOrOversizedZipMember() throws Exception {
        byte[] zip = zip("image.exn", game("RiverRace"));
        // The generated end record has no comment. Read its central directory offset.
        ByteBuffer bytes = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
        int directory = bytes.getInt(zip.length - 6);
        zip[directory + 16] ^= 1;
        assertNull(title("archive.zip", zip));
        zip[directory + 16] ^= 1;
        bytes.putInt(directory + 24, 81);
        assertNull(title("archive.zip", zip));
        bytes.putInt(directory + 24, ExenPackage.MAX_BYTES + 1);
        assertNull(title("archive.zip", zip));
    }

    @Test public void cancellationIsNotAQuietFallback() throws Exception {
        File staged = cache.newFile();
        Thread.currentThread().interrupt();
        try {
            FolderPreviewReader.exenTitle(staged, "download1.exn");
            fail("Expected scan cancellation");
        } catch (InterruptedIOException expected) {
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }
}
