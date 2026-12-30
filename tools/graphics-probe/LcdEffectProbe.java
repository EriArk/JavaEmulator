/* SPDX-License-Identifier: GPL-3.0-only */
import android.graphics.Canvas;
import android.graphics.RectF;
import ru.playsoftware.j2meloader.ui.LcdEffect;

/** Exercise the production draw path with generated bounds and a recording canvas. */
public final class LcdEffectProbe {
    private static final LcdEffect lcd = new LcdEffect();

    private static Canvas draw(int mode, int strength, int scale) {
        Canvas canvas = new Canvas();
        lcd.draw(canvas, new RectF(0, 0, 8 * scale, 6 * scale), 8, 6, 0, mode, strength);
        return canvas;
    }

    private static void expect(int mode, int strength, int scale, int wash, int grid) {
        Canvas canvas = draw(mode, strength, scale);
        if (canvas.wash != wash || canvas.grid != grid) {
            throw new AssertionError("Mode " + mode + " at " + strength + "% and " + scale
                    + "x submitted wash " + canvas.wash + " and grid " + canvas.grid);
        }
    }

    public static void main(String[] args) {
        // -1 means no call. Zero is a submitted, fully transparent paint.
        expect(0, 100, 4, -1, -1);
        expect(3, 100, 4, -1, -1);
        expect(1, 0, 1, -1, -1);
        expect(2, -1, 4, -1, -1);
        expect(1, 70, 2, 6, -1);
        expect(2, 70, 3, 12, 34);
        expect(1, 70, 4, 6, 34);
        expect(2, 70, 4, 12, 67);
        expect(1, 100, 4, 8, 48);
        expect(2, 101, 4, 17, 96);

        int transparent = 0;
        for (int mode = 1; mode <= 2; mode++) {
            for (int scale = 1; scale <= 4; scale++) {
                int previous = 0;
                int missing = 0;
                for (int strength = 1; strength <= 100; strength++) {
                    Canvas canvas = draw(mode, strength, scale);
                    if (canvas.wash < previous || (scale <= 2 && canvas.grid != -1)) {
                        throw new AssertionError("Wash decreased or grid present at small scale");
                    }
                    if (canvas.wash <= 0 && canvas.grid <= 0) missing++;
                    previous = canvas.wash;
                }
                System.out.println(LcdEffect.NAMES[mode] + " " + scale + "x transparent " + missing + "/100");
                transparent += missing;
            }
        }
        if (transparent != 0) throw new AssertionError(transparent + " fully transparent LCD draws");
        expect(1, 1, 4, 1, 0);
        expect(2, 1, 4, 1, 1);
        expect(1, 6, 2, 1, -1);
        expect(2, 2, 2, 1, -1);
    }
}
