// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Focused XNA input, graphics and content checks independent of any third-party package. */
public final class RuntimeProbe {
    private static final int RED = 0xffff0000, GREEN = 0xff00ff00, BLUE = 0xff0000ff;
    private static final Touches.Point ZERO = new Touches.Point(0, 0);

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void reject(String reason, Runnable action) {
        try {
            action.run();
            throw new AssertionError("Missing rejection for " + reason);
        } catch (IllegalArgumentException e) {
            if (!e.getMessage().contains(reason)) throw e;
        }
    }

    private static void gestures() {
        Touches t = new Touches();
        t.enable(Touches.DOUBLE_TAP | Touches.HOLD);
        t.event(1, 0, Touches.PRESSED, 10, 15);
        t.snapshot(0);
        t.snapshot(9999999);
        check(!t.available(), "short hold");
        t.snapshot(10000000);
        Touches.Gesture hold = t.read();
        check(hold.type == Touches.HOLD && hold.position.y == 15 && hold.timestamp == 10000000, "one hold");
        t.snapshot(20000000);
        t.event(1, 0, Touches.RELEASED, 10, 15);
        t.snapshot(20000001);
        check(!t.available(), "repeated hold");
        t.clear();
        t.event(1, 0, Touches.PRESSED, 10, 15);
        t.snapshot(0);
        t.event(1, 0, Touches.MOVED, 50, 15);
        t.snapshot(1);
        t.event(1, 0, Touches.MOVED, 10, 15);
        t.snapshot(10000000);
        check(!t.available(), "drag became hold");
        t.clear();
        t.event(1, 0, Touches.PRESSED, 4, 5);
        t.event(1, 1, Touches.PRESSED, 4, 5);
        t.snapshot(0);
        t.snapshot(10000000);
        check(!t.available(), "two fingers became hold");
        for (int i = 0; i < 4; i++) {
            t.clear();
            t.event(1, 0, Touches.PRESSED, 10, 15);
            t.snapshot(0);
            if (i == 3) t.cancel(1);
            else t.event(1, 0, Touches.RELEASED, 10, 15);
            t.snapshot(1);
            t.event(1, 0, Touches.PRESSED, i == 1 ? 46 : 45, 15);
            t.snapshot(i == 2 ? 3000002 : 3000001);
            check(t.available() == (i == 0), "double tap " + i);
            if (i == 0) check(t.read().type == Touches.DOUBLE_TAP, "second press");
        }
        t.clear();
        t.enable(Touches.TAP);
        for (int i = 0; i < 40; i++) {
            t.event(1, 0, Touches.PRESSED, i, 0);
            t.event(1, 0, Touches.RELEASED, i, 0);
            t.snapshot(i * 2);
            t.snapshot(i * 2 + 1);
        }
        for (int i = 8; i < 40; i++) check(t.read().position.x == i, "gesture queue");
        reject("No pending", t::read);
        reject("Unsupported XNA gestures", () -> t.enable(2));
        Touches.Enumerator cursor = new Touches.Enumerator(new Touches.Contact[0]);
        reject("no current", cursor::current);
    }

    private static void contactOrder() {
        Touches t = new Touches();
        // Reuse the same pointer before the next Update. The ninth contact exceeds the limit.
        for (int i = 0; i < 9; i++) {
            t.event(1, 0, Touches.PRESSED, i, 0);
            t.event(1, 0, Touches.RELEASED, i, 1);
        }
        int previous = 0;
        for (int i = 0; i <= 8; i++) {
            Touches.Contact[] points = t.snapshot();
            check(points.length == (i == 0 || i == 8 ? 1 : 2), "tap count " + i);
            if (i > 0) check(points[0].state == Touches.RELEASED && points[0].id == previous &&
                    points[0].position.y == 1, "release " + i);
            if (i < 8) {
                Touches.Contact press = points[points.length - 1];
                check(press.state == Touches.PRESSED && press.id != previous &&
                        press.position.x == i && press.position.y == 0, "press " + i);
                previous = press.id;
            }
        }
        check(t.snapshot().length == 0, "queue drained");
        t.enable(Touches.DOUBLE_TAP);
        t.event(1, 0, Touches.PRESSED, 10, 15);
        t.snapshot(0);
        t.event(1, 1, Touches.PRESSED, 12, 15);
        t.event(1, 0, Touches.RELEASED, 13, 15);
        Touches.Contact[] both = t.snapshot(1);
        check(both.length == 2 && both[0].state == Touches.MOVED && both[0].position.x == 10 &&
                both[1].state == Touches.PRESSED && !t.available(), "overlap became a double tap");
        t.event(1, 0, Touches.PRESSED, 21, 15);
        t.event(2, 0, Touches.PRESSED, 42, 15);
        t.cancel(1);
        Touches.Contact[] rest = t.snapshot(2);
        check(rest.length == 3 && rest[0].state == Touches.RELEASED && rest[1].state == Touches.RELEASED &&
                rest[2].state == Touches.PRESSED && rest[2].position.x == 42 && !t.available(), "device cancel");
        t.event(2, 0, Touches.RELEASED, 42, 15);
        t.event(2, 0, Touches.PRESSED, 42, 15);
        t.clear();
        check(t.snapshot(3).length == 0 && !t.available(), "clear queued touches");
    }

    private static ByteBuffer buffer() { return ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN); }

    private static void atlas(ByteBuffer b) {
        b.putInt(0).putInt(3).putInt(1).putInt(2).putInt(12);
        b.putInt(0xff0000ff).putInt(0xff00ff00).putInt(0xffff0000);
        b.putInt(4).putInt(-1);
    }

    private static Screen screen() {
        Screen screen = new Screen();
        screen.width = screen.height = 16;
        screen.allocate();
        screen.start();
        return screen;
    }

    private static void sprites() {
        Screen s = screen();
        ByteBuffer b = buffer();
        atlas(b);
        Xap.Texture texture = new Xap.Texture(new Bytes(b.array()));
        Screen.Rect red = new Screen.Rect(0, 0, 1, 1), green = new Screen.Rect(1, 0, 1, 1);
        for (int sort : new int[]{0, 1, 3, 4}) {
            s.clear(0);
            s.begin(sort);
            s.draw(texture, ZERO, green, -1, 0, ZERO, 1, 0, 1);
            s.draw(texture, ZERO, red, -1, 0, ZERO, 1, 0, 0);
            check(s.pixels[0] == (sort == 1 ? RED : 0xff000000), "batch timing");
            s.end();
            check(s.pixels[0] == (sort == 4 ? GREEN : RED), "depth order");
        }
        s.begin(0);
        s.draw(texture, new Touches.Point(1, 0), new Screen.Rect(1, 0, 2, 1), -1, 0,
                new Touches.Point(1, 0), 2, 1, 0);
        s.end();
        check(s.pixels[0] == BLUE && s.pixels[1] == GREEN && s.pixels[18] == GREEN, "clip, scale and flip");
        s.clear(0);
        s.begin(0);
        s.draw(texture, new Screen.Rect(0, 0, 2, 1), -1);
        s.draw(texture, new Touches.Point(-.75f, 1.75f), -1);
        s.draw(texture, new Touches.Point(.5f, 4), null, -1, 0,
                new Touches.Point(.75f, 0), 1.5f, 1, 0);
        s.draw(texture, new Screen.Rect(2 - Integer.MAX_VALUE, 6, Integer.MAX_VALUE, 1), -1);
        s.end();
        check(s.pixels[0] == RED && s.pixels[1] == BLUE, "three texels down to two pixel centers");
        check(s.pixels[16] == 0xff000000 && s.pixels[32] == GREEN && s.pixels[33] == BLUE &&
                s.pixels[34] == 0xff000000, "fractional position clipped at left");
        check(s.pixels[64] == BLUE && s.pixels[65] == GREEN && s.pixels[66] == RED &&
                s.pixels[67] == RED && s.pixels[68] == 0xff000000 && s.pixels[80] == 0xff000000,
                "fractional origin, flip and exclusive bottom edge");
        check(s.pixels[96] == BLUE && s.pixels[97] == BLUE && s.pixels[98] == 0xff000000,
                "large clipped destination");
        reject("sort mode", () -> s.begin(2));
        s.begin(0);
        reject("sprite source", () -> s.draw(texture, ZERO, new Screen.Rect(2, 0, 2, 1), -1, 0, ZERO, 1, 0, 0));
        reject("transform", () -> s.draw(texture, ZERO, red, -1, 1, ZERO, 1, 0, 0));
        reject("transform", () -> s.draw(texture, ZERO, red, -1, 0, ZERO, Float.NaN, 0, 0));
        s.end();
        s.start();
        s.begin(0);
        for (int i = 0; i < 4096; i++) s.draw(texture, ZERO, -1);
        reject("sprite limit", () -> s.draw(texture, ZERO, -1));
        s.end();
        s.finish();
    }

    private static void name(ByteBuffer b, String type) {
        byte[] encoded = (Assembly.XNA + "Content." + type).getBytes(StandardCharsets.UTF_8);
        b.put((byte) encoded.length).put(encoded).putInt(0);
    }

    private static void font() {
        ByteBuffer b = buffer();
        b.put(new byte[]{'X','N','B','m',5,0}).putInt(0).put((byte) 5);
        name(b, "SpriteFontReader");
        name(b, "Texture2DReader");
        name(b, "ListReader`1[[Microsoft.Xna.Framework.Rectangle, Microsoft.Xna.Framework]]");
        name(b, "ListReader`1[[System.Char, mscorlib]]");
        name(b, "ListReader`1[[Microsoft.Xna.Framework.Vector3, Microsoft.Xna.Framework]]");
        b.put(new byte[]{0, 1, 2});
        atlas(b);
        int bounds = b.position();
        b.put((byte) 3).putInt(2);
        for (int x = 0; x < 2; x++) b.putInt(x).putInt(0).putInt(1).putInt(1);
        int crops = b.position();
        b.put((byte) 3).putInt(2);
        for (int x = 0; x < 2; x++) b.putInt(1).putInt(2).putInt(1).putInt(7);
        int map = b.position();
        b.put((byte) 4).putInt(2).put("AΩ".getBytes(StandardCharsets.UTF_8));
        b.putInt(6).putFloat(1).put((byte) 5).putInt(2);
        int kerning = b.position();
        b.putFloat(-1).putFloat(3).putFloat(1);
        b.putFloat(1).putFloat(2).putFloat(-1);
        b.put((byte) 1).put((byte) 'A');
        b.putInt(6, b.position());
        byte[] data = Arrays.copyOf(b.array(), b.position());
        SpriteFont font = (SpriteFont) Xap.decode(new Bytes(data));
        Screen screen = screen();
        screen.begin(0);
        Touches.Point size = font.layout("AΩ\r\n?", screen, ZERO, -1);
        screen.end();
        check(size.x == 8 && size.y == 13, "line and glyph metrics");
        check(screen.pixels[33] == RED && screen.pixels[39] == GREEN && screen.pixels[129] == RED,
                "crop, character map and fallback");
        check(font.layout("", null, null, 0).y == 0, "empty text");
        malformed(data, bounds, 4, "list type");
        malformed(data, bounds + 5, 4, "glyph bounds");
        malformed(data, crops + 1, 1, "crop count");
        malformed(data, map + 6, 0xff, "character");
        malformed(data, kerning + 3, 0x7f, "metric");
        malformed(data, data.length - 1, 'B', "default character");
        malformed(data, 6, 0, "uncompressed");
        byte[] noDefault = Arrays.copyOf(data, data.length - 1);
        noDefault[noDefault.length - 1] = 0;
        ByteBuffer.wrap(noDefault).order(ByteOrder.LITTLE_ENDIAN).putInt(6, noDefault.length);
        SpriteFont strict = (SpriteFont) Xap.decode(new Bytes(noDefault));
        reject("Missing SpriteFont character", () -> strict.layout("?", null, null, 0));
    }

    private static void malformed(byte[] source, int offset, int value, String reason) {
        byte[] copy = source.clone();
        copy[offset] = (byte) value;
        reject(reason, () -> Xap.decode(new Bytes(copy)));
    }

    private static void random() {
        // Seeded System.Random vectors from a separate .NET 8.0.12 console diagnostic.
        int[][] vectors = {
            {0, 1559595546, 81, -9, 1198642030, 1945678308},
            {1, 534011718, 11, -11, -1657007236, 760389092},
            {-37, 120215909, 67, -10, -978285368, 1039650256},
            {Integer.MIN_VALUE, 1559595546, 81, -9, 1198642030, 1945678308},
            {1818123456, 991440464, 88, -9, -371384048, 879328220},
        };
        for (int[] v : vectors) {
            LegacyRandom r = new LegacyRandom(v[0]);
            check(r.next() == v[1] && r.next(0, 100) == v[2] && r.next(-13, -7) == v[3] &&
                    r.next(Integer.MIN_VALUE, Integer.MAX_VALUE) == v[4] && r.next(2, 2) == 2 &&
                    r.next() == v[5], "System.Random seed " + v[0]);
            reject("range", () -> r.next(1, 0));
        }
    }

    public static void main(String[] args) {
        gestures();
        contactOrder();
        sprites();
        font();
        random();
        System.out.println("Gestures, sprite ordering and bounds, font metrics, invalid XNB and seeded Random passed");
    }
}
