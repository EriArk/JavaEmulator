// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.*;

/** Package-local substitute for java.lang.ProcessBuilder in this test compilation only. */
final class ProcessBuilder {
    static final BlockingQueue<Child> starts = new LinkedBlockingQueue<>();

    ProcessBuilder(List<String> args) {}
    ProcessBuilder directory(File file) { return this; }
    ProcessBuilder redirectError(File file) { return this; }
    Child start() throws IOException {
        Child child = new Child();
        starts.add(child);
        return child;
    }

    static final class Child extends Process {
        final Thread reader = Thread.currentThread();
        final BlockingQueue<Integer> saveModes = new LinkedBlockingQueue<>();
        final BlockingQueue<Integer> commands = new LinkedBlockingQueue<>();
        private final PipedInputStream input = new PipedInputStream(1 << 20);
        private final DataOutputStream wire = new DataOutputStream(new PipedOutputStream(input));
        private final OutputStream sink = new OutputStream() {
            @Override public void write(int b) { throw new AssertionError(); }
            @Override public void write(byte[] bytes,int pos,int count) {
                if (count != 12) throw new AssertionError();
                if (bytes[pos] == 'S') saveModes.add(ByteBuffer.wrap(bytes, pos+4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());
                commands.add((int)bytes[pos]);
            }
        };
        private volatile boolean stopped;

        Child() throws IOException {}
        @Override public InputStream getInputStream() { return input; }
        @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); }
        @Override public OutputStream getOutputStream() { return sink; }
        @Override public int exitValue() { if (!stopped) throw new IllegalThreadStateException(); return 0; }
        @Override public int waitFor() { throw new AssertionError(); }
        @Override public boolean isAlive() { return !stopped; }
        @Override public synchronized void destroy() {
            if (stopped) return;
            stopped = true;
            try { wire.close(); } catch (IOException e) { throw new AssertionError(e); }
        }
        void packet(char tag,byte[] data) throws IOException {
            wire.writeByte(tag);
            wire.writeInt(Integer.reverseBytes(data.length));
            wire.write(data);
            wire.flush();
        }
        void ready(int width,int height) throws IOException {
            packet('R',ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(width).putInt(height).array());
        }
        void frame(int size,int pixel) throws IOException {
            byte[] data = new byte[size * 4];
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putInt(pixel);
            packet('F',data);
            packet('N',new byte[0]); // Marker posted after the buffer copy.
        }
        void join() throws InterruptedException {
            reader.join(2000);
            if (reader.isAlive()) throw new AssertionError("Reader still live");
        }
    }
}
