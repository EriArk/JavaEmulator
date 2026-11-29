// SPDX-License-Identifier: GPL-3.0-only
package ru.woesss.j2me.installer;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import ru.woesss.j2me.jar.Descriptor;

/** An EZplus download contains a length-delimited JAD, a JAR and sometimes two trailer bytes. */
final class KjxPackage {
    private KjxPackage() {}

    static Descriptor extract(File source, File jar) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(source, "r")) {
            if (in.readUnsignedByte() != 'K' || in.readUnsignedByte() != 'J' || in.readUnsignedByte() != 'X')
                throw new IOException("Invalid KJX signature");
            in.readUnsignedByte();
            in.skipBytes(in.readUnsignedByte());
            int size = in.readUnsignedShort();
            in.skipBytes(in.readUnsignedByte());
            byte[] jad = new byte[size];
            in.readFully(jad);
            String text = new String(jad, StandardCharsets.UTF_8);
            if (text.indexOf('\ufffd') >= 0) text = new String(jad, Charset.forName("Windows-31J"));
            Descriptor descriptor = new Descriptor(text, true);
            long offset = in.getFilePointer();
            long length = in.length() - offset;
            if (in.readInt() != 0x504b0304) throw new IOException("Missing JAR in KJX");
            // Keep legacy size discrepancies unless the declared boundary really ends a ZIP.
            long declared = Long.parseLong(descriptor.getAttrs().get("MIDlet-Jar-Size"));
            if (declared >= 22 && length == declared + 2) {
                in.seek(offset + declared - 22);
                if (in.readInt() == 0x504b0506) {
                    in.seek(offset + declared - 2);
                    if (in.readUnsignedShort() == 0) length = declared;
                }
            }
            in.seek(offset);
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(jar))) {
                byte[] buffer = new byte[8192];
                while (length > 0) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("KJX import cancelled");
                    int count = (int)Math.min(length, buffer.length);
                    in.readFully(buffer, 0, count);
                    out.write(buffer, 0, count);
                    length -= count;
                }
            }
            descriptor.getAttrs().put("AbyssME-Container", "KJX");
            return descriptor;
        }
    }
}
