// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;

/** Timing and output for a single portable game. All times here are monotonic nanoseconds. */
final class PlayerSession implements Xna.Host, Closeable {
    interface Output {
        default boolean isPlaying() { return true; }
        boolean present(Screen screen);
        Voice start(Xap.Sound effect);
    }

    interface Voice {
        boolean finished();
        void release();
    }

    private static final int MAX_STEPS = 4;
    private final Voice[] voices = new Voice[16];
    private final Output output;
    final Xna game;
    private long next, interval;
    private boolean running, lastStep, closed;

    PlayerSession(File file, Output output) throws IOException {
        this.output = output;
        game = new Xna(file, this);
    }

    synchronized void resume(long now) {
        if (running || closed) return;
        game.resume();
        next = now;
        running = true;
    }

    synchronized void advance(long now) throws IOException {
        long late = now - next;
        if (!running || game.exited || late < 0) return;
        releaseVoices(false);
        // The interpreter couples Update and Draw. Keep both for each step, but post only
        // the most recent buffer. Discard excess backlog without drifting off the tick grid.
        interval = game.interval;
        long period = interval * 100L;
        int steps = 1 + (int) Math.min(MAX_STEPS - 1, late / period);
        next = now - late % period + period;
        // The UI can request a pause while waiting for this lock. Finish the
        // current Update and Draw together, then skip any remaining steps.
        for (int i = 1; i <= steps && output.isPlaying(); i++) {
            lastStep = i == steps;
            game.frame();
            if (game.exited) break;
            if (game.interval != interval) {
                next = now + game.interval * 100L;
                break;
            }
        }
    }

    synchronized long delayMillis(long now) {
        long remaining = next - now;
        return remaining <= 0 ? 0 : (remaining + 999999) / 1000000;
    }

    @Override public boolean present(Screen screen) {
        // An interval change ends the batch even when more old ticks were due.
        return (lastStep || game.interval != interval) && output.present(screen);
    }

    @Override public boolean play(Xap.Sound effect) {
        // Each successful Play owns its track until completion or suspension.
        for (int i = 0; i < voices.length; i++) {
            if (voices[i] == null) {
                voices[i] = output.start(effect);
                return voices[i] != null;
            }
        }
        return false;
    }

    private void releaseVoices(boolean all) {
        for (int i = 0; i < voices.length; i++) {
            Voice voice = voices[i];
            if (voice != null && (all || voice.finished())) {
                voices[i] = null;
                voice.release();
            }
        }
    }

    synchronized void pause() throws IOException {
        running = false;
        releaseVoices(true);
        game.pause();
    }

    @Override public synchronized void close() throws IOException {
        running = false;
        closed = true;
        releaseVoices(true);
        game.close();
    }
}
