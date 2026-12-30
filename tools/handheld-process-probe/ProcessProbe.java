// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.media.AudioTrack;
import android.os.Handler;
import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Feed the real reader one generated stream and interrupt selected audio writes deterministically. */
public final class ProcessProbe implements NativeHandheldProcess.Listener, AudioTrack.Sink {
    private static int passed, failed;
    private final NativeHandheldProcess machine;
    private final ByteBuffer stream = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN);
    private final List<Integer> firstOffered = new ArrayList<>();
    private final List<Integer> accepted = new ArrayList<>();
    private final LinkedBlockingQueue<ByteBuffer> commands = new LinkedBlockingQueue<>();
    private final ByteArrayOutputStream pipe = new ByteArrayOutputStream() {
        @Override public void flush() {
            commands.add(ByteBuffer.wrap(toByteArray()).order(ByteOrder.LITTLE_ENDIAN));
            reset();
        }
    };
    private final List<String> events = new ArrayList<>();
    private final int mode;
    private int attempts;
    private int[] returns = {};
    private Runnable duringFirstWrite = () -> {};

    private ProcessProbe(boolean realtime) throws Exception {
        machine = new NativeHandheldProcess(this, realtime);
        mode = realtime ? AudioTrack.WRITE_NON_BLOCKING : AudioTrack.WRITE_BLOCKING;
        AudioTrack.sink = this;
        AudioTrack.releases = AudioTrack.flushes = 0;
        Handler.queue.clear();
        // Enable the normal command path without launching a guest.
        Field child = NativeHandheldProcess.class.getDeclaredField("process");
        child.setAccessible(true);
        child.set(machine, new Process() {
            public OutputStream getOutputStream() { return pipe; }
            public InputStream getInputStream() { return InputStream.nullInputStream(); }
            public InputStream getErrorStream() { return InputStream.nullInputStream(); }
            public int waitFor() { return 0; }
            public int exitValue() { return 0; }
            public void destroy() {}
        });
        packet('R', 1, 1);
    }

    public void ready(int w, int h) { events.add("ready"); }
    public void saved(String error) { events.add(error == null ? "saved" : "save error " + error); }
    public void finished() { events.add("exit"); }
    public void failed(String error) { events.add("failed " + error); }
    public void legacy() { throw new AssertionError("legacy"); }

    public int write(byte[] data, int offset, int size, int actualMode) {
        expect(mode, actualMode);
        if (attempts >= 12) throw new AssertionError("write loop did not stop");
        int result = attempts < returns.length ? Math.min(size, returns[attempts]) : size;
        if (size <= 0 || (size & 3) != 0) throw new AssertionError("write size " + size);
        ByteBuffer bytes = ByteBuffer.wrap(data, offset, size).order(ByteOrder.LITTLE_ENDIAN);
        firstOffered.add(bytes.getInt(offset));
        for (int i = 0; i < result; i += 4) accepted.add(bytes.getInt());
        if (++attempts == 1) duringFirstWrite.run();
        return result;
    }

    private void packet(char type, int... words) {
        stream.put((byte) type).putInt(4 * words.length);
        for (int value : words) stream.putInt(value);
    }

    private void expectCommand(char type, int value) throws InterruptedException {
        ByteBuffer packet = commands.poll(5, TimeUnit.SECONDS);
        if (packet == null) throw new AssertionError("missing " + type);
        expect(12, packet.remaining());
        expect(type, (char) packet.getInt());
        expect(value, packet.getInt());
    }

    private void message(char type, String message) {
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        stream.put((byte) type).putInt(bytes.length).put(bytes);
    }

    private void receive() throws Exception {
        Method read = NativeHandheldProcess.class.getDeclaredMethod("receive", DataInputStream.class);
        read.setAccessible(true);
        read.invoke(machine, new DataInputStream(new ByteArrayInputStream(stream.array(), 0, stream.position())));
        while (!Handler.queue.isEmpty()) Handler.queue.remove().run();
        expect(1, AudioTrack.releases);
    }

    private void finish(int writes, int flushes, Integer... samples) throws Exception {
        packet('F', 42);
        packet('X');
        receive();
        expect(List.of("ready", "saved", "exit"), events);
        int[] pixel = new int[1];
        expect(true, machine.frame(pixel));
        expect(42, pixel[0]);
        expect(false, machine.frame(pixel));
        expect(flushes, AudioTrack.flushes);
        expect(Arrays.asList(samples), accepted);
        expect(writes, attempts);
    }

    private static void expect(Object wanted, Object actual) {
        if (!wanted.equals(actual)) throw new AssertionError("expected " + wanted + ", got " + actual);
    }

    private interface Scenario { void run(ProcessProbe p) throws Exception; }

    private static void test(String name, boolean realtime, Scenario scenario) throws Exception {
        ProcessProbe p = new ProcessProbe(realtime);
        try (NativeHandheldProcess machine = p.machine) {
            scenario.run(p);
            System.out.println("PASS " + name);
            passed++;
        } catch (AssertionError error) {
            System.out.println("FAIL " + name + " " + error.getMessage());
            failed++;
        }
    }

    public static void main(String[] args) throws Exception {
        test("blocking short writes before save and next block", false, p -> {
            p.returns = new int[]{4, 8};
            p.packet('A', 1, 2, 3, 4);
            p.packet('s');
            p.packet('A', 5);
            p.finish(4, 0, 1, 2, 3, 4, 5);
        });
        test("blocking zero progress yields to save and next block", false, p -> {
            p.returns = new int[]{4, 0};
            p.packet('A', 1, 2);
            p.packet('s');
            p.packet('A', 3);
            p.finish(3, 0, 1, 3);
        });
        test("blocking error on retry leaves save and exit readable", false, p -> {
            p.returns = new int[]{4, -1};
            p.packet('A', 1, 2);
            p.packet('s');
            p.packet('A', 3);
            p.packet('A', 4);
            p.finish(2, 0, 1);
            expect(List.of(1, 2), p.firstOffered);
        });
        test("nonblocking backlog crosses save in order", true, p -> {
            p.returns = new int[]{4, 0};
            p.packet('A', 1, 2);
            p.packet('A', 3);
            p.packet('s');
            p.packet('A', 4);
            p.finish(3, 0, 1, 2, 3, 4);
        });
        for (boolean realtime : new boolean[]{false, true}) {
            for (int pauses : new int[]{1, 2}) {
                test("resume before pause replies, count=" + pauses + ", realtime=" + realtime, realtime, p -> {
                    p.returns = new int[]{4};
                    p.duringFirstWrite = () -> {
                        for (int i = 0; i < pauses; i++) {
                            p.machine.command('P', 1, 0);
                            if (i == 0) p.machine.command('S', 0, 0);
                            p.machine.command('P', 0, 0);
                        }
                    };
                    p.packet('A', 1, 2);
                    p.packet('A', 3);
                    p.packet('P');
                    p.packet('s');
                    if (pauses == 2) {
                        p.packet('A', 4);
                        p.packet('P');
                    }
                    p.packet('A', 5);
                    p.finish(2, pauses, 1, 5);
                });
            }
        }
        test("send one pause per transition on every runner", false, p -> {
            p.machine.command('P', 1, 0);
            p.machine.command('P', 1, 0);
            p.machine.command('S', 0, 0);
            p.machine.command('P', 0, 0);
            p.machine.command('P', 1, 0);
            p.expectCommand('P', 1);
            p.expectCommand('S', 0);
            p.expectCommand('P', 0);
            p.expectCommand('P', 1);
        });
        test("duplicate pause receives one reply and a recoverable save error", true, p -> {
            p.returns = new int[]{4};
            p.duringFirstWrite = () -> {
                p.machine.command('P', 1, 0);
                p.machine.command('P', 1, 0);
                p.machine.command('S', 0, 0);
                p.machine.command('P', 0, 0);
            };
            p.packet('A', 1, 2);
            p.packet('P');
            p.message('s', "busy");
            p.packet('A', 3);
            p.packet('X');
            p.receive();
            expect(List.of("ready", "save error busy", "exit"), p.events);
            expect(List.of(1, 3), p.accepted);
            expect(1, AudioTrack.flushes);
        });
        test("guest fails saving on pause before acknowledgement", true, p -> {
            p.returns = new int[]{4};
            p.duringFirstWrite = () -> {
                p.machine.command('P', 1, 0);
                p.machine.command('P', 0, 0);
            };
            p.packet('A', 1, 2);
            p.packet('A', 3);
            p.message('E', "cannot save");
            p.receive();
            expect(List.of("ready", "failed cannot save"), p.events);
            expect(List.of(1), p.accepted);
            expect(0, AudioTrack.flushes);
        });
        test("close during a blocking short write cancels the tail", false, p -> {
            p.returns = new int[]{4};
            p.duringFirstWrite = p.machine::close;
            p.packet('A', 1, 2);
            p.packet('s');
            p.packet('X');
            p.receive();
            expect(List.of(), p.events);
            expect(List.of(1), p.accepted);
            expect(1, p.attempts);
        });
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed != 0) System.exit(1);
    }
}
