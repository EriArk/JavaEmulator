/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Log;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Each machine has its own native process. Its guest RAM and hardware globals die with it. */
public class NativeHandheldProcess implements AutoCloseable {
    public interface Listener {
        void ready(int width, int height);
        void legacy();
        void saved(String error);
        void failed(String error);
        default void notice(String message) {}
        default void finished() {}
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService commands = Executors.newSingleThreadExecutor();
    private final Listener listener;
    private final AtomicFile checkpoint;
    private final boolean realtimeAudio;
    private volatile boolean closed;
    private boolean pauseRequested;
    private int pendingPauses;
    private volatile Process process;
    private int[] latest;
    private boolean dirty;

    public NativeHandheldProcess(File state, Listener listener) {
        realtimeAudio = false;
        checkpoint = new AtomicFile(state);
        this.listener = listener;
    }

    public NativeHandheldProcess(Listener listener) { this(listener, false); }

    /** Wall-clock mixers already pace their own PCM and must keep the frame pipe draining. */
    public NativeHandheldProcess(Listener listener, boolean realtimeAudio) {
        this.realtimeAudio = realtimeAudio;
        this.checkpoint = null;
        this.listener = listener;
    }

    public void start(List<String> args, File cache, ZipFile archive, List<ZipEntry> entries) {
        start(args, cache, archive, entries, null);
    }

    public void start(List<String> args, File cache, ZipFile archive, List<ZipEntry> entries, File workingDir) {
        new Thread(() -> {
            File temp = null;
            try {
                if (archive != null) {
                    temp = Files.createTempDirectory(cache.toPath(), "palm-dbs-").toFile();
                    for (ZipEntry e : entries) {
                        if (closed) return;
                        File file = new File(temp, Integer.toString(args.size()));
                        try (InputStream in = archive.getInputStream(e)) { Files.copy(in, file.toPath()); }
                        args.add(file.getPath());
                    }
                }
                synchronized (this) {
                    if (closed) return;
                    process = new ProcessBuilder(args).directory(workingDir).redirectError(new File("/dev/null")).start();
                }
                try (DataInputStream input = new DataInputStream(new BufferedInputStream(process.getInputStream(), 65536))) {
                    receive(input);
                }
            } catch (Exception e) {
                post(() -> listener.failed(e.toString()));
            } finally {
                Process child;
                synchronized (this) {
                    child = process;
                    process = null;
                    commands.shutdownNow();
                }
                if (child != null) child.destroy();
                if (temp != null) {
                    File[] files = temp.listFiles();
                    if (files != null) for (File file : files) file.delete();
                    temp.delete();
                }
            }
        }, "Palm device").start();
    }

    private void post(Runnable task) { main.post(() -> { if (!closed) task.run(); }); }

    private void receive(DataInputStream in) throws IOException {
        byte[] frame = null, pcm = new byte[7350 * 4];
        IntBuffer words = null;
        try (Playback audio = new Playback()) {
            while (!closed) {
                int type = in.read();
                if (type == -1) throw new EOFException("Native machine stopped");
                int size = Integer.reverseBytes(in.readInt());
                if (size < 0) throw new IOException("Invalid native packet length");
                switch (type) {
                    case 'X':
                        if (size != 0 || checkpoint != null) throw new IOException("Unexpected machine exit");
                        post(listener::finished);
                        return;
                    case 'W':
                        post(listener::legacy);
                        return;
                    case 'R':
                        if (size != 8) throw new IOException("Invalid native screen");
                        int width = Integer.reverseBytes(in.readInt()), height = Integer.reverseBytes(in.readInt());
                        if (width <= 0 || height <= 0 || width > 1024 || height > 1024) throw new IOException("Invalid Palm dimensions");
                        frame = new byte[width * height * 4];
                        words = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
                        synchronized (this) {
                            latest = new int[width * height];
                            dirty = false;
                        }
                        post(() -> listener.ready(width, height));
                        break;
                    case 'F':
                        if (frame == null || size != frame.length) throw new IOException("Invalid Palm frame");
                        in.readFully(frame);
                        synchronized (this) { words.position(0); words.get(latest); dirty = true; }
                        break;
                    case 'A':
                        if (size > pcm.length || (size & 3) != 0) throw new IOException("Invalid PCM block");
                        in.readFully(pcm, 0, size);
                        if (size > 0) audio.play(pcm, size);
                        break;
                    case 'P':
                        if (size != 0) throw new IOException("Invalid pause acknowledgement");
                        audio.pause();
                        synchronized (this) {
                            if (pendingPauses > 0) pendingPauses--;
                        }
                        break;
                    case 'N': {
                        byte[] message = new byte[size];
                        in.readFully(message);
                        post(() -> listener.notice(new String(message, java.nio.charset.StandardCharsets.UTF_8)));
                        break;
                    }
                    case 'S':
                        if (checkpoint == null) throw new IOException("Unexpected machine checkpoint");
                        String error = writeCheckpoint(in, size);
                        post(() -> listener.saved(error));
                        break;
                    case 's':
                    case 'E':
                        byte[] message = new byte[size];
                        in.readFully(message);
                        String reason = new String(message, java.nio.charset.StandardCharsets.UTF_8);
                        if (type == 's') post(() -> listener.saved(reason.isEmpty() ? null : reason));
                        else { post(() -> listener.failed(reason)); return; }
                        break;
                    default: throw new IOException("Unknown native packet " + type);
                }
            }
        }
    }

    // Resume can arrive while old PCM and one or more pause replies are still in the pipe.
    private synchronized boolean canPlayAudio() {
        return !closed && !pauseRequested && pendingPauses == 0;
    }

    /** An unavailable output device must not interrupt video, save or exit packets. */
    private final class Playback implements AutoCloseable {
        private final PendingAudio pending = realtimeAudio ? new PendingAudio() : null;
        private AudioTrack track;
        private boolean unavailable;

        void play(byte[] pcm, int size) {
            if (unavailable || !canPlayAudio()) return;
            try {
                if (track == null) {
                    track = audioTrack();
                    track.setVolume(0.25f);
                }
                if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) track.play();
                for (int offset = 0; offset < size && canPlayAudio();) {
                    int written = pending == null ? track.write(pcm, offset, size - offset, AudioTrack.WRITE_BLOCKING)
                            : pending.write(track, pcm, size);
                    if (written < 0) throw new IllegalStateException("AudioTrack error " + written);
                    // Realtime playback already queues the tail. Never spin on a stalled output.
                    if (pending != null || written == 0) break;
                    offset += written;
                }
            } catch (RuntimeException e) { disable(e); }
        }

        void pause() {
            if (pending != null) pending.clear();
            if (track == null) return;
            try { track.pause(); track.flush(); }
            catch (RuntimeException e) { disable(e); }
        }

        private void disable(RuntimeException error) {
            unavailable = true;
            close();
            Log.w("NativeHandheldProcess", "PCM playback unavailable", error);
        }

        @Override public void close() {
            if (track == null) return;
            try { track.release(); }
            catch (RuntimeException e) { Log.w("NativeHandheldProcess", "PCM release failed", e); }
            track = null;
        }
    }

    private static final class PendingAudio {
        // Less than 190 ms of stereo PCM. Keep recent audio if Android stalls for longer.
        private final byte[] data = new byte[32768];
        private int size;

        void clear() { size = 0; }

        int write(AudioTrack track, byte[] pcm, int count) {
            int keep = Math.min(size, data.length - count);
            if (keep != size) System.arraycopy(data, size - keep, data, 0, keep);
            System.arraycopy(pcm, 0, data, keep, count);
            size = keep + count;
            int written = track.write(data, 0, size, AudioTrack.WRITE_NON_BLOCKING);
            if (written > 0) {
                size -= written;
                System.arraycopy(data, written, data, 0, size);
            }
            return written;
        }
    }

    private static AudioTrack audioTrack() {
        int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(16384, min)).setTransferMode(AudioTrack.MODE_STREAM).build();
    }

    private String writeCheckpoint(DataInputStream in, int size) throws IOException {
        byte[] buf = new byte[65536];
        FileOutputStream file = null;
        String error = null;
        try {
            for (int remaining = size; remaining > 0;) {
                int count = Math.min(buf.length, remaining);
                in.readFully(buf, 0, count);
                remaining -= count;
                if (error == null) try {
                    if (file == null) file = checkpoint.startWrite();
                    file.write(buf, 0, count);
                } catch (IOException e) { error = e.toString(); }
            }
            if (file == null && error == null) return "Empty Palm checkpoint";
            if (error == null) {
                file.getFD().sync();
                checkpoint.finishWrite(file);
                file = null;
            }
            return error;
        } catch (SyncFailedException e) {
            return e.toString();
        } finally {
            if (file != null) checkpoint.failWrite(file);
        }
    }

    public synchronized boolean frame(int[] target) {
        if (closed || !dirty || target.length != latest.length) return false;
        System.arraycopy(latest, 0, target, 0, latest.length);
        dirty = false;
        return true;
    }

    // Commands are small atomic writes. File I/O and serialization never block the UI thread.
    public synchronized void command(char type, int a, int b) {
        Process child = process;
        if (closed || child == null) return;
        if (type == 'P') {
            // Some runners acknowledge every pause packet, others only a transition.
            // Send one request per transition so a duplicate cannot consume the next reply.
            if (a != 0 && pauseRequested) return;
            if (a != 0) pendingPauses++;
            pauseRequested = a != 0;
        }
        byte[] packet = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(type).putInt(a).putInt(b).array();
        commands.execute(() -> {
            if (closed) return;
            try {
                OutputStream out = child.getOutputStream();
                out.write(packet);
                out.flush();
            } catch (IOException e) { /* The reader reports a stopped machine. */ }
        });
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        dirty = false;
        commands.shutdownNow();
        if (process != null) process.destroy();
    }
}
