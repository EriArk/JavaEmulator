// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.io.File;
import java.io.IOException;

/** Check the generated Pan guest at the PlayerSession output, without a sound device. */
public final class AudioProbe implements PlayerSession.Output {
    private static final short[] SOURCE = {12000, -12000, 32767, -32768, 0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 0};
    // Expected rate followed by one or two channel gains in quarters.
    private static final int[][] EXPECTED = {
        {16000, 4, 0}, {16000, 0, 4}, {32000, 2, 1}, {8000, 1, 2},
        {16000, 0, 0}, {16000, 2}, {16000, 4}
    };
    private int attempts, posts, releases;
    private boolean decline;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void reject(Xap.Sound original, float volume, float pitch, float pan) {
        try {
            original.adjusted(volume, pitch, pan);
            throw new AssertionError("Accepted invalid controls " + volume + "/" + pitch + "/" + pan);
        } catch (IllegalArgumentException expected) {
            // Invalid controls must still fail before playback.
        }
    }

    @Override public PlayerSession.Voice start(Xap.Sound effect) {
        int[] expected = EXPECTED[attempts++];
        int channels = expected.length - 1;
        check(effect.rate == expected[0], "rate at start " + attempts);
        check(effect.channels == channels, "channel count at start " + attempts);
        check(effect.samples.length == SOURCE.length * channels, "sample count at start " + attempts);
        for (int i = 0; i < effect.samples.length; i++) {
            int gain = expected[1 + i % channels];
            int sample = Math.floorDiv(SOURCE[i / channels] * gain + 2, 4);
            check(effect.samples[i] == sample, "start " + attempts + " sample " + i +
                    " expected " + sample + " got " + effect.samples[i]);
        }
        if (attempts == EXPECTED.length) {
            reject(effect, 1, 0, -1.01f);
            reject(effect, 1, 0, 1.01f);
            reject(effect, 1, 0, Float.NaN);
            reject(effect, -0.1f, 0, 0);
            reject(effect, 1, Float.POSITIVE_INFINITY, 0);
        }
        if (decline) return null;
        return new PlayerSession.Voice() {
            @Override public boolean finished() { return false; }
            @Override public void release() { releases++; }
        };
    }

    @Override public boolean present(Screen screen) {
        posts++;
        return true;
    }

    private void run(File file) throws IOException {
        try (PlayerSession session = new PlayerSession(file, this)) {
            session.resume(0);
            try {
                session.advance(0);
            } finally {
                System.out.println("First update starts=" + attempts + " posts=" + posts);
            }
            check(attempts == 7 && posts == 1, "first batch");
            session.pause();
            session.advance(100000000L);
            check(releases == 7 && attempts == 7 && posts == 1, "paused output");
            attempts = 0;
            decline = true;
            session.resume(200000000L);
            session.advance(200000000L);
            check(attempts == 1 && posts == 2, "guest should stop the batch on false");
            attempts = 0;
            decline = false;
            session.advance(234000000L);
            check(attempts == 7 && posts == 3, "retry after refusal");
        }
        check(releases == 14, "release on close");
        System.out.println("Pan, gain, pitch, mono replay, refusal and recovery passed, 14 releases");
    }

    public static void main(String[] args) throws IOException {
        new AudioProbe().run(new File(args[0]));
    }
}
