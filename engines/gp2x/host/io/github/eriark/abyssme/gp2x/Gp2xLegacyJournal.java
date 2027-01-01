// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/**
 * Replay the old GamePark guest's internal JBD2 log only in the decoded
 * 32 MiB disk. No journal address is a host file offset. See
 * https://docs.kernel.org/filesystems/ext4/journal.html
 */
final class Gp2xLegacyJournal {
    private static final int MAGIC = 0xc03b3998;
    private static final int DESCRIPTOR = 1, COMMIT = 2, REVOKE = 5;
    private static final int HAS_REVOKE = 1, WIDE = 2, CSUM2 = 8, CSUM3 = 16;
    private static final int ESCAPE = 1, SAME_UUID = 2, LAST = 8;
    private static final int SUPER = 1024;
    private final ByteBuffer log;
    private final int[] offsets;
    private final int block, header, features, seed;
    private final BitSet journal = new BitSet();
    private final Map<Integer, Integer> committed = new HashMap<>();
    private int next, left, sequence;

    static final class Unverified extends IOException {
        private static final long serialVersionUID = 1L;
        Unverified(IOException cause) {
            super("The virtual SD journal could not be verified. "
                    + "Keep the original card and use the previous build to back up your in-game saves.", cause);
        }
    }

    static void recover(byte[] disk) throws IOException {
        try {
            new Gp2xLegacyJournal(disk).replay();
        } catch (Unverified e) {
            throw e;
        } catch (IOException e) {
            throw new Unverified(e);
        }
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new Unverified(null);
    }

    private Gp2xLegacyJournal(byte[] disk) throws IOException {
        offsets = Gp2xLegacyExt4.pendingJournal(disk);
        log = ByteBuffer.wrap(disk).order(ByteOrder.BIG_ENDIAN);
        header = offsets[0];
        block = log.getInt(header + 12);
        for (int offset : offsets) journal.set(offset / block);
        sequence = log.getInt(header + 24);
        next = log.getInt(header + 28);
        left = offsets.length - 1;
        features = log.getInt(header + 40);
        require(log.getInt(header + 20) == 1 && next >= 0 && next < offsets.length
                && log.getInt(header + 36) == 0 && log.getInt(header + 44) == 0
                && log.getInt(header + 64) == 1 && log.getInt(header + 68) == 0
                && (features & ~(HAS_REVOKE | WIDE | CSUM2 | CSUM3)) == 0
                && (features & (CSUM2 | CSUM3)) != (CSUM2 | CSUM3));
        // A mounted card can have the ext4 recovery bit with an empty log.
        // Never apply a transaction without per-block and commit checksums.
        require(next == 0 || (features & (CSUM2 | CSUM3)) != 0);
        seed = crc(-1, header + 48, 16);
    }

    private int crc(int initial, int offset, int length) {
        return Gp2xLegacyExt4.checksum(initial, log.array(), offset, length);
    }

    private void verify(int start, int field) throws IOException {
        int sum = crc(seed, start, field);
        int expected = log.getInt(start + field);
        log.putInt(start + field, 0);
        sum = crc(sum, start + field, block - field);
        log.putInt(start + field, expected);
        require(sum == expected);
    }

    private int take() throws IOException {
        require(left > 0);
        left--;
        int start = offsets[next++];
        if (next == offsets.length) next = 1;
        return start;
    }

    private int destination(int id) throws IOException {
        require(id >= (block == 1024 ? 1 : 0) && id < log.capacity() / block && !journal.get(id));
        return id;
    }

    private void describe(int start, Map<Integer, Integer> writes) throws IOException {
        verify(start, block - 4);
        boolean wide = (features & WIDE) != 0, v3 = (features & CSUM3) != 0;
        // JBD2 v2 includes two extra tag bytes, v3 uses a fixed-width tag.
        int stride = v3 ? 16 : (wide ? 14 : 10);
        int transaction = crc(seed, start + 8, 4);
        int end = start + block - 4, p = start + 12;
        do {
            require(p <= end - stride);
            int id = destination(log.getInt(p));
            int flags = v3 ? log.getInt(p + 4) : log.getShort(p + 6) & 65535;
            require((flags & ~(ESCAPE | SAME_UUID | LAST)) == 0);
            if (wide || v3) require(log.getInt(p + 8) == 0);
            int expected = v3 ? log.getInt(p + 12) : log.getShort(p + 4) & 65535;
            p += stride;
            if ((flags & SAME_UUID) == 0) {
                require(p <= end - 16);
                // The internal journal has a single owner. debugfs can leave
                // the optional per-tag UUID zero while emitting a valid tag.
                long hi = log.getLong(p), lo = log.getLong(p + 8);
                require((hi == 0 && lo == 0) ||
                        (hi == log.getLong(header + 48) && lo == log.getLong(header + 56)));
                p += 16;
            }
            int source = take();
            int actual = crc(transaction, source, block);
            require(expected == (v3 ? actual : actual & 65535));
            if ((flags & ESCAPE) != 0) require(log.getInt(source) == 0);
            // Save the escape bit in the aligned offset until all commits pass.
            require(writes.put(id, source | (flags & ESCAPE)) == null);
            if ((flags & LAST) != 0) return;
        } while (p < end);
        require(false);
    }

    private void revoke(int start, BitSet revoked) throws IOException {
        require((features & HAS_REVOKE) != 0);
        verify(start, block - 4);
        int end = log.getInt(start + 12), stride = (features & WIDE) == 0 ? 4 : 8;
        require(end >= 16 && end <= block - 4 && end % stride == 0);
        for (int at = 16; at < end; at += stride) {
            if (stride == 8) require(log.getInt(start + at) == 0);
            revoked.set(destination(log.getInt(start + at + stride - 4)));
        }
    }

    private void scan() throws IOException {
        Map<Integer, Integer> writes = new HashMap<>();
        BitSet revoked = new BitSet();
        boolean open = false, any = false;
        while (left > 0) {
            int start = take();
            if (log.getInt(start) != MAGIC || log.getInt(start + 8) != sequence) {
                require(!open && any);
                // A damaged descriptor or revoke must not masquerade as
                // the end of the log. A later commit for this sequence (or
                // a subsequent one in this lap) makes the boundary unsafe.
                // Read headers only. Older transactions in the ring are stale.
                while (left > 0) {
                    int later = take();
                    if (log.getInt(later) == MAGIC && log.getInt(later + 4) == COMMIT)
                        require(Integer.compareUnsigned(log.getInt(later + 8) - sequence, offsets.length) >= 0);
                }
                return;
            }
            switch (log.getInt(start + 4)) {
                case DESCRIPTOR:
                    describe(start, writes);
                    open = true;
                    break;
                case REVOKE:
                    revoke(start, revoked);
                    open = true;
                    break;
                case COMMIT:
                    verify(start, 16);
                    committed.putAll(writes);
                    for (int id = revoked.nextSetBit(0); id >= 0; id = revoked.nextSetBit(id + 1))
                        committed.remove(id);
                    writes.clear();
                    revoked.clear();
                    sequence++;
                    open = false;
                    any = true;
                    break;
                default:
                    require(false);
            }
        }
        // A complete lap without a log boundary is ambiguous.
        require(false);
    }

    private void replay() throws IOException {
        if (next != 0) scan();
        for (Map.Entry<Integer, Integer> write : committed.entrySet()) {
            int source = write.getValue(), dest = write.getKey() * block;
            System.arraycopy(log.array(), source & ~ESCAPE, log.array(), dest, block);
            if ((source & ESCAPE) != 0) log.putInt(dest, MAGIC);
        }
        // A transaction can contain the ext4 superblock. Verify its own
        // checksum and identity before marking the private copy clean.
        ByteBuffer ext = log.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        require(ext.getInt(SUPER + 1020) == crc(-1, SUPER, 1020)
                && log.getLong(SUPER + 104) == log.getLong(header + 48)
                && log.getLong(SUPER + 112) == log.getLong(header + 56));
        ext.putInt(SUPER + 96, ext.getInt(SUPER + 96) & ~4);
        ext.putInt(SUPER + 1020, crc(-1, SUPER, 1020));
        log.putInt(header + 24, sequence);
        log.putInt(header + 28, 0);
        if ((features & (CSUM2 | CSUM3)) != 0) {
            log.putInt(header + 252, 0);
            log.putInt(header + 252, crc(-1, header, 1024));
        }
        // Gp2xLegacySaves reopens the copy with all normal ext4 checks before export.
    }
}
