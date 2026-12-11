// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Structural validation shared by the system-file picker and the Archive inspector. */
public final class Rp2040SystemImage {
    public static final String BOOT = "bootrom.bin";
    public static final String FLASH = "emulator-firmware.uf2";
    private static final int FLASH_SIZE = 2 * 1024 * 1024;
    private Rp2040SystemImage() {}

    public static boolean isBootRom(long length, byte[] header) {
        return length == 16384 && header.length >= 19 && header[16] == 'M' && header[17] == 'u' && header[18] == 1;
    }

    public static String identify(Path file) throws IOException {
        long length = Files.size(file);
        if (length > 2L * FLASH_SIZE) throw new IOException("Thumby system file is too large");
        byte[] block = new byte[512];
        ByteBuffer header = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (length >= block.length) {
                in.readFully(block);
                if (isBootRom(length, block))
                    return BOOT;
                if (length % block.length == 0) {
                    java.util.BitSet seen = new java.util.BitSet();
                    for (long pos = 0; pos < length; pos += block.length) {
                        if (pos != 0) in.readFully(block);
                        int address = header.getInt(12), payload = header.getInt(16);
                        int count = header.getInt(24), index = header.getInt(20);
                        if (count != 0 && (count != length / block.length || index < 0 || index >= count || seen.get(index)))
                            throw new IOException("Incomplete or repeated Thumby UF2 block");
                        if (count != 0) seen.set(index);
                        if (header.getInt(0) != 0x0a324655 || header.getInt(4) != 0x9e5d5157 ||
                                header.getInt(508) != 0x0ab16f30 || payload <= 0 || payload > 476 ||
                                address < 0x10000000 || address > 0x10000000 + FLASH_SIZE - payload ||
                                (header.getInt(8) & 1) != 0 ||
                                ((header.getInt(8) & 0x2000) != 0 && header.getInt(28) != 0xe48bff56))
                            throw new IOException("Expected the Thumby editor's RP2040 emulator firmware");
                    }
                    return FLASH;
                }
            }
        }
        throw new IOException("Choose the RP2040 boot ROM or the Thumby editor's emulator firmware");
    }
}
