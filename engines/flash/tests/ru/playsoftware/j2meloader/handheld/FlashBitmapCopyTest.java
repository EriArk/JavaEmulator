/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import android.graphics.Bitmap;
import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

public final class FlashBitmapCopyTest {
    @Test public void tightAndPaddedRgbaMatchEvenWithoutTrailingPadding() {
        int[] expected = {0xffff0000, 0xff00ff00, 0xff0000ff, 0xff123456};
        for (int stride : new int[] {8, 16}) {
            Bitmap bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
            bitmap.setHasAlpha(false);
            ByteBuffer source = ByteBuffer.allocateDirect(4 + stride + 8);
            for (int i = 0; i < 4; i++) {
                int rgb = expected[i];
                source.position(4 + i / 2 * stride + i % 2 * 4);
                source.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) 255);
            }
            source.position(4);
            ByteBuffer scratch = HandheldWebDisplay.copyFrame(source, stride, bitmap, null);
            int[] result = new int[4];
            bitmap.getPixels(result, 0, 2, 0, 0, 2, 2);
            assertArrayEquals(expected, result);
            if (stride == 8) assertNull(scratch);
            else assertNotNull(scratch);
            source.position(4);
            assertSame(scratch, HandheldWebDisplay.copyFrame(source, stride, bitmap, scratch));
            bitmap.recycle();
        }
    }
}
