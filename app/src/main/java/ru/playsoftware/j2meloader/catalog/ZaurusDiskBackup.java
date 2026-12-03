// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.system.ErrnoException;
import android.system.Os;
import java.io.*;
import java.util.Arrays;

/** Store the occupied parts of the SL-C3000 Microdrive within the normal library backup. */
public final class ZaurusDiskBackup {
    private static final long SIZE = 4095737856L;
    private static final int CHUNK = 65536;
    private static final int MAGIC = 0x5a4d4431;
    public static final String PORTABLE = "microdrive.extents";
    private ZaurusDiskBackup() {}

    public static void encode(File disk, File output) throws IOException {
        byte[] block = new byte[CHUNK], zero = new byte[CHUNK];
        try (RandomAccessFile in = new RandomAccessFile(disk,"r");
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(output)))) {
            if (in.length() != SIZE) throw new IOException("Unexpected Zaurus disk size");
            out.writeInt(MAGIC);
            boolean sparse = true;
            for (long offset = 0; offset < SIZE;) {
                if (sparse) {
                    try {
                        long data = Os.lseek(in.getFD(), offset, 3); // Linux SEEK_DATA
                        offset = data / CHUNK * CHUNK;
                    } catch (ErrnoException ex) {
                        if (ex.errno == android.system.OsConstants.ENXIO) break;
                        sparse = false;
                    }
                }
                in.seek(offset);
                int n = (int)Math.min(CHUNK, SIZE-offset);
                in.readFully(block,0,n);
                if (!Arrays.equals(block,zero)) {
                    out.writeLong(offset);
                    out.write(block,0,n);
                }
                offset += n;
            }
            out.writeLong(-1);
        }
    }
    public static void decode(File portable, File temp) throws IOException {
        byte[] block = new byte[CHUNK];
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(portable)));
             RandomAccessFile out = new RandomAccessFile(temp,"rw")) {
            if (in.readInt() != MAGIC) throw new IOException("Invalid Zaurus disk backup");
            out.setLength(0);
            out.setLength(SIZE);
            long last = -1;
            for (long offset; (offset = in.readLong()) != -1; last = offset) {
                if (offset <= last || offset < 0 || offset >= SIZE || offset % CHUNK != 0)
                    throw new IOException("Invalid Zaurus disk extent");
                int n = (int)Math.min(CHUNK,SIZE-offset);
                in.readFully(block,0,n);
                out.seek(offset);
                out.write(block,0,n);
            }
            if (in.read() != -1) throw new IOException("Unexpected data after Zaurus disk");
        }
    }
}
