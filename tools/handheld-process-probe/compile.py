#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compile only the packet reader and its probe against generated JVM stand-ins."""
from pathlib import Path
import subprocess
import sys

here = Path(__file__).resolve().parent
root = here.parents[1]
out = Path(sys.argv[1]).resolve()
out.relative_to((root / "build").resolve())
reader = (Path(sys.argv[2]) if len(sys.argv) > 2 else
          root / "app/src/main/java/ru/playsoftware/j2meloader/handheld/NativeHandheldProcess.java")
sources = [reader, here / "ProcessProbe.java"]


def stub(name, body):
    package, _, cls = name.rpartition(".")
    path = out / "src" / (cls + ".java")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(f"package android.{package};\npublic class {cls} {{\n{body}\n}}\n")
    sources.append(path)


stub("os.Looper", "public static Looper getMainLooper() { return null; }")
stub("os.Handler", """
    public static final java.util.Queue<Runnable> queue = new java.util.ArrayDeque<>();
    public Handler(Looper looper) {}
    public boolean post(Runnable task) { return queue.add(task); }
""")
stub("util.Log", "public static int w(String tag, String text, Throwable t) { return 0; }")
stub("util.AtomicFile", """
    public AtomicFile(java.io.File file) { throw new AssertionError(); }
    public java.io.FileOutputStream startWrite() throws java.io.IOException { throw new AssertionError(); }
    public void finishWrite(java.io.FileOutputStream file) { throw new AssertionError(); }
    public void failWrite(java.io.FileOutputStream file) { throw new AssertionError(); }
""")
stub("media.AudioAttributes", """
    public static final int USAGE_GAME = 14, CONTENT_TYPE_MUSIC = 2;
    public static class Builder {
        public Builder setUsage(int n) { return this; }
        public Builder setContentType(int n) { return this; }
        public AudioAttributes build() { return new AudioAttributes(); }
    }
""")
stub("media.AudioFormat", """
    public static final int CHANNEL_OUT_STEREO = 12, ENCODING_PCM_16BIT = 2;
    public static class Builder {
        public Builder setSampleRate(int n) { return this; }
        public Builder setChannelMask(int n) { return this; }
        public Builder setEncoding(int n) { return this; }
        public AudioFormat build() { return new AudioFormat(); }
    }
""")
stub("media.AudioTrack", """
    public interface Sink { int write(byte[] data, int offset, int size, int mode); }
    public static Sink sink;
    public static int releases, flushes;
    public static final int MODE_STREAM = 1, PLAYSTATE_PLAYING = 3, WRITE_BLOCKING = 0, WRITE_NON_BLOCKING = 1;
    public static class Builder {
        public Builder setAudioAttributes(AudioAttributes a) { return this; }
        public Builder setAudioFormat(AudioFormat f) { return this; }
        public Builder setBufferSizeInBytes(int n) { return this; }
        public Builder setTransferMode(int n) { return this; }
        public AudioTrack build() { return new AudioTrack(); }
    }
    public static int getMinBufferSize(int rate, int channels, int encoding) { return 1024; }
    private int state;
    public int getPlayState() { return state; }
    public void play() { state = PLAYSTATE_PLAYING; }
    public void pause() { state = 0; }
    public void flush() { flushes++; }
    public void release() { releases++; }
    public int setVolume(float v) { return 0; }
    public int write(byte[] data, int offset, int size, int mode) {
        if (state != PLAYSTATE_PLAYING) throw new AssertionError("write while stopped");
        return sink.write(data, offset, size, mode);
    }
""")

subprocess.run(["javac", "-J-XX:+UseSerialGC", "-proc:none", "--release", "11",
                "-encoding", "UTF-8", "-d", out / "classes", *sources], check=True)
