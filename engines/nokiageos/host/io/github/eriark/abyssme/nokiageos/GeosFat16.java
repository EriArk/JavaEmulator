// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

// Builds a new disk in a private staging directory. Never updates a live FAT.
final class GeosFat16 {
    static final String GEOMETRY = "512,63,16,65";
    private static final int SECTOR = 512, SECTORS = 63 * 16 * 65, START = 63;
    private static final int FAT = START + 1, FAT_SIZE = 128, ROOT = FAT + 2 * FAT_SIZE;
    private static final int DATA = ROOT + 32, CLUSTER = 2 * SECTOR;
    private static final int LIMIT = 2 + (SECTORS - DATA) / 2;
    private static final int TAG = 428;
    private final ByteBuffer fat = buffer(FAT_SIZE * SECTOR);
    private final RandomAccessFile disk;
    private final byte[] transfer = new byte[16384];
    private int next = 2;
    private int kernelSector, kernelSize;

    private GeosFat16(RandomAccessFile disk) {
        this.disk = disk;
        fat.putShort((short) 0xfff8).putShort((short) 0xffff);
    }

    static void create(File root, File output, byte[] loader) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(output, "rw")) {
            file.setLength(0);
            file.setLength((long) SECTORS * SECTOR);
            GeosFat16 volume = new GeosFat16(file);
            volume.directory(root, 0, 0, 0);
            volume.headers(loader);
            file.getFD().sync();
        }
    }

    static boolean externalDos(File image) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(image, "r")) {
            file.seek(TAG);
            if (file.length() != SECTORS * SECTOR || file.readInt() != 0x47454f53)
                throw new IOException("Invalid Communicator disk. Restore this game's backup.");
            int start = Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
            int count = Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
            if (start == 0 && count == 0)
                return false;
            if (start != DATA || count < 1 || count > 512)
                throw new IOException("Invalid Communicator boot extent");
            return true;
        }
    }

    private static ByteBuffer buffer(int bytes) {
        return ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    private void headers(byte[] loader) throws IOException {
        ByteBuffer mbr = buffer(SECTOR);
        if (kernelSize != 0) {
            if (loader == null || loader.length < 1 || loader.length > TAG)
                throw new IOException("Missing Communicator boot code");
            mbr.put(loader);
        }
        mbr.position(TAG);
        mbr.put("GEOS".getBytes(StandardCharsets.US_ASCII));
        mbr.putShort((short) kernelSector).putShort((short) kernelSize);
        mbr.position(446);
        // First CHS 0/1/1, last CHS 64/15/63, one FAT16 partition.
        mbr.put(new byte[] {(byte) 0x80, 1, 1, 0, 6, 15, 63, 64});
        mbr.putInt(START).putInt(SECTORS - START);
        mbr.putShort(510, (short) 0xaa55);
        disk.seek(0);
        disk.write(mbr.array());

        ByteBuffer bpb = buffer(SECTOR);
        bpb.put(new byte[] {(byte) 0xeb, (byte) 0xfe, (byte) 0x90});
        bpb.put("ABYSSME ".getBytes(StandardCharsets.US_ASCII));
        bpb.putShort((short) SECTOR).put((byte) 2).putShort((short) 1).put((byte) 2);
        bpb.putShort((short) 512).putShort((short) (SECTORS - START)).put((byte) 0xf8);
        bpb.putShort((short) FAT_SIZE).putShort((short) 63).putShort((short) 16);
        bpb.putInt(START).putInt(0).put((byte) 0x80).put((byte) 0).put((byte) 0x29);
        bpb.putInt(0x534f4547).put("NO NAME    FAT16   ".getBytes(StandardCharsets.US_ASCII));
        bpb.putShort(510, (short) 0xaa55);
        disk.seek(START * SECTOR);
        disk.write(bpb.array());
        disk.write(fat.array());
        disk.write(fat.array());
    }

    private int allocate(long bytes) throws IOException {
        if (bytes == 0)
            return 0;
        if (bytes < 0 || bytes > (long) (LIMIT - next) * CLUSTER)
            throw new IOException("Communicator disk is full");
        int first = next;
        int end = next + (int) ((bytes + CLUSTER - 1) / CLUSTER);
        while (next < end) {
            next++;
            fat.putShort((short) (next == end ? 0xffff : next));
        }
        return first;
    }

    private static int offset(int cluster) {
        return cluster == 0 ? ROOT * SECTOR : DATA * SECTOR + (cluster - 2) * CLUSTER;
    }

    private void directory(File dir, int current, int parent, int depth) throws IOException {
        File[] children = dir.listFiles();
        if (children == null || depth > 16 || children.length > (current == 0 ? 512 : 4096))
            throw new IOException("Invalid Communicator directory");
        Arrays.sort(children, Comparator.comparing(f -> f.getName().equals("KERNEL.SYS") ? "" : f.getName()));
        ByteBuffer entries = buffer(32 * (children.length + (current == 0 ? 0 : 2)));
        if (current != 0) {
            entry(entries, ".          ", true, current, 0);
            entry(entries, "..         ", true, parent, 0);
        }
        Set<String> names = new HashSet<>();
        for (File child : children) {
            if (Files.isSymbolicLink(child.toPath()) || (!child.isDirectory() && !child.isFile()))
                throw new IOException("Unexpected Communicator file type");
            String name = shortName(child.getName());
            if (!names.add(name))
                throw new IOException("Duplicate DOS name " + child.getName());
            boolean folder = child.isDirectory();
            long bytes = folder ? 0 : child.length();
            int start;
            if (folder) {
                String[] files = child.list();
                if (files == null || files.length > 4096)
                    throw new IOException("Invalid Communicator folder");
                start = allocate((files.length + 2L) * 32);
                directory(child, start, current, depth + 1);
            } else {
                start = allocate(bytes);
                if (current == 0 && child.getName().equals("KERNEL.SYS")) {
                    if (start != 2 || bytes > 256 * 1024)
                        throw new IOException("Expected a FreeDOS kernel of at most 256 KiB");
                    kernelSector = DATA;
                    kernelSize = (int) ((bytes + SECTOR - 1) / SECTOR);
                }
                disk.seek(offset(start));
                try (InputStream in = new FileInputStream(child)) {
                    long remaining = bytes;
                    int n;
                    while ((n = in.read(transfer)) != -1) {
                        if ((remaining -= n) < 0)
                            throw new IOException("Communicator file grew during installation");
                        disk.write(transfer, 0, n);
                    }
                    if (remaining != 0)
                        throw new IOException("Incomplete Communicator file");
                }
            }
            entry(entries, name, folder, start, (int) bytes);
        }
        disk.seek(offset(current));
        disk.write(entries.array());
    }

    private static String shortName(String file) throws IOException {
        String[] parts = file.split("\\.", -1);
        if (parts.length > 2 || parts[0].length() > 8 || (parts.length == 2 && parts[1].length() > 3)
                || !GeosLibrary.DOS.newEncoder().canEncode(file))
            throw new IOException("Use DOS 8.3 names in the Communicator files: " + file);
        for (String part : parts) {
            if (part.isEmpty() || part.matches(".*[\\p{Cntrl} \"*+,/:;<=>?\\\\\\[\\]|].*"))
                throw new IOException("Invalid DOS filename " + file);
        }
        return (parts[0] + "        ").substring(0, 8)
            + ((parts.length == 2 ? parts[1] : "") + "   ").substring(0, 3);
    }

    private static void entry(ByteBuffer dir, String name, boolean folder, int cluster, int size) {
        byte[] encoded = name.getBytes(GeosLibrary.DOS);
        if ((encoded[0] & 255) == 0xe5)
            encoded[0] = 5;
        dir.put(encoded).put((byte) (folder ? 0x10 : 0x20));
        dir.position(dir.position() + 10);
        dir.putShort((short) 0).putShort((short) 0x2821); // 2000-01-01
        dir.putShort((short) cluster).putInt(size);
    }
}
