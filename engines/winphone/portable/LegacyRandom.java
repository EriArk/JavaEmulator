// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

/** Subtractive System.Random sequence used by the .NET Framework integer overloads. */
final class LegacyRandom {
    private static final int MAX = Integer.MAX_VALUE;
    private final int[] state = new int[55];
    private int cursor;

    LegacyRandom(int seed) {
        int previous = 161803398 - (seed == Integer.MIN_VALUE ? MAX : Math.abs(seed));
        state[54] = previous;
        int value = 1;
        for (int i = 1; i < 55; i++) {
            state[i * 21 % 55 - 1] = value;
            int next = difference(previous, value);
            previous = value;
            value = next;
        }
        for (int i = 0; i < 220; i++) {
            int j = i % 55;
            state[j] = difference(state[j], state[(j + 31) % 55]);
        }
    }

    private static int difference(int a, int b) {
        int value = a - b;
        return value < 0 ? value + MAX : value;
    }

    int next() {
        int sample = difference(state[cursor], state[(cursor + 21) % 55]);
        if (sample == MAX) sample--;
        state[cursor] = sample;
        cursor = (cursor + 1) % 55;
        return sample;
    }

    int next(int min, int max) {
        require(min <= max, "Invalid Random.Next range");
        long size = (long) max - min;
        double fraction = next();
        if (size > MAX) {
            if ((next() & 1) == 0) fraction = -fraction;
            fraction = (fraction + MAX - 1) / (2.0 * MAX - 1);
        } else fraction *= 1.0 / MAX;
        return (int) (min + (long) (fraction * size));
    }
}
