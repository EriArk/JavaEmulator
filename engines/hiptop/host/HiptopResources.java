// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.hiptop;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Properties;
import java.util.zip.CRC32;

/** Catalogue metadata from the SDK's J4FF resource databases. */
final class HiptopResources {
    private static final int ICON = -1004, SPLASH = -1006, TITLE = -1001;
    private static final int DPLT = 0x44704c54, PLTE = 0x504c5445;
    private static final long PNG = 0x89504e470d0a1a0aL;

    static void read(InputStream stream, long fileSize, File directory, Properties info) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        byte[] header = new byte[256];
        in.readFully(header);
        ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        long skip = Integer.toUnsignedLong(h.getInt(180)) + (header[4] == 'V' && header[5] == '2' ? 8 : 0);
        long remaining = fileSize - 256 - skip;
        while (skip > 0) {
            long moved = in.skip(skip);
            if (moved == 0) { in.readByte(); moved = 1; }
            skip -= moved;
        }
        while (remaining >= 20) {
            byte[] prefix = new byte[20];
            in.readFully(prefix);
            ByteBuffer db = ByteBuffer.wrap(prefix).order(ByteOrder.LITTLE_ENDIAN);
            int size = db.getInt(8);
            if (db.getInt(0) != 0x4646344a || size < 20 || size > remaining || size > 32*1024*1024) return;
            byte[] data = new byte[size];
            System.arraycopy(prefix,0,data,0,20);
            in.readFully(data,20,size-20);
            db = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            int groups = db.getInt(16);
            db.position(20);
            for (int group = 0; group < groups && db.remaining() >= 8; group++) {
                int type = db.getInt(), count = db.getInt();
                if (count < 0 || count > db.remaining()/12) return;
                for (int i=0; i<count; i++) {
                    int id=db.getInt(), length=db.getInt(), offset=db.getInt();
                    if (length < 0 || offset < 0 || length > size-offset) continue;
                    if (type == 1 && id == TITLE && length > 0 && length < 1024)
                        info.setProperty("title",new String(data,offset,length,StandardCharsets.UTF_8));
                    if (type == 2 && (id == ICON || id == SPLASH) && length <= 4*1024*1024) {
                        byte[] png = image(data,offset,length);
                        if (png != null) Files.write(new File(directory,id == ICON ? "icon.png" : "cover.png").toPath(),png);
                    }
                }
            }
            remaining -= size;
        }
    }

    // The handset stores an BGR565 DpLT chunk in otherwise standard indexed PNGs.
    private static byte[] image(byte[] data, int offset, int length) throws IOException {
        ByteBuffer in = ByteBuffer.wrap(data,offset,length).slice();
        if (length < 8 || in.getLong() != PNG) return null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(length);
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeLong(PNG);
        while (in.remaining() >= 12) {
            int pos=in.position(), n=in.getInt(), type=in.getInt();
            if (n<0 || n>in.remaining()-4) return null;
            if (type == DPLT) {
                if (n == 0 || n > 512 || n%2 != 0) return null;
                ByteArrayOutputStream chunk = new ByteArrayOutputStream();
                DataOutputStream palette = new DataOutputStream(chunk);
                palette.writeInt(PLTE);
                for (int i=0;i<n;i+=2) {
                    int rgb=(in.get()&255) | ((in.get()&255)<<8);
                    int b=rgb>>11, g=(rgb>>5)&63, r=rgb&31;
                    palette.writeByte((r<<3)|(r>>2)); palette.writeByte((g<<2)|(g>>4)); palette.writeByte((b<<3)|(b>>2));
                }
                byte[] contents=chunk.toByteArray();
                CRC32 crc=new CRC32(); crc.update(contents);
                out.writeInt(contents.length-4); out.write(contents); out.writeInt((int)crc.getValue());
            } else out.write(data,offset+pos,n+12);
            in.position(pos+n+12);
            if (type==0x49454e44) return bytes.toByteArray();
        }
        return null;
    }
}
