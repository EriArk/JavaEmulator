/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Optional full-screen printed backing. No files or layout scripts are extracted. */
final class TigerArtwork {
    private TigerArtwork() {}

    static int[] load(File directory, int width, int height) {
        File file = new File(directory, "tbatmana.zip");
        if (!file.isFile() || file.length() > 16 * 1024 * 1024) return null;
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry bg = zip.getEntry("bg.jpg");
            if (bg == null || bg.getSize() <= 0 || bg.getSize() > 8 * 1024 * 1024) return null;
            byte[] data = new byte[(int) bg.getSize()];
            try (InputStream input = zip.getInputStream(bg)) {
                for (int offset = 0; offset < data.length;) {
                    int n = input.read(data, offset, data.length - offset);
                    if (n <= 0) return null;
                    offset += n;
                }
                if (input.read() != -1) return null;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0 ||
                    options.outWidth > 8192 || options.outHeight > 8192) return null;
            options.inSampleSize = 1;
            while (options.outWidth / options.inSampleSize > width * 2 ||
                    options.outHeight / options.inSampleSize > height * 2) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap source = BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (source == null) return null;
            try {
                Bitmap scaled = Bitmap.createScaledBitmap(source, width, height, true);
                try {
                    int[] pixels = new int[width * height];
                    scaled.getPixels(pixels, 0, width, 0, 0, width, height);
                    return pixels;
                } finally {
                    if (source != scaled) scaled.recycle();
                }
            } finally {
                source.recycle();
            }
        } catch (IOException | RuntimeException ignored) {
            // A missing or unreadable optional backing must not block the LCD.
            return null;
        }
    }

    static void apply(int[] background, int[] frame) {
        for (int i = 0; i < background.length; ++i) {
            int ink = frame[i];
            if (ink == 0xffd5d9c7 || ink == 0xffffffff) frame[i] = background[i];
            else if (ink != 0xff000000) {
                int transmission = Math.min(256, ((ink >> 8) & 255) * 256 / 217);
                int color = background[i];
                frame[i] = 0xff000000 | ((((color & 0xff00ff) * transmission) >>> 8) & 0xff00ff)
                        | ((((color & 0xff00) * transmission) >>> 8) & 0xff00);
            }
        }
    }
}
