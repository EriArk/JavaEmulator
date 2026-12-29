// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public final class GameComMediaTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private static byte[] archive(String name, byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("about.txt"));
            zip.write(1);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(name));
            zip.write(data);
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private File write(byte[] data) throws IOException {
        File file = folder.newFile();
        Files.write(file.toPath(), data);
        return file;
    }

    private boolean matches(byte[] data) throws IOException {
        try (ZipFile zip = new ZipFile(write(data))) {
            return GameComMedia.recognizes(zip);
        }
    }

    @Test public void metadataMayPrecedeBothOuterAndNestedCartridges() throws IOException {
        byte[] image = new byte[524288];
        assertFalse(matches(archive("cart.bin", image)));
        byte[] signature = "TigerDMGC".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(signature, 0, image, 0x40005, signature.length);
        byte[] single = archive("games/cart.bin", image);
        assertTrue(matches(single));
        byte[] nested = archive("set/one.zip", single);
        assertTrue(matches(nested));
        List<String> names = new ArrayList<>();
        GameComMedia.readArchives(write(nested), (name, in) -> names.add(name));
        assertEquals(Collections.singletonList("cart.bin"), names);
    }

    @Test public void compressedSystemFilesRequireTheRightSize() throws IOException {
        for (String name : new String[]{"internal.bin", "external.bin"}) {
            int size = name.equals("internal.bin") ? 4096 : 262144;
            for (int length : new int[]{123, size, size + 1}) {
                byte[] firmware = archive("system/" + name, new byte[length]);
                assertEquals(length == size, matches(firmware));
                assertEquals(length == size, matches(archive("system.zip", firmware)));
            }
        }
    }

    @Test public void completeMembersSurviveAMissingZipDirectory() throws IOException {
        byte[] zip = archive("game.tgc", new byte[32768]);
        File partial = write(Arrays.copyOf(zip, zip.length - 22));
        assertTrue(GameComMedia.recognizesPartial(partial));
        List<String> names = new ArrayList<>();
        GameComMedia.readArchives(partial, (name, in) -> names.add(name));
        assertEquals(Collections.singletonList("game.tgc"), names);
    }
}
