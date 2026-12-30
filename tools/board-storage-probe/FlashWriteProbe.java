// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;

/** Run with check.py short-write. Only this process and its launcher have a 1 KiB file limit. */
public final class FlashWriteProbe {
    public static void main(String[] args) throws IOException {
        Path flash = Path.of("esp-flash");
        byte[] previous = new byte[4096], replacement = new byte[4096];
        for (int i = 0; i < previous.length; i++) previous[i] = (byte) i;
        Path control = Path.of("control");
        try {
            Files.write(control, replacement);
            throw new AssertionError("File limit missing");
        } catch (IOException expected) {
            assert Files.size(control) == 1024;
        }
        BoardRuntime.Flash disk = new BoardRuntime.Flash(flash.toFile(), 1024);
        assert disk.indexes().equals(Set.of("0", "1023"));
        for (String name : new String[]{"0", "1023"}) {
            try {
                disk.save(name, replacement);
                throw new AssertionError("Short write accepted");
            } catch (IOException expected) {
                try (InputStream saved = disk.open(name)) {
                    assert Arrays.equals(previous, saved.readAllBytes());
                }
            }
        }
        assert Arrays.equals(previous, Files.readAllBytes(flash.resolve("1023.bak")));
        assert Files.readString(flash.resolve("1023")).equals("incomplete");
        assert Files.readString(flash.resolve("0.new")).equals("pending");
        assert Arrays.equals(previous, Files.readAllBytes(flash.resolve("1024")));
        try (var files = Files.list(flash)) { assert files.count() == 5; }
        System.out.println("1024-byte file limit confirmed. Sectors 0 and 1023 retained all 4096 bytes.");
    }
}
