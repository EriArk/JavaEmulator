// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Assembly.XNA;
import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.util.Arrays;

/** Inline XNA 4 SpriteFont with a Color atlas and per-character bearings. */
final class SpriteFont {
    private final Xap.Texture atlas;
    private final Screen.Rect[] glyphs, crops;
    private final char[] characters;
    private final float[] left, width, right;
    private final int line, fallback;
    private final float spacing;

    private static int list(Bytes in, String[] readers, String type) {
        String name = Xap.reader(in, readers);
        String prefix = XNA + "Content.ListReader`1[[" + type;
        require(name.startsWith(prefix + ",") && name.endsWith("]]") &&
                name.indexOf(']', prefix.length()) == name.length() - 2, "Incorrect SpriteFont list type");
        int count = in.i32();
        require(count > 0 && count <= 1024, "Invalid SpriteFont list size");
        return count;
    }

    private static Screen.Rect rectangle(Bytes in) {
        return new Screen.Rect(in.i32(), in.i32(), in.i32(), in.i32());
    }

    private static float metric(Bytes in) {
        float value = Float.intBitsToFloat(in.i32());
        require(Math.abs(value) <= 4096, "Invalid SpriteFont metric");
        return value;
    }

    // BinaryReader.ReadChar uses UTF-8. Each map entry must fit one UTF-16 code unit.
    private static char character(Bytes in) {
        int a = in.u8();
        if (a < 128) return (char) a;
        require(a >= 0xc2 && a <= 0xef, "Invalid SpriteFont character");
        int b = in.u8();
        require((b & 192) == 128, "Invalid SpriteFont character");
        if (a < 0xe0) return (char) ((a & 31) << 6 | (b & 63));
        int c = in.u8();
        int value = (a & 15) << 12 | (b & 63) << 6 | (c & 63);
        require((c & 192) == 128 && value >= 2048 && (value < 0xd800 || value > 0xdfff),
                "Invalid SpriteFont character");
        return (char) value;
    }

    SpriteFont(Bytes in, String[] readers) {
        require(Xap.reader(in, readers).equals(XNA + "Content.Texture2DReader"), "Missing SpriteFont atlas");
        atlas = new Xap.Texture(in);
        int n = list(in, readers, XNA + "Rectangle");
        glyphs = new Screen.Rect[n];
        for (int i = 0; i < n; i++) {
            glyphs[i] = rectangle(in);
            require(glyphs[i].inside(atlas), "Invalid SpriteFont glyph bounds");
        }
        require(list(in, readers, XNA + "Rectangle") == n, "Incorrect SpriteFont crop count");
        crops = new Screen.Rect[n];
        for (int i = 0; i < n; i++) {
            Screen.Rect r = crops[i] = rectangle(in);
            require(Math.abs((long) r.x) <= 4096 && Math.abs((long) r.y) <= 4096 &&
                    r.width >= 0 && r.width <= 4096 && r.height >= 0 && r.height <= 4096,
                    "Invalid SpriteFont crop");
        }
        require(list(in, readers, "System.Char") == n, "Incorrect SpriteFont character count");
        characters = new char[n];
        for (int i = 0; i < n; i++) {
            characters[i] = character(in);
            require(i == 0 || characters[i] > characters[i - 1], "Unsorted SpriteFont map");
        }
        line = in.i32();
        require(line > 0 && line <= 4096, "Invalid SpriteFont line spacing");
        spacing = metric(in);
        require(list(in, readers, XNA + "Vector3") == n, "Incorrect SpriteFont kerning count");
        left = new float[n];
        width = new float[n];
        right = new float[n];
        for (int i = 0; i < n; i++) {
            left[i] = metric(in);
            width[i] = metric(in);
            right[i] = metric(in);
            require(width[i] >= 0, "Invalid SpriteFont glyph width");
        }
        int hasDefault = in.u8();
        fallback = hasDefault == 0 ? -1 : Arrays.binarySearch(characters, character(in));
        require(hasDefault == 0 || hasDefault == 1 && fallback >= 0, "Invalid SpriteFont default character");
    }

    /** Use the same pen advances for measurement and drawing. */
    Touches.Point layout(String text, Screen screen, Touches.Point position, int color) {
        if (screen != null) screen.requireBatch();
        float x = 0, y = 0, widest = 0;
        int lastHeight = text.isEmpty() ? 0 : line;
        boolean first = true;
        for (int i = 0; i < text.length(); i++) {
            char letter = text.charAt(i);
            if (letter == '\r') continue;
            if (letter == '\n') {
                x = 0;
                y += line;
                lastHeight = line;
                first = true;
                continue;
            }
            int j = Arrays.binarySearch(characters, letter);
            if (j < 0) j = fallback;
            require(j >= 0, "Missing SpriteFont character");
            x += first ? Math.max(0, left[j]) : spacing + left[j];
            first = false;
            Screen.Rect crop = crops[j], src = glyphs[j];
            if (screen != null) {
                Screen.Rect dst = new Screen.Rect((int) (position.x + x + crop.x), (int) (position.y + y + crop.y),
                        src.width, src.height);
                screen.submit(atlas, src, dst, color, 0, 0);
            }
            x += width[j];
            widest = Math.max(widest, x + Math.max(0, right[j]));
            x += right[j];
            lastHeight = Math.max(lastHeight, crop.height);
        }
        return new Touches.Point(widest, y + lastHeight);
    }
}
