// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.coolbar;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import ru.playsoftware.j2meloader.applist.GameArtwork;

final class CoolbarIcon {
    private CoolbarIcon() {}

    static void write(byte[] resource, File target) throws IOException {
        byte[] image = resource;
        // The section's type byte precedes the handset GIF header and RGB565 palette.
        if (resource.length >= 9 && resource[0] == 1) {
            int flags = resource[5] & 255;
            int colors = 2 << (flags & 7);
            int blocks = 8 + 2 * colors;
            int descriptor = blocks + 8;
            if ((flags & 128) == 0 || descriptor + 10 > resource.length
                    || resource[blocks] != 0x21 || resource[blocks + 1] != (byte)0xf9
                    || resource[descriptor] != 0x2c) return;
            ByteArrayOutputStream gif = new ByteArrayOutputStream();
            gif.write("GIF89a".getBytes(StandardCharsets.US_ASCII));
            gif.write(resource, descriptor + 5, 4); // Logical width and height.
            gif.write(128 | (flags & 7));
            gif.write(0);
            gif.write(0);
            for (int i = 8; i < blocks; i += 2) {
                int rgb = (resource[i] & 255) << 8 | (resource[i + 1] & 255);
                gif.write((rgb >>> 11) * 255 / 31);
                gif.write((rgb >>> 5 & 63) * 255 / 63);
                gif.write((rgb & 31) * 255 / 31);
            }
            gif.write(resource, blocks, resource.length - blocks);
            image = gif.toByteArray();
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(image, 0, image.length, options);
        if (options.outWidth <= 0 || options.outHeight <= 0
                || (long)options.outWidth * options.outHeight > 1048576) return;
        Bitmap bitmap = BitmapFactory.decodeByteArray(image, 0, image.length);
        if (bitmap != null) {
            try { GameArtwork.writeBitmap(target, bitmap); }
            finally { bitmap.recycle(); }
        }
    }
}
