// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.content.Context;
import android.media.AudioTrack;
import android.net.LocalSocket;
import android.os.SystemClock;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** In-memory display and monitor peers for the real PmbSession. No guest or sockets. */
public final class PauseTest {
    private static final int LEFT = 0xff51, FIRE = 0xff8d;
    static final List<String> events = Collections.synchronizedList(new ArrayList<>());
    private static int checks, failures;

    private static void check(boolean ok, String name) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name + " " + events);
        }
    }

    // Run delay requests in submission order at each synthetic uptime. No sleeps.
    private static final class Timer extends ScheduledThreadPoolExecutor {
        final TreeMap<Long,List<Runnable>> pending = new TreeMap<>();
        Timer() { super(1); }
        @Override public ScheduledFuture<?> schedule(Runnable task, long delay, TimeUnit unit) {
            if (isShutdown()) throw new RejectedExecutionException();
            long due = SystemClock.now + unit.toMillis(delay);
            pending.computeIfAbsent(due, k -> new ArrayList<>()).add(task);
            return null; // PmbSession does not use the returned future.
        }
        void advance(long ms) {
            long end = SystemClock.now + ms;
            while (!pending.isEmpty() && pending.firstKey() <= end) {
                SystemClock.now = pending.firstKey();
                pending.pollFirstEntry().getValue().forEach(Runnable::run);
            }
            SystemClock.now = end;
        }
    }

    private static final class DisplayOutput extends ByteArrayOutputStream {
        final Semaphore frames = new Semaphore(0);
        final CountDownLatch writing = new CountDownLatch(1);
        final CountDownLatch resume = new CountDownLatch(1);
        boolean block;
        @Override public synchronized void flush() throws IOException {
            DataInputStream packet = new DataInputStream(new ByteArrayInputStream(buf, 0, count));
            if (count == 8 && packet.readUnsignedByte() == 4) {
                if (block) {
                    writing.countDown();
                    try {
                        if (!resume.await(20, TimeUnit.SECONDS)) throw new AssertionError("Blocked keypad");
                    } catch (InterruptedException e) { throw new IOException(e); }
                }
                String state = packet.readBoolean() ? "+" : "-";
                if (packet.readShort() != 0) throw new AssertionError("Key padding");
                events.add(state + Integer.toHexString(packet.readInt()) + "@" + SystemClock.now);
            } else if (count == 10 && buf[0] == 3) {
                frames.release(); // Incremental request after reading all preceding packets.
            }
            reset();
        }
    }

    private final DisplayOutput output = new DisplayOutput();
    private final DataOutputStream lcd;
    private final Timer timer = new Timer();
    private final PmbSession phone;
    private final ScheduledExecutorService worker;

    private void frame(boolean samples) throws IOException {
        if (samples) {
            lcd.writeInt(0xff010002);
            lcd.writeInt(4);
            lcd.write(new byte[]{2, 0, 3, 0});
        }
        lcd.writeInt(1); // One RGB565 rectangle, origin (0,0), size 1 x 1.
        lcd.writeInt(0);
        lcd.writeInt(0x00010001);
        lcd.writeInt(0);
        lcd.writeShort(0x00f8);
        lcd.flush();
    }

    private void awaitFrame() throws Exception {
        if (!output.frames.tryAcquire(20, TimeUnit.SECONDS)) throw new AssertionError("LCD stalled");
        int[] pixels = new int[1];
        check(phone.display.frame(pixels, 1, 1) && pixels[0] == 0xffff0000 &&
                !phone.display.frame(pixels, 1, 1) && phone.error == null, "fresh frame only");
    }

    private PauseTest(boolean samples, boolean manual) throws Exception {
        SystemClock.now = 0;
        events.clear();
        AudioTrack.samples = AudioTrack.queued = AudioTrack.plays = AudioTrack.pauses = 0;
        AudioTrack.flushes = AudioTrack.releases = 0;
        AudioTrack.fault = "";
        PipedInputStream pipe = new PipedInputStream();
        lcd = new DataOutputStream(new PipedOutputStream(pipe));
        LocalSocket.input = pipe;
        LocalSocket.output = output;
        lcd.writeBytes("RFB 003.008\n");
        lcd.writeShort(0x0101);
        lcd.writeInt(0);
        lcd.writeInt(0x00010001);
        lcd.write(new byte[20]);
        frame(samples);

        Path root = Files.createTempDirectory("pause-");
        Files.createDirectory(root.resolve("cache"));
        Path assets = Files.createDirectories(root.resolve("assets/pmb887x"));
        Files.createDirectory(assets.resolve("board"));
        Files.createFile(assets.resolve("en-us"));
        Files.createFile(assets.resolve("reference.properties"));
        Files.writeString(assets.resolve("libraries"), "ld-linux-aarch64.so.1=loader\nqemu-system-arm=runner\n");
        phone = new PmbSession(new Context(root), Files.createFile(root.resolve("empty")).toFile(),
                "test", root.resolve("saves").toFile());
        Field field = PmbSession.class.getDeclaredField("keypad");
        field.setAccessible(true);
        worker = (ScheduledExecutorService) field.get(phone);
        if (manual) {
            worker.shutdownNow();
            field.set(phone, timer);
        }
        awaitFrame();
    }

    private void menu() throws Exception {
        check(events.equals(List.of("qmp_capabilities")) && AudioTrack.queued == 4, "boot PCM");
        phone.pause(false);
        timer.advance(0);
        check(events.equals(List.of("qmp_capabilities", "cont")), "initial running state");
        events.clear();
        phone.key(LEFT, true);
        phone.key(FIRE, true);
        timer.advance(10);
        // As in HandheldActivity.releaseKeys(), the key ups precede pauseCore(true).
        phone.key(LEFT, false);
        phone.key(FIRE, false);
        phone.key(FIRE, true);
        phone.key(FIRE, false);
        phone.pause(true);
        timer.advance(0);
        check(events.size() == 5 && events.subList(0, 2).equals(List.of("+ff51@0", "+ff8d@0")) &&
                events.containsAll(List.of("-ff51@10", "-ff8d@10")) && events.get(4).equals("stop"),
                "release both held keys before stop");
        check(AudioTrack.pauses == 1 && AudioTrack.flushes == 1 && AudioTrack.queued == 0,
                "silence queued mono audio");
        events.clear();
        phone.key(LEFT, true);
        frame(true);
        awaitFrame();
        timer.advance(300);
        check(events.isEmpty(), "discard delayed taps and menu input");
        check(AudioTrack.samples == 4 && AudioTrack.queued == 0, "drain paused PCM");
        phone.pause(false);
        timer.advance(0);
        frame(true);
        awaitFrame();
        check(AudioTrack.plays == 2 && AudioTrack.samples == 8 && AudioTrack.queued == 4,
                "play fresh PCM on return");
    }

    private void taps() throws Exception {
        phone.pause(true);
        timer.advance(0);
        frame(true);
        awaitFrame();
        check(AudioTrack.plays == 0, "no new track under menu");
        phone.pause(false);
        timer.advance(0);
        events.clear();
        for (int i = 0; i < 2; i++) {
            phone.key(LEFT, true);
            phone.key(LEFT, false);
        }
        timer.advance(240);
        check(events.equals(List.of("+ff51@0", "-ff51@100", "+ff51@140", "-ff51@240")),
                "normal quick taps");

        events.clear();
        phone.key(FIRE, true);
        phone.key(FIRE, false);
        phone.key(FIRE, true);
        timer.advance(5);
        phone.pause(true);
        phone.pause(false);
        phone.key(FIRE, true);
        timer.advance(300);
        check(events.equals(List.of("+ff8d@240", "-ff8d@245", "stop", "cont", "+ff8d@245")),
                "fast return with a new hold and no stale deadline or transitions");
        events.clear();
        phone.pause(true);
        timer.advance(0);
        check(events.equals(List.of("-ff8d@545", "stop")), "release a hold without a host key up");
        phone.pause(false);
        timer.advance(0);
        events.clear();
        phone.key(LEFT, true);
        phone.pause(true);
        phone.pause(false);
        timer.advance(200);
        check(events.equals(List.of("stop", "cont")), "cancel a press before it reaches the display");
    }

    private void exit() throws Exception {
        phone.key(LEFT, true);
        timer.advance(0);
        phone.key(LEFT, false);
        phone.key(LEFT, true);
        events.clear();
        phone.close();
        phone.pause(false);
        phone.key(LEFT, true);
        timer.advance(300); // Also run callbacks already removed from the executor at shutdown.
        phone.close();
        check(events.equals(List.of("quit", "wait-0")) && timer.isShutdown() &&
                AudioTrack.releases == 1 && !phone.run.exists(), "silence before exit wait and close once");
    }

    private void stop() throws IOException {
        phone.close();
        lcd.close();
    }

    private void inFlight() throws Exception {
        events.clear();
        output.block = true;
        phone.key(LEFT, true);
        try {
            if (!output.writing.await(20, TimeUnit.SECONDS)) throw new AssertionError("Keypad stalled");
            phone.key(LEFT, false);
            phone.pause(true);
            phone.pause(false);
            phone.key(LEFT, true);
            check(AudioTrack.queued == 0, "mute while a write is blocked");
        } finally { output.resume.countDown(); }
        worker.submit(() -> {}).get(20, TimeUnit.SECONDS);
        check(events.equals(List.of("+ff51@0", "-ff51@0", "stop", "cont", "+ff51@0")),
                "release a write already in progress before stop and a new press after cont");
    }

    private void fault(String operation) throws Exception {
        AudioTrack.fault = operation;
        phone.pause(true);
        phone.pause(false);
        frame(true);
        awaitFrame();
        check(AudioTrack.samples == 4, "ignore PCM before queued cont");
        timer.advance(0);
        frame(true);
        awaitFrame();
        check(AudioTrack.releases == 1 && AudioTrack.queued == 0, "audio fault " + operation);
        events.clear();
        phone.key(LEFT, true);
        timer.advance(0);
        check(events.equals(List.of("+ff51@0")), "keypad survives " + operation);
        phone.pause(true);
        phone.pause(false);
        events.clear();
        phone.close();
        timer.advance(0);
        check(events.equals(List.of("quit", "wait-0")) && !phone.run.exists(), "close with cont pending");
    }

    public static void main(String[] args) throws Exception {
        PauseTest first = new PauseTest(true, true);
        try { first.menu(); first.exit(); } finally { first.stop(); }
        PauseTest second = new PauseTest(false, true);
        try { second.taps(); } finally { second.stop(); }
        if (args.length != 0 && args[0].equals("extended")) {
            PauseTest concurrent = new PauseTest(true, false);
            try { concurrent.inFlight(); } finally { concurrent.stop(); }
            for (String operation : List.of("pause", "flush", "play", "write", "negative")) {
                PauseTest failed = new PauseTest(true, true);
                try { failed.fault(operation); } finally { failed.stop(); }
            }
        }
        System.out.println((checks - failures) + "/" + checks + " PMB lifecycle checks passed");
        if (failures != 0) throw new AssertionError("PMB lifecycle failures: " + failures);
    }
}

// Only compiled in this probe. The package-local name keeps the real constructor
// and its command writes intact without starting an executable.
final class ProcessBuilder extends Process {
    private final Map<String,String> env = new HashMap<>();
    private boolean alive = true;
    ProcessBuilder(String... command) {}
    ProcessBuilder directory(File dir) { return this; }
    void redirectError(File file) {}
    Map<String,String> environment() { return env; }
    Process start() {
        if (!"ONLINE".equals(env.get("PMB887X_STARTUP"))) throw new AssertionError("Boot mode");
        return this;
    }
    @Override public OutputStream getOutputStream() {
        return new ByteArrayOutputStream() {
            @Override public void flush() {
                String verb = toString().trim().split("\"")[3];
                PauseTest.events.add(verb);
            }
        };
    }
    @Override public InputStream getInputStream() { return InputStream.nullInputStream(); }
    @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); }
    @Override public boolean isAlive() { return alive; }
    @Override public int waitFor() { alive = false; return 0; }
    @Override public boolean waitFor(long timeout, TimeUnit unit) {
        PauseTest.events.add("wait-" + AudioTrack.queued);
        waitFor();
        return true;
    }
    @Override public int exitValue() { return 0; }
    @Override public void destroy() { alive = false; }
}
