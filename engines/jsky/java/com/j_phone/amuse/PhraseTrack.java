/* SPDX-License-Identifier: GPL-3.0-only */
package com.j_phone.amuse;

import com.jblend.media.smaf.SmafPlayer;

public final class PhraseTrack {
    private final SmafPlayer audio = new SmafPlayer();

    PhraseTrack() {}

    public void setPhrase(Phrase phrase) {
        audio.setData(phrase == null ? null : phrase.score);
    }

    public void play() { play(1); }

    public void play(int count) {
        if (count < 0) throw new IllegalArgumentException("Negative phrase repeat count");
        audio.play(count == 0 ? -1 : count);
    }

    public void setVolume(int percent) {
        audio.setVolume((Math.max(0, Math.min(100, percent)) * 127 + 50) / 100);
    }

    public void stop() { audio.stop(); }
    public void pause() { audio.pause(); }
    public void resume() { audio.resume(); }
    public boolean isPlaying() { return audio.getState() == SmafPlayer.PLAYING; }
}
