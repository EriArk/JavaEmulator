// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32C;

/** A sparse, synthetic QCOW2 with just the structures visited by the checked reader.
 * The active disk and the user snapshot have different file contents. No boot code. */
final class PhoneCard {
    private static final int CLUSTER = 65536, BLOCK = 4096, SUPER = 1024;
    private static final int DATA = 528, JOURNAL = 1024;
    private final ByteBuffer disk = ByteBuffer.allocate(3 * CLUSTER).order(ByteOrder.LITTLE_ENDIAN);
    private final Node root = new Node(2, 2, null);
    private int inode = 10, next = DATA, marker;
    boolean dirty;

    private static final class Node {
        final Map<String, Node> children = new LinkedHashMap<>();
        final int id, type;
        final byte[] payload;
        Node(int id, int type, byte[] value) { this.id = id; this.type = type; this.payload = value; }
    }

    PhoneCard() {
        directory("lost+found");
        directory("work/work");
        directory("upper");
    }

    private Node directory(String path) {
        Node node = root;
        if (!path.isEmpty()) for (String part : path.split("/"))
            node = node.children.computeIfAbsent(part, ignored -> new Node(++inode, 2, null));
        return node;
    }

    PhoneCard file(String path, String content) {
        return file(path, content.getBytes(StandardCharsets.UTF_8), 1);
    }

    PhoneCard file(String path, byte[] content, int type) {
        int slash = path.lastIndexOf('/');
        Node parent = directory(slash < 0 ? "" : path.substring(0, slash));
        parent.children.put(path.substring(slash + 1), new Node(++inode, type, content));
        return this;
    }

    private int checksum(int at, int size, int... prefix) {
        CRC32C crc = new CRC32C();
        if (at != SUPER) crc.update(disk.array(), SUPER + 104, 16);
        for (int n : prefix) for (int i = 0; i < 4; i++) crc.update(n >>> (8 * i));
        crc.update(disk.array(), at, size);
        return ~(int)crc.getValue();
    }

    private void mark(int block, int first, int end) {
        for (int i = first; i < end; i++) {
            int index = block * BLOCK + i / 8;
            disk.put(index, (byte)(disk.get(index) | (1 << (i % 8))));
        }
    }

    private int entry(int p, int id, int type, String name, int end) {
        byte[] utf8 = name.getBytes(StandardCharsets.UTF_8);
        int size = end == 0 ? (8 + utf8.length + 3) & ~3 : end - p;
        if (size < 8 + utf8.length) throw new AssertionError("Fixture directory full");
        disk.position(p);
        disk.putInt(id).putShort((short)size).put((byte)utf8.length).put((byte)type).put(utf8);
        return p + size;
    }

    private void write(Node node, int parent) {
        int p = 4 * BLOCK + (node.id - 1) * 256;
        boolean dir = node.type == 2;
        int size = dir ? BLOCK : node.payload.length;
        int blocks = (size + BLOCK - 1) / BLOCK;
        int block = next;
        next += blocks;
        if (next > DATA + 16 || p >= CLUSTER) throw new AssertionError("Fixture exceeds a cluster");
        int start = CLUSTER + (block - DATA) * BLOCK, links = 1;
        if (dir) {
            int end = start + BLOCK - 12;
            links = 2;
            int pos = entry(start, node.id, 2, ".", 0);
            pos = entry(pos, parent, 2, "..", node.children.isEmpty() ? end : 0);
            int left = node.children.size();
            for (Map.Entry<String, Node> item : node.children.entrySet()) {
                Node child = item.getValue();
                if (child.type == 2) links++;
                pos = entry(pos, child.id, child.type, item.getKey(), --left == 0 ? end : 0);
                write(child, node.id);
            }
            disk.putInt(end + 4, 0xde00000c);
            disk.putInt(end + 8, checksum(start, BLOCK - 12, node.id, 0));
        } else if (size > 0) {
            disk.position(start);
            disk.put(node.payload);
            if (marker == 0) marker = start - CLUSTER;
        }
        inode(node.id, dir, size, block, links);
    }

    private void inode(int id, boolean dir, int size, int block, int links) {
        int p = 4 * BLOCK + (id - 1) * 256;
        int n = (size + BLOCK - 1) / BLOCK;
        disk.putShort(p, (short)(dir ? 040755 : 0100644));
        disk.putInt(p + 4, size).putShort(p + 26, (short)links).putInt(p + 28, n * 8);
        disk.putInt(p + 32, 0x80000).putShort(p + 40, (short)0xf30a);
        disk.putShort(p + 42, (short)(n == 0 ? 0 : 1)).putShort(p + 44, (short)4);
        if (n > 0) disk.putShort(p + 56, (short)n).putInt(p + 60, block);
        disk.putShort(p + 128, (short)32);
        int crc = checksum(p, 256, id, 0);
        disk.putShort(p + 124, (short)crc).putShort(p + 130, (short)(crc >>> 16));
    }

    private void metadata() {
        int s = SUPER;
        disk.putInt(s, 8192).putInt(s + 4, 8192).putInt(s + 24, 2).putInt(s + 28, 2);
        disk.putInt(s + 32, 32768).putInt(s + 36, 32768).putInt(s + 40, 8192);
        disk.putShort(s + 56, (short)0xef53).putShort(s + 58, (short)1);
        disk.putInt(s + 76, 1).putInt(s + 84, 11).putShort(s + 88, (short)256);
        disk.putInt(s + 92, 0x3c).putInt(s + 96, dirty ? 0x2c6 : 0x2c2).putInt(s + 100, 0x46b);
        disk.putLong(s + 104, 0x12345678L).putInt(s + 224, 8).putShort(s + 254, (short)64);
        disk.put(s + 373, (byte)1).putInt(s + 1020, checksum(s, 1020));
        write(root, 2);
        inode(8, false, 4 << 20, JOURNAL, 1);
        int j = 2 * CLUSTER;
        ByteBuffer log = disk.duplicate().order(ByteOrder.BIG_ENDIAN);
        log.putInt(j, 0xc03b3998).putInt(j + 4, 4).putInt(j + 12, BLOCK).putInt(j + 16, 1024);
        disk.putLong(j + 48, disk.getLong(s + 104));
        mark(2, 0, 516);
        mark(2, DATA, next);
        mark(2, JOURNAL, JOURNAL + 1024);
        mark(2, 8192, BLOCK * 8);
        mark(3, 0, inode);
        int d = BLOCK;
        disk.putInt(d, 2).putInt(d + 4, 3).putInt(d + 8, 4);
        int blocks = checksum(2 * BLOCK, BLOCK), inodes = checksum(3 * BLOCK, 1024);
        disk.putShort(d + 24, (short)blocks).putShort(d + 56, (short)(blocks >>> 16));
        disk.putShort(d + 26, (short)inodes).putShort(d + 58, (short)(inodes >>> 16));
        disk.putShort(d + 30, (short)checksum(d, 64, 0));
    }

    byte[] image() {
        metadata();
        int c = CLUSTER;
        ByteBuffer q = ByteBuffer.allocate(14 * c);
        q.putInt(0, 0x514649fb).putInt(4, 3).putInt(20, 16).putLong(24, 32 << 20);
        q.putInt(36, 2).putLong(40, 3L * c).putLong(48, c).putInt(56, 1);
        q.putInt(60, 1).putLong(64, 8L * c).putInt(96, 4).putInt(100, 104);
        q.putLong(c, 2L * c);
        for (int i = 0; i < 14; i++) q.putShort(2 * c + 2 * i, (short)(i == 5 || i == 7 || i == 11 || i == 12 ? 2 : 1));
        q.putLong(3 * c, 4L * c).putLong(3 * c + 8, 11L * c);
        q.putLong(9 * c, 10L * c).putLong(9 * c + 8, 11L * c);
        for (int table : new int[]{4 * c, 10 * c}) {
            q.putLong(table, 5L * c).putLong(table + 8 * (DATA / 16), table == 4 * c ? 6L * c : 13L * c);
            q.putLong(table + 8 * (JOURNAL / 16), 7L * c);
        }
        q.position(5 * c);
        q.put(disk.array());
        int s = 8 * c;
        q.putLong(s, 9L * c).putInt(s + 8, 2).putShort(s + 12, (short)1).putShort(s + 14, (short)4);
        q.putInt(s + 32, c).putInt(s + 36, 16).putLong(s + 40, c).putLong(s + 48, 32 << 20);
        q.put(s + 56, (byte)'1').putInt(s + 57, 0x75736572);
        q.putLong(11 * c, 12L * c).putInt(12 * c, 0x11223344);
        q.position(13 * c);
        q.put(disk.array(), c, c);
        if (marker != 0) q.put(13 * c + marker, (byte)'!');
        return q.array();
    }
}
