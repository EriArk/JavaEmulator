// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

/** Sample flat areas inside the artwork after scaling the surface back to 800 by 480. */
final class FrameChecks {
    interface Pixels {
        int at(int x, int y);
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void pixel(Pixels pixels, int x, int y, int expected) {
        int actual = pixels.at(x, y);
        // Allow one RGB565 quantization step on a lower precision surface.
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((actual >> shift) & 255) - ((expected >> shift) & 255)) > 8) {
                throw new AssertionError("pixel (" + x + ", " + y + ") expected " +
                        Integer.toHexString(expected) + " got " + Integer.toHexString(actual));
            }
        }
    }

    static void board(Pixels pixels, int mask) {
        pixel(pixels, 618, 448, 0x1e5265); // Reset button
        for (int cell = 0; cell < 15; cell++) {
            // The clear banner covers the middle row on the solved board.
            if (mask == 0 && cell / 5 == 1) continue;
            int color = (mask & (1 << cell)) != 0 ? 0xfff9cc : 0x0b233b;
            pixel(pixels, 162 + (cell % 5) * 120, 110 + (cell / 5) * 120, color);
        }
        if (mask == 0) {
            pixel(pixels, 400, 190, 0x9fe8dd);
            pixel(pixels, 400, 290, 0x9fe8dd);
            pixel(pixels, 191, 212, 0x071b30); // First letter of HARBOR CLEAR
        }
    }

    static void chimes(Pixels pixels) {
        // The guest sets green for Play() and blue for a panned Play(volume, pitch, pan).
        pixel(pixels, 400, 240, 0x30c0c0);
        pixel(pixels, 100, 60, 0x30c0c0);
        pixel(pixels, 700, 420, 0x30c0c0);
    }
}
