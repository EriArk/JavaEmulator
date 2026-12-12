// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import ru.playsoftware.j2meloader.R;
import static org.junit.Assert.*;

public class MenuBackdropTest {
    @Test public void patternsScaleWithoutChangingPalette() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        check(AppPalette.preview(app, "amoled", Configuration.UI_MODE_NIGHT_YES));
        check(AppPalette.preview(app, "ocean", Configuration.UI_MODE_NIGHT_NO));
        for (String style : new String[]{"lavender", "midnight", "porcelain"}) {
            check(AppPalette.preview(app, style, Configuration.UI_MODE_NIGHT_NO));
            check(AppPalette.preview(app, style, Configuration.UI_MODE_NIGHT_YES));
        }
    }

    private void check(Context context) {
        int base = AppPalette.color(context, R.color.background);
        Bitmap bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
        for (String pattern : context.getResources().getStringArray(R.array.pref_menu_background_values)) {
            MenuBackdrop backdrop = new MenuBackdrop(context, pattern, 50);
            backdrop.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
            long normal = distance(backdrop, canvas, bitmap, pixels, base);
            backdrop.setIntensity(100);
            long strong = distance(backdrop, canvas, bitmap, pixels, base);
            if ("solid".equals(pattern)) {
                assertEquals(0, normal);
                assertEquals(0, strong);
            } else {
                assertTrue(pattern, normal > 0 && strong > normal);
            }
            backdrop.setIntensity(0);
            assertEquals(pattern, 0, distance(backdrop, canvas, bitmap, pixels, base));
            backdrop.setIntensity(50);
            assertTrue(pattern, "solid".equals(pattern) ||
                    distance(backdrop, canvas, bitmap, pixels, base) > 0);
        }
        bitmap.recycle();
    }

    private long distance(MenuBackdrop backdrop, Canvas canvas, Bitmap bitmap, int[] pixels, int base) {
        backdrop.draw(canvas);
        bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        long total = 0;
        for (int color : pixels) {
            total += Math.abs(Color.red(color) - Color.red(base))
                    + Math.abs(Color.green(color) - Color.green(base))
                    + Math.abs(Color.blue(color) - Color.blue(base));
        }
        return total;
    }
}
