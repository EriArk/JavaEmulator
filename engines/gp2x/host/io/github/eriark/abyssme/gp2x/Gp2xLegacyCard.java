// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** The single-disk, 64 KiB cluster QCOW2 v3 image made by build-guest.sh. */
final class Gp2xLegacyCard {
    static final int DISK = 32 << 20;
    static final int MAX_IMAGE = 1 << 30;
    private static final int CLUSTER = 65536, ENTRIES = CLUSTER / 8;
    private final FileChannel file;
    private final long length;
    private final int[] owners = new int[MAX_IMAGE / CLUSTER];
    private final byte[] references = new byte[owners.length];

    Gp2xLegacyCard(FileChannel file) throws IOException {
        this.file = file;
        length = file.size();
        require(length >= CLUSTER && length <= MAX_IMAGE);
    }

    private static void require(boolean ok) throws IOException {
        if (!ok) throw new IOException("Invalid or unsupported GamePark virtual SD card (QCOW2).");
    }

    private ByteBuffer read(long offset, ByteBuffer data) throws IOException {
        require(offset >= 0 && offset <= length - data.remaining());
        while (data.hasRemaining()) require(file.read(data, offset + data.position()) > 0);
        return data;
    }

    private ByteBuffer read(long offset, int bytes) throws IOException {
        return read(offset, ByteBuffer.allocate(bytes));
    }

    // A snapshot may share a table or cluster at the same guest address.
    // Reject aliases between metadata, disk blocks and saved VM memory.
    private void claim(long offset, int owner, boolean snapshot) throws IOException {
        require(offset > 0 && offset < length && offset % CLUSTER == 0);
        int index = (int)(offset / CLUSTER);
        require(owners[index] == 0 || (snapshot && owner != -1 && owners[index] == owner));
        owners[index] = owner;
        references[index]++;
    }

    private void map(long l1, int count, byte[] disk) throws IOException {
        // The first L1 entry covers the whole card. QEMU uses the next for savevm.
        require(count == 1 || count == 2);
        claim(l1, -1, false);
        ByteBuffer table = read(l1, count * 8);
        for (int i = 0; i < count; i++) {
            long l2 = table.getLong(i * 8) & Long.MAX_VALUE;
            if (table.getLong(i * 8) == 0 && i == 1) continue;
            claim(l2, -2 - i, disk == null);
            ByteBuffer entries = read(l2, CLUSTER);
            for (int j = 0; j < ENTRIES; j++) {
                long entry = entries.getLong(j * 8);
                if (entry == 0 || entry == 1) continue;
                require(i != 0 || j < DISK / CLUSTER);
                long offset = entry & (Long.MAX_VALUE - 1);
                claim(offset, i * ENTRIES + j + 1, disk == null);
                require(offset <= length - CLUSTER);
                if (disk != null && i == 0 && (entry & 1) == 0)
                    read(offset, ByteBuffer.wrap(disk, j * CLUSTER, CLUSTER).slice());
            }
        }
    }

    byte[] readDisk() throws IOException {
        ByteBuffer h = read(0, CLUSTER);
        require(h.getInt(0) == 0x514649fb && h.getInt(4) == 3 && h.getLong(8) == 0 &&
                h.getInt(16) == 0 && h.getInt(20) == 16 && h.getLong(24) == DISK &&
                h.getInt(32) == 0 && h.getInt(56) == 1 && h.getLong(72) == 0 &&
                h.getLong(80) == 0 && h.getLong(88) == 0 && h.getInt(96) == 4);
        int header = h.getInt(100);
        require(header == 104 || (header == 112 && h.getLong(104) == 0));
        // Only QEMU's optional feature name table may precede the end marker.
        if (h.getInt(header) == 0x6803f857) {
            int size = h.getInt(header + 4);
            require(size > 0 && size % 48 == 0 && size <= CLUSTER - header - 16);
            header += 8 + size;
        }
        require(h.getLong(header) == 0);
        references[0] = 1;
        long table = h.getLong(48);
        claim(table, -1, false);
        ByteBuffer refs = read(table, CLUSTER);
        for (int i = 8; i < CLUSTER; i += 8) require(refs.getLong(i) == 0);
        claim(refs.getLong(0), -1, false);
        ByteBuffer counts = read(refs.getLong(0), CLUSTER);

        byte[] disk = new byte[DISK];
        map(h.getLong(40), h.getInt(36), disk);
        long snapshot = h.getLong(64);
        if (h.getInt(60) == 1) {
            claim(snapshot, -1, false);
            ByteBuffer info = read(snapshot, 56);
            int extra = info.getInt(36), id = info.getShort(12);
            require((extra == 16 || extra == 24) && id > 0 && id <= 32 &&
                    info.getShort(14) == 4 && info.getLong(48) == DISK);
            long state = info.getLong(40);
            require(state >= 0 && state <= ENTRIES * CLUSTER && (state == 0 || info.getInt(8) == 2));
            require(read(snapshot + 40 + extra + id, 4).getInt(0) == 0x75736572); // user
            map(info.getLong(0), info.getInt(8), null);
        } else require(h.getInt(60) == 0 && snapshot == 0);
        for (int i = 0; i < CLUSTER / 2; i++)
            require(counts.getShort(i * 2) == (i < references.length ? references[i] : 0));
        return disk;
    }
}
