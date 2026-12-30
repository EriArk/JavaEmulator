/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Explicit setup for a stopped, independently booted GXB. Never call on ordinary launch. */
public final class Gp32SaveCard {
    public static final String NAME = "homebrew.portable.smc";
    private static final int PAGE = 512 + 16;
    private static final int BLOCK = 16 * PAGE;

    private Gp32SaveCard() {}

    /** Read-only hint. Even one entry, including an old no-card slot, rules out setup. */
    public static boolean canCreate(Path saves) throws IOException {
        Path dir = saves.toAbsolutePath();
        if (dir.getParent() == null || !dir.getParent().endsWith("gp32/data")
                || !dir.getFileName().toString().matches("[0-9a-f]{64}")
                || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)
                || !dir.equals(dir.toRealPath()) || !Files.isWritable(dir)) return false;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            return !entries.iterator().hasNext();
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        }
    }

    /**
     * After explicit consent, pass the existing private gp32/data/&lt;game id&gt; directory.
     * Keep its path stable and exclude launch, backup and restore until this returns.
     * On failure preserve any file for inspection. Never retry by deleting it.
     */
    public static Path create(Path saves) throws IOException {
        Path dir = saves.toAbsolutePath();
        if (!canCreate(dir)) throw new IOException("Need an empty private GP32 saves directory");
        ByteBuffer image = blank();
        Path card = dir.resolve(NAME);
        // CREATE_NEW also excludes dangling links. A check followed by rename can clobber
        // a competing writer. Keep this one descriptor and never unlink a path on failure.
        try (FileChannel out = FileChannel.open(card, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            // card.c rejects every shorter length. Sync the prefix before completing geometry.
            image.limit(image.capacity() - 1);
            writeFully(out, image);
            out.force(true);
            image.limit(image.capacity());
            writeFully(out, image);
            out.force(true);
        }
        return card;
    }

    private static void writeFully(FileChannel out, ByteBuffer bytes) throws IOException {
        while (bytes.hasRemaining()) {
            if (out.write(bytes) <= 0) throw new IOException("Incomplete GP32 card write");
        }
    }

    private static ByteBuffer blank() {
        byte[] card = new byte[512 * BLOCK];
        Arrays.fill(card, (byte) 0xff);
        for (int i = 0; i < 16; i++) card[i * PAGE + 517] = 0; // Reserve block zero.

        // Minimal synthetic CIS in both halves of the first page of block one.
        byte[] cis = {1, 3, (byte) 0xd9, 1, -1, 0x18, 2, (byte) 0xdf, 1, 0x20, 4, 0, 0, 0, 0, -1};
        System.arraycopy(cis, 0, card, BLOCK, cis.length);
        System.arraycopy(cis, 0, card, BLOCK + 256, cis.length);
        ecc(card, BLOCK + 256, BLOCK + 520);
        ecc(card, BLOCK, BLOCK + 525);

        // Only logical blocks 0..3 need physical pages. Leave all free blocks erased.
        byte[] data = volume();
        for (int sector = 0; sector < data.length / 512; sector++) {
            int page = 2 * BLOCK + sector * PAGE;
            System.arraycopy(data, sector * 512, card, page, 512);
            int tag = 0x1000 | ((sector / 16) << 1);
            tag |= Integer.bitCount(tag) & 1;
            card[page + 518] = card[page + 523] = (byte) (tag >> 8);
            card[page + 519] = card[page + 524] = (byte) tag;
            ecc(card, page + 256, page + 520);
            ecc(card, page, page + 525);
        }
        return ByteBuffer.wrap(card);
    }

    private static byte[] volume() {
        ByteBuffer data = ByteBuffer.allocate(64 * 512).order(ByteOrder.LITTLE_ENDIAN);
        // One FAT12 partition, sectors 27..7999, 4 heads and 16 sectors per track.
        data.position(446);
        data.put(new byte[]{0, 1, 12, 0, 1, 3, 16, 124}).putInt(27).putInt(7973);
        data.putShort(510, (short) 0xaa55);
        data.position(27 * 512);
        data.put(new byte[]{(byte) 0xeb, 0x3c, (byte) 0x90}).put(ascii("ABYSSME "));
        data.putShort((short) 512).put((byte) 16).putShort((short) 1).put((byte) 2);
        data.putShort((short) 256).putShort((short) 7973).put((byte) 0xf8);
        data.putShort((short) 2).putShort((short) 16).putShort((short) 4);
        data.putInt(27).putInt(0).put((byte) 0x80).put((byte) 0).put((byte) 0x29);
        data.putInt(0x12345678).put(ascii("NO NAME    FAT12   "));
        data.putShort(27 * 512 + 510, (short) 0xaa55);
        // Both FATs reserve 0 and 1 and terminate cluster 2. Cluster 3 is free.
        for (int sector : new int[]{28, 30}) {
            data.position(sector * 512);
            data.put(new byte[]{(byte) 0xf8, -1, -1, -1, 0x0f});
        }
        directory(data, 32 * 512, "GPETC      ", 2);
        directory(data, 48 * 512, ".          ", 2);
        directory(data, 48 * 512 + 32, "..         ", 0);
        return data.array();
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static void directory(ByteBuffer data, int offset, String name, int cluster) {
        data.position(offset);
        data.put(ascii(name)).put((byte) 0x10);
        data.putShort(offset + 26, (short) cluster);
    }

    // SmartMedia stores inverted address parity pairs, low byte first.
    private static void ecc(byte[] card, int offset, int spare) {
        int parity = 0xffffff;
        int columns = 0;
        for (int row = 0; row < 256; row++) {
            int value = card[offset + row] & 255;
            columns ^= value;
            if ((Integer.bitCount(value) & 1) != 0) {
                for (int bit = 0; bit < 8; bit++) parity ^= 1 << (2 * bit + ((row >> bit) & 1));
            }
        }
        for (int col = 0; col < 8; col++) {
            if ((columns & (1 << col)) != 0) {
                for (int bit = 0; bit < 3; bit++) parity ^= 1 << (18 + 2 * bit + ((col >> bit) & 1));
            }
        }
        for (int i = 0; i < 3; i++) card[spare + i] = (byte) (parity >> (8 * i));
    }
}
