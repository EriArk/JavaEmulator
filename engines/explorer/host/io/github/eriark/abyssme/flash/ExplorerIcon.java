// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.flash;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.zip.InflaterInputStream;

final class ExplorerIcon {
    private ExplorerIcon() {}
    static void extract(InputStream in, String name, File dest) throws IOException {
        byte[] bitmap;
        if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".swf")) {
            DataInputStream header = new DataInputStream(in);
            int kind = header.readUnsignedByte();
            if (header.readUnsignedShort() != 0x5753 || (kind != 'C' && kind != 'F')) return;
            header.readUnsignedByte();
            int size = Integer.reverseBytes(header.readInt());
            if (size < 12 || size > (8 << 20)) return;
            DataInputStream body = new DataInputStream(kind == 'C' ? new InflaterInputStream(in) : in);
            byte[] b = new byte[size - 8];
            body.readFully(b);
            int pos = (5 + 4 * ((b[0] & 255) >>> 3) + 7) / 8 + 4;
            bitmap = null;
            while (pos + 2 <= b.length) {
                int tag = (b[pos] & 255) | ((b[pos+1] & 255) << 8);
                pos += 2;
                int len = tag & 63;
                if (len == 63) {
                    if (pos + 4 > b.length) return;
                    len = (b[pos]&255) | ((b[pos+1]&255)<<8) | ((b[pos+2]&255)<<16) | (b[pos+3]<<24);
                    pos += 4;
                }
                if (len < 0 || len > b.length - pos) return;
                if ((tag >>> 6) == 21 && len > 2) {
                    bitmap = java.util.Arrays.copyOfRange(b, pos+2, pos+len);
                    break;
                }
                pos += len;
            }
            if (bitmap == null) return;
        } else {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) >= 0;) {
                if (bytes.size() + n > (4 << 20)) return;
                bytes.write(buf, 0, n);
            }
            bitmap = bytes.toByteArray();
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bitmap, 0, bitmap.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return;
        o.inSampleSize = 1;
        while (Math.max(o.outWidth,o.outHeight) / o.inSampleSize > 512) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap image = BitmapFactory.decodeByteArray(bitmap, 0, bitmap.length, o);
        if (image != null) try (OutputStream out = new FileOutputStream(dest)) {
            image.compress(Bitmap.CompressFormat.PNG,100,out);
        } finally { image.recycle(); }
    }
}
