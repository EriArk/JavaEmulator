package io.github.eriark.abyssme.zune;

public final class ZuneTouchesTest {
    private static final int[] frame = new int[13];
    private static void expect(ZuneTouches input, int phase, int x, int y) {
        input.snapshot(frame);
        if (frame[1] != phase || frame[2] != x || frame[3] != y) throw new AssertionError();
    }
    public static void main(String[] args) {
        ZuneTouches input = new ZuneTouches();
        input.down(7, 20, 30);
        input.up(7, 21, 31);
        input.down(7, 40, 50);
        input.down(9, 90, 80);
        input.move(7, 43, 54);
        input.move(7, 47, 58);
        expect(input, 2, 20, 30);
        int first = frame[11];
        expect(input, 1, 21, 31);
        if (frame[11] != first) throw new AssertionError();
        expect(input, 2, 40, 50);
        if (frame[11] == first || frame[4] != 2 || frame[12] == frame[11]) throw new AssertionError();
        expect(input, 3, 47, 58);
        input.cancel();
        expect(input, 1, 47, 58);
        expect(input, 0, 0, 0);
        if (frame[4] != 1) throw new AssertionError();
        for (int tap = 0; tap < 200; tap++) { input.down(7, tap, tap); input.up(7, tap, tap); }
        int presses = 0, releases = 0;
        for (int tick = 0; tick < 256; tick++) {
            input.snapshot(frame);
            if (frame[1] == 2) presses++;
            if (frame[1] == 1) releases++;
        }
        if (presses == 0 || presses != releases || frame[1] != 0) throw new AssertionError();
    }
}
