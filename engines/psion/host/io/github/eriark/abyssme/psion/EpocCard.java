// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.psion;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** A partitioned FAT16 CompactFlash card containing the original installer. */
final class EpocCard {
    private static void ascii(byte[] bytes, int offset, String text) {
        byte[] value = text.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(value, 0, bytes, offset, value.length);
    }
    static void create(File sis, File target) throws IOException {
        long length = sis.length();
        int sectors = 16384;
        while (length > (sectors - 1024L) * 512 && sectors < 262144) sectors *= 2;
        if (length == 0 || length > (sectors - 1024L) * 512) throw new IOException("SIS does not fit on the guest card");
        int part = sectors - 32, cluster = 1, fat;
        while (true) {
            int divisor = 128 * cluster + 1;
            fat = (part - 33 + divisor - 1) / divisor;
            if (fat <= 255) break;
            cluster *= 2;
        }
        int root = 33 + 2 * fat;
        byte[] header = new byte[(root + 32) * 512];
        ByteBuffer b = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        b.position(446);
        b.put(new byte[]{(byte)128,1,1,0,(byte)(part <= 65535 ? 4 : 6),1,(byte)160,98});
        b.putInt(32).putInt(part);
        b.putShort(510,(short)0xaa55);
        int boot = 32 * 512;
        b.position(boot);
        b.put((byte)0xe9).put((byte)0).put((byte)0x90);
        ascii(header,boot+3,"EPOC");
        b.position(boot+11);
        b.putShort((short)512).put((byte)cluster).putShort((short)1).put((byte)2).putShort((short)512)
            .putShort((short)(part <= 65535 ? part : 0)).put((byte)0xf8).putShort((short)fat)
            .putShort((short)32).putShort((short)2).putInt(32).putInt(part > 65535 ? part : 0)
            .put((byte)128).put((byte)0).put((byte)0x29).putInt(0x5053494f);
        ascii(header,boot+43,"NO NAME    FAT16   ");
        b.putShort(boot+510,(short)0xaa55);
        int clusters = (int)((length + cluster*512 - 1)/(cluster*512));
        for (int copy=0; copy<2; copy++) {
            b.position((33 + copy*fat)*512);
            b.putShort((short)0xfff8).putShort((short)-1).putShort((short)-1).putShort((short)-1);
            for (int i=0; i<clusters; i++) b.putShort((short)(i+1 == clusters ? -1 : i+5));
        }
        ascii(header,root*512,"GAME    SIS");
        b.put(root*512+11,(byte)32).putShort(root*512+26,(short)4).putInt(root*512+28,(int)length);
        try (RandomAccessFile out = new RandomAccessFile(target,"rw"); InputStream in = new FileInputStream(sis)) {
            out.setLength(sectors*512L);
            out.seek(0); out.write(header);
            out.seek(header.length + 2L*cluster*512);
            byte[] buf = new byte[65536];
            int n;
            while ((n=in.read(buf)) != -1) out.write(buf,0,n);
        }
    }
}
