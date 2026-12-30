// SPDX-License-Identifier: GPL-3.0-only
package android.media;

/** Hold a static PCM write open while the UI requests suspension. */
public final class AudioTrack {
    public static final int MODE_STATIC = 0, PLAYSTATE_STOPPED = 1;
    public static int live, writes, plays, releases;
    public static Runnable onWrite;
    private boolean released;

    public static final class Builder {
        public Builder setAudioAttributes(AudioAttributes attributes) { return this; }
        public Builder setAudioFormat(AudioFormat format) { return this; }
        public Builder setBufferSizeInBytes(int bytes) { return this; }
        public Builder setTransferMode(int mode) { return this; }

        public AudioTrack build() {
            live++;
            return new AudioTrack();
        }
    }

    public int write(short[] samples, int offset, int count) {
        writes++;
        if (onWrite != null) onWrite.run();
        return count;
    }

    public void play() {
        if (released) throw new AssertionError("play after release");
        plays++;
    }

    public void release() {
        if (released) throw new AssertionError("double release");
        released = true;
        releases++;
        live--;
    }

    public int getPlayState() { return 3; }
    public int getPlaybackHeadPosition() { return 0; }
}
