// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Read the guest's small ext4 volume. No path obtained here is used for host I/O. */
final class Gp2xLegacyExt4 {
    private static final int SUPER = 1024, INODE = 256;
    private static final String OVERLAY = "Unsupported GamePark virtual SD overlay or file type.";
    private static final String LIMIT = "The virtual SD files exceed standalone save limits.";
    private final ByteBuffer data;
    private final int block, first, blocks, perGroup, inodesPerGroup, seed;
    private final int[] journalBlocks;
    private final BitSet used = new BitSet();
    private final Set<Integer> visited = new HashSet<>();
    private final Map<String, byte[]> files = new LinkedHashMap<>();
    private int remaining = 8 << 20;

    private static void check(boolean ok) throws IOException {
        if (!ok) throw new IOException("Invalid or unsupported ext4 filesystem on the GamePark virtual SD card.");
    }

    private int u8(int p) { return data.get(p) & 255; }
    private int u16(int p) { return data.getShort(p) & 65535; }
    private int word(int p) { return data.getInt(p); }

    // ext4 uses CRC32C without final inversion, unlike the portable file CRC.
    private static int update(int crc, int value) {
        crc ^= value & 255;
        for (int i = 0; i < 8; i++) crc = (crc >>> 1) ^ ((crc & 1) * 0x82f63b78);
        return crc;
    }

    private static int number(int crc, int value) {
        for (int i = 0; i < 4; i++) crc = update(crc, value >>> (8 * i));
        return crc;
    }

    private int crc(int initial, int p, int size) {
        return checksum(initial, data.array(), p, size);
    }

    static int checksum(int initial, byte[] bytes, int p, int size) {
        while (size-- > 0) initial = update(initial, bytes[p++]);
        return initial;
    }

    private int zeroShort(int crc) { return update(update(crc, 0), 0); }

    static final class NeedsRecovery extends IOException {
        private static final long serialVersionUID = 1L;
        NeedsRecovery() {
            super("The virtual SD needs offline ext4 journal recovery. Keep the original card.");
        }
    }

    Gp2xLegacyExt4(byte[] disk) throws IOException {
        this(disk, false);
    }

    // Locate a pending journal through the same bounded inode and allocation checks.
    // Never hand an unrecovered filesystem to either of the file readers.
    static int[] pendingJournal(byte[] disk) throws IOException {
        return new Gp2xLegacyExt4(disk, true).journalBlocks;
    }

    private Gp2xLegacyExt4(byte[] disk, boolean pending) throws IOException {
        check(disk.length == Gp2xLegacyCard.DISK);
        data = ByteBuffer.wrap(disk).order(ByteOrder.LITTLE_ENDIAN);
        int s = SUPER;
        check(u16(s + 56) == 0xef53 && u8(s + 373) == 1 &&
                crc(-1, s, 1020) == word(s + 1020));
        int shift = word(s + 24);
        check(shift == 0 || shift == 2);
        block = 1024 << shift;
        first = block == 1024 ? 1 : 0;
        blocks = disk.length / block;
        perGroup = block * 8;
        int groups = (blocks + perGroup - 1) / perGroup;
        inodesPerGroup = 8192 / groups;
        // Linux, 64-bit group descriptors, extents, flex_bg, metadata_csum.
        check(word(s) == 8192 && word(s + 4) == blocks && word(s + 336) == 0 &&
                word(s + 20) == first && word(s + 28) == shift && word(s + 32) == perGroup &&
                word(s + 36) == perGroup && word(s + 40) == inodesPerGroup &&
                u16(s + 58) == 1 && word(s + 72) == 0 && word(s + 76) == 1 &&
                word(s + 84) == 11 && u16(s + 88) == INODE && u16(s + 254) == 64 &&
                word(s + 92) == 0x3c && (word(s + 96) & ~4) == 0x2c2 && word(s + 100) == 0x46b &&
                data.getLong(s + 208) == 0 && data.getLong(s + 216) == 0 &&
                word(s + 224) == 8 && word(s + 228) == 0);
        if (pending) check((word(s + 96) & 4) != 0);
        else if ((word(s + 96) & 4) != 0) throw new NeedsRecovery();
        // A committed transaction may finish removing the last orphan. We
        // do not implement orphan cleanup and require a clean list on reopen.
        if (!pending) check(word(s + 232) == 0);
        seed = crc(-1, s + 104, 16);
        for (int g = 0; g < groups; g++) group(g, pending);
        int journal = inode(8, false);
        check(word(journal + 4) == (4 << 20));
        journalBlocks = extents(journal, 4 << 20);
        int start = journalBlocks[0];
        // JBD2 is big-endian even on the little-endian ARM guest.
        ByteBuffer log = data.duplicate().order(ByteOrder.BIG_ENDIAN);
        check(log.getInt(start) == 0xc03b3998 && log.getInt(start + 4) == 4 &&
                log.getInt(start + 12) == block && log.getInt(start + 16) == (4 << 20) / block &&
                (pending || word(start + 28) == 0) && word(start + 32) == 0 &&
                data.getLong(start + 48) == data.getLong(s + 104) &&
                data.getLong(start + 56) == data.getLong(s + 112));
        if ((log.getInt(start + 40) & 0x18) != 0) {
            int sum = number(crc(-1, start, 252), 0);
            check(u8(start + 80) == 4 && crc(sum, start + 256, 768) == log.getInt(start + 252));
        }
    }

    private int descriptor(int group) { return (first + 1) * block + group * 64; }

    private void reserve(int start, int n) throws IOException {
        check(start >= first && start <= blocks - n);
        int next = used.nextSetBit(start);
        check(next < 0 || next >= start + n);
        used.set(start, start + n);
    }

    private void group(int g, boolean pending) throws IOException {
        int d = descriptor(g);
        int sum = crc(number(seed, g), d, 30);
        check((crc(zeroShort(sum), d + 32, 32) & 65535) == u16(d + 30));
        check(word(d + 32) == 0 && word(d + 36) == 0 && word(d + 40) == 0);
        // Groups 0, 1 and 3 have superblock and descriptor copies.
        if (g != 2) reserve(first + g * perGroup, 2 + u16(SUPER + 206));
        reserve(word(d), 1);
        reserve(word(d + 4), 1);
        reserve(word(d + 8), inodesPerGroup * INODE / block);
        // Descriptors and bitmaps can reach the card at different times.
        // Still verify the journal inode, allocations and ranges now. Check
        // every bitmap CRC before reading any files from the replayed copy.
        if (pending) return;
        if ((u16(d + 18) & 2) == 0)
            check(crc(seed, word(d) * block, block) == (u16(d + 24) | u16(d + 56) << 16));
        if ((u16(d + 18) & 1) == 0)
            check(crc(seed, word(d + 4) * block, inodesPerGroup / 8) == (u16(d + 26) | u16(d + 58) << 16));
    }

    private boolean allocated(int bitmap, int bit) {
        return (u8(bitmap * block + bit / 8) & (1 << (bit % 8))) != 0;
    }

    private int inode(int id, boolean directory) throws IOException {
        check(id >= 1 && id <= 8192 && visited.add(id) && visited.size() <= 256);
        int d = descriptor((id - 1) / inodesPerGroup);
        int index = (id - 1) % inodesPerGroup;
        check((u16(d + 18) & 1) == 0 && allocated(word(d + 4), index));
        int p = word(d + 8) * block + index * INODE;
        int sum = number(number(seed, id), word(p + 100));
        sum = zeroShort(crc(sum, p, 124));
        sum = zeroShort(crc(sum, p + 126, 4));
        check(crc(sum, p + 132, INODE - 132) == (u16(p + 124) | u16(p + 130) << 16));
        check(u16(p + 128) == 32 && word(p + 20) == 0 && word(p + 108) == 0 &&
                word(p + 116) == 0 && word(p + 32) == 0x80000);
        if ((u16(p) & 0xf000) != (directory ? 0x4000 : 0x8000) ||
                (!directory && u16(p + 26) != 1) || word(p + 104) != 0)
            throw new IOException(OVERLAY);
        attributes(p, directory);
        return p;
    }

    // A tmpfs lower layer can leave an empty origin and an impure directory hint.
    // Do not flatten whiteouts, opaque directories, redirects or metadata-only copies.
    private void attributes(int inode, boolean directory) throws IOException {
        if (word(inode + 160) == 0) return;
        if (word(inode + 160) != 0xea020000) throw new IOException(OVERLAY);
        int flags = 0;
        for (int p = inode + 164; word(p) != 0; p += 32) {
            if (p > inode + 196 || u16(p) != 0x040e || word(p + 4) != 0)
                throw new IOException(OVERLAY);
            String name = new String(data.array(), p + 16, 14, StandardCharsets.US_ASCII);
            if (name.equals("overlay.origin") && word(p + 8) == 0 && (flags & 1) == 0) flags |= 1;
            else if (directory && name.equals("overlay.impure") && word(p + 8) == 1 &&
                    u16(p + 2) == 88 && u8(inode + 252) == 'y' && (flags & 2) == 0) flags |= 2;
            else throw new IOException(OVERLAY);
        }
    }

    // Only initialized, gap-free extents stored directly in the inode.
    private int[] extents(int p, int size) throws IOException {
        int count = (size + block - 1) / block;
        int n = u16(p + 42);
        check(u16(p + 40) == 0xf30a && n <= 4 && u16(p + 44) == 4 && u16(p + 46) == 0 &&
                word(p + 28) == count * (block / 512));
        int[] offsets = new int[count];
        int logical = 0;
        for (int i = 0; i < n; i++) {
            int e = p + 52 + i * 12;
            int start = word(e + 8), length = u16(e + 4);
            check(word(e) == logical && u16(e + 6) == 0 && length > 0 && length <= count - logical);
            reserve(start, length);
            for (int b = start; b < start + length; b++) {
                int d = descriptor((b - first) / perGroup);
                check((u16(d + 18) & 2) == 0 && allocated(word(d), (b - first) % perGroup));
                offsets[logical++] = b * block;
            }
        }
        check(logical == count);
        return offsets;
    }

    // Nokia's mounted home and setup marker share the root. The phone
    // importer checks every regular file before converting a single path.
    Map<String, byte[]> phoneFiles() throws IOException {
        directory(2, 2, "", "", 0);
        return files;
    }

    Map<String, byte[]> saves(String entry) throws IOException {
        Map<String, byte[]> result = gameFiles(entry);
        if (result.isEmpty())
            throw new IOException("No in-game saves were found on the virtual SD. Only the original build can load a QEMU checkpoint.");
        return result;
    }

    Map<String, byte[]> gameFiles(String entry) throws IOException {
        String base = "upper/" + entry.substring(0, entry.lastIndexOf('/') + 1);
        directory(2, 2, "", base, 0);
        return files;
    }

    private void directory(int id, int parent, String path, String base, int depth) throws IOException {
        if (depth > 32 || path.length() > 2049) throw new IOException(LIMIT);
        if (!(base.startsWith(path) || path.startsWith(base) || path.equals("lost+found/") ||
                path.equals("work/") || path.equals("work/work/"))) throw new IOException(OVERLAY);
        int inode = inode(id, true);
        int size = word(inode + 4);
        check(size > 0 && size <= 65536 && size % block == 0);
        int initial = number(number(seed, id), word(inode + 100));
        Set<String> names = new HashSet<>();
        int links = 2;
        for (int start : extents(inode, size)) {
            int end = start + block - 12;
            check(word(end) == 0 && word(end + 4) == 0xde00000c &&
                    crc(initial, start, block - 12) == word(end + 8));
            for (int p = start; p < end;) {
                check(end - p >= 8);
                int child = word(p), len = u16(p + 4), bytes = u8(p + 6), type = u8(p + 7);
                check(len >= 8 + bytes && len % 4 == 0 && len <= end - p);
                int offset = p + 8;
                p += len;
                if (child == 0) continue;
                String name;
                try {
                    name = StandardCharsets.UTF_8.newDecoder()
                            .decode(ByteBuffer.wrap(data.array(), offset, bytes)).toString();
                } catch (CharacterCodingException e) {
                    throw new IOException("A virtual SD file name is not valid UTF-8.", e);
                }
                check(!name.isEmpty() && names.add(name));
                if (name.equals(".")) check(child == id && type == 2);
                else if (name.equals("..")) check(child == parent && type == 2);
                else {
                    if (child < 11 || name.startsWith(".wh.") || name.indexOf('/') >= 0 ||
                            name.indexOf('\\') >= 0 || name.chars().anyMatch(c -> c < 32 || c == 127))
                        throw new IOException(OVERLAY);
                    if (type == 2) {
                        links++;
                        directory(child, id, path + name + "/", base, depth + 1);
                    } else if (type == 1 && path.startsWith(base)) {
                        save(child, path.substring(base.length()) + name);
                    } else throw new IOException(OVERLAY);
                }
            }
        }
        check(names.contains(".") && names.contains("..") && links == u16(inode + 26));
    }

    private void save(int id, String path) throws IOException {
        int p = inode(id, false), size = word(p + 4);
        if (size < 0 || size > 2 << 20 || size > remaining || files.size() >= 64 ||
                path.getBytes(StandardCharsets.UTF_8).length > 1024) throw new IOException(LIMIT);
        remaining -= size;
        byte[] content = new byte[size];
        int copied = 0;
        for (int offset : extents(p, size)) {
            int n = Math.min(block, size - copied);
            System.arraycopy(data.array(), offset, content, copied, n);
            copied += n;
        }
        check(files.put(path, content) == null);
    }
}
