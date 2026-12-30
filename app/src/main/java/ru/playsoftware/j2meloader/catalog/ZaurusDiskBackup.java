// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.system.ErrnoException;
import android.system.Os;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Store the occupied parts of the SL-C3000 Microdrive within the normal library backup. */
public final class ZaurusDiskBackup {
    public static final long SIZE = 4095737856L;
    private static final int CHUNK = 65536;
    private static final int MAGIC = 0x5a4d4431;
    public static final String PORTABLE = "microdrive.extents";
    private ZaurusDiskBackup() {}

    private static void check(AtomicBoolean cancelled) {
        if (cancelled != null && cancelled.get() || Thread.currentThread().isInterrupted())
            throw new CancellationException();
    }

    private static void checkFiles(File source, File output) throws IOException {
        if (!Files.isRegularFile(source.toPath(), LinkOption.NOFOLLOW_LINKS)
                || Files.isSymbolicLink(output.toPath())
                || output.exists() && (!output.isFile() || Files.isSameFile(source.toPath(), output.toPath())))
            throw new IOException("Invalid Zaurus disk path");
    }

    public static void encode(File disk, File output) throws IOException {
        encode(disk, output, null, Long.MAX_VALUE);
    }

    static void encode(File disk, File output, AtomicBoolean cancelled, long limit) throws IOException {
        check(cancelled);
        checkFiles(disk, output);
        if (disk.length() != SIZE) throw new IOException("Unexpected Zaurus disk size");
        byte[] block = new byte[CHUNK], zero = new byte[CHUNK];
        try (RandomAccessFile in = new RandomAccessFile(disk, "r");
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(output)))) {
            out.writeInt(MAGIC);
            long bytes = 12; // Header and terminating offset.
            boolean sparse = true;
            for (long offset = 0; offset < SIZE;) {
                check(cancelled);
                if (sparse) {
                    try {
                        long data = Os.lseek(in.getFD(), offset, 3); // Linux SEEK_DATA
                        if (data < offset || data >= SIZE) throw new IOException("Invalid Zaurus disk offset");
                        offset = data / CHUNK * CHUNK;
                    } catch (ErrnoException ex) {
                        if (ex.errno == android.system.OsConstants.ENXIO) break;
                        sparse = false;
                    }
                }
                in.seek(offset);
                int n = (int) Math.min(CHUNK, SIZE - offset);
                in.readFully(block, 0, n);
                if (!Arrays.equals(block, zero)) {
                    bytes += 8 + n;
                    if (bytes > limit) throw new IOException("Zaurus disk exceeds the remaining backup space");
                    out.writeLong(offset);
                    out.write(block, 0, n);
                }
                offset += n;
            }
            if (in.length() != SIZE) throw new IOException("Zaurus disk changed during backup");
            out.writeLong(-1);
        }
    }

    public static void decode(File portable, File temp) throws IOException {
        checkFiles(portable, temp);
        try (RandomAccessFile out = new RandomAccessFile(temp, "rw")) {
            read(portable, out, null);
        }
    }

    /** Check the extent stream without creating a second, expanded disk in backup staging. */
    static void validate(File portable, AtomicBoolean cancelled) throws IOException {
        read(portable, null, cancelled);
    }

    private static void read(File portable, RandomAccessFile out, AtomicBoolean cancelled) throws IOException {
        check(cancelled);
        byte[] block = new byte[CHUNK];
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(portable.toPath(), LinkOption.NOFOLLOW_LINKS)))) {
            if (in.readInt() != MAGIC) throw new IOException("Invalid Zaurus disk backup");
            if (out != null) {
                out.setLength(0);
                out.setLength(SIZE);
            }
            long last = -1;
            for (long offset; (offset = in.readLong()) != -1; last = offset) {
                check(cancelled);
                if (offset <= last || offset < 0 || offset >= SIZE || offset % CHUNK != 0)
                    throw new IOException("Invalid Zaurus disk extent");
                int n = (int) Math.min(CHUNK, SIZE - offset);
                if (out == null) {
                    if (in.skipBytes(n) != n) throw new EOFException("Truncated Zaurus disk extent");
                } else {
                    in.readFully(block, 0, n);
                    out.seek(offset);
                    out.write(block, 0, n);
                }
            }
            if (in.read() != -1) throw new IOException("Unexpected data after Zaurus disk");
        }
    }
}
