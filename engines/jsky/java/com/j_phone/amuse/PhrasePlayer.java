/* SPDX-License-Identifier: GPL-3.0-only */
package com.j_phone.amuse;

public final class PhrasePlayer {
    private static final PhrasePlayer INSTANCE = new PhrasePlayer();
    private final PhraseTrack[] tracks = new PhraseTrack[4];

    private PhrasePlayer() {}

    public static PhrasePlayer getPlayer() { return INSTANCE; }

    public synchronized PhraseTrack getTrack() {
        for (int i = 0; i < tracks.length; i++) {
            if (tracks[i] == null) return getTrack(i);
        }
        throw new IllegalStateException("All phrase tracks are in use");
    }

    public synchronized PhraseTrack getTrack(int index) {
        if (tracks[index] == null) tracks[index] = new PhraseTrack();
        return tracks[index];
    }

    public int getTrackCount() { return tracks.length; }

    public synchronized void pause() {
        for (PhraseTrack track : tracks) if (track != null) track.pause();
    }

    public synchronized void resume() {
        for (PhraseTrack track : tracks) if (track != null) track.resume();
    }

    public synchronized void kill() {
        for (int i = 0; i < tracks.length; i++) {
            if (tracks[i] != null) tracks[i].setPhrase(null);
            tracks[i] = null;
        }
    }
}
