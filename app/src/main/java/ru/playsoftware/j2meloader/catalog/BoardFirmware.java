// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.BitSet;

public final class BoardFirmware {
    public static final int ESP_LIMIT = 4 << 20, UF2_LIMIT = 32 << 20;
    public static final int ESP_ROM_SIZE = 64 << 10;
    private static final int COLOR_FLASH_BASE = 0x10000000, COLOR_FLASH_END = 0x11000000;
    private BoardFirmware() {}

    private static int word(byte[] bytes, int p) {
        return (bytes[p] & 255) | (bytes[p + 1] & 255) << 8
                | (bytes[p + 2] & 255) << 16 | bytes[p + 3] << 24;
    }

    public static boolean isEspRom(byte[] bytes) {
        // A raw LGE game can also fill all 64 KiB.
        if (bytes.length != ESP_ROM_SIZE) return false;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return new BigInteger(1, digest).toString(16).equals(
                    "32f199bf10da9a08c6c4e1b556b29c7606656b8a6d04e4f17d5afa74e5d98c68");
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    public static boolean espHeader(byte[] b) {
        if (b.length < 16 || (b[0] & 255) != 0xe9 || b[1] < 1 || b[1] > 16) return false;
        int pc = word(b, 4);
        return pc >= 0x40100000 && pc < 0x40300000 && b[11] >= 0x3f && b[11] <= 0x40;
    }

    private static void segments(byte[] b, int base) throws IOException {
        int pos = base + 8;
        for (int i = 0; i < b[base + 1]; ++i) {
            if (pos > b.length - 8) throw new IOException("Incomplete ESP8266 segment header");
            int length = word(b, pos + 4);
            pos += 8;
            if (length < 0 || length > b.length - pos) throw new IOException("Incomplete ESP8266 segment");
            pos += length;
        }
        if ((pos | 15) >= b.length) throw new IOException("Incomplete ESP8266 image trailer");
    }

    public static void checkEsp(byte[] b) throws IOException {
        if (!espHeader(b) || b.length > ESP_LIMIT) throw new IOException("Invalid ESP8266 image");
        segments(b, 0);
        if (b.length >= 0x1010 && (b[0x1000] & 255) == 0xe9 && b[0x1007] == 0x40) {
            if (b[0x1001] < 1 || b[0x1001] > 16) throw new IOException("Invalid ESP8266 application header");
            segments(b, 0x1000);
        }
    }

    public static boolean colorHeader(byte[] b) {
        if (b.length < 32 || word(b, 0) != 0x0a324655 || word(b, 4) != 0x9e5d5157
                || (word(b, 8) & 0x2000) == 0) return false;
        int family = word(b, 28);
        return family == 0xe48bff59 || family == 0xe48bff57;
    }

    public static void checkColor(InputStream stream) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        byte[] block = new byte[512];
        int total = 0, count = 0;
        int sp = 0, reset = 0;
        BitSet seen = new BitSet();
        int first;
        while ((first = in.read()) >= 0) {
            block[0] = (byte)first;
            in.readFully(block, 1, 511);
            if (++total > UF2_LIMIT / 512 || !colorHeader(block) || word(block, 508) != 0x0ab16f30)
                throw new IOException("Choose a Thumby Color RP2350 Cortex-M33 UF2");
            if (word(block, 28) == 0xe48bff57) continue; // optional absolute-address metadata
            int number = word(block, 20), blocks = word(block, 24);
            int address = word(block, 12), size = word(block, 16);
            if (blocks < 1 || blocks > UF2_LIMIT / 512 || number < 0 || number >= blocks
                    || seen.get(number) || (count != 0 && blocks != count)
                    || size != 256 || (address & 255) != 0 || address < COLOR_FLASH_BASE || address > COLOR_FLASH_END - size)
                throw new IOException("Invalid RP2350 flash block");
            count = blocks;
            seen.set(number);
            // The Wasm loader writes pages in file order. The last write to the base wins.
            if (address == COLOR_FLASH_BASE) {
                sp = word(block, 32);
                reset = word(block, 36);
            }
        }
        if (count == 0 || seen.cardinality() != count) throw new IOException("Incomplete RP2350 firmware");
        // Match board_open in engines/boards/rp2350.c before installing a card.
        if (sp <= 0x20000000 || sp > 0x20082000 || (reset & 1) == 0
                || reset < COLOR_FLASH_BASE || reset >= COLOR_FLASH_END)
            throw new IOException("Choose a standalone Thumby Color UF2 with a valid RP2350 vector table");
    }
}
