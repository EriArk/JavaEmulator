// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.SystemClock;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

final class PmbSession implements Closeable {
    final File run;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final java.util.concurrent.ScheduledExecutorService keypad =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
    private final Map<Integer,Long> nextTransition = new HashMap<>();
    private Process process;
    private LocalSocket socket;
    private FileChannel lockChannel;
    private AudioTrack speaker;
    private final Object audioLock = new Object();
    volatile PhoneDisplay display;
    volatile String error;

    private static boolean staleRunsChecked;

    private static synchronized File createRun(Context context) throws IOException {
        File cache = context.getCacheDir();
        if (!staleRunsChecked) {
            // This activity runs in its own Android process. A force-stop skips close().
            File[] previous = cache.listFiles(f -> f.getName().matches("pmb[0-9]+") &&
                    !Files.isSymbolicLink(f.toPath()) && new File(f, "board").isDirectory());
            if (previous != null) for (File dir : previous) deleteRun(dir);
            staleRunsChecked = true;
        }
        return Files.createTempDirectory(cache.toPath(), "pmb").toFile();
    }

    PmbSession(Context context, File original, String board, File saves) throws IOException {
        run = createRun(context);
        try {
            Files.createDirectories(saves.toPath());
            lockChannel = FileChannel.open(new File(saves, "session.lock").toPath(),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (lockChannel.tryLock() == null) throw new IOException("This phone is already running");
            File flash = new File(saves, "phone.bin");
            copyOnce(original, flash);
            for (String suffix : new String[]{".cfi-efa", ".cfi-otp0", ".cfi-otp1"}) {
                File sidecar = new File(original.getPath() + suffix);
                if (sidecar.isFile()) copyOnce(sidecar, new File(flash.getPath() + suffix));
            }
            Properties libs = new Properties();
            try (InputStream in = context.getAssets().open("pmb887x/libraries")) { libs.load(in); }
            File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
            for (String name : libs.stringPropertyNames()) Files.createSymbolicLink(new File(run, name).toPath(),
                    new File(nativeDir, libs.getProperty(name)).toPath());
            copyBoards(context, "pmb887x/board", new File(run, "board"));
            File keys = new File(run, "keymaps");
            Files.createDirectory(keys.toPath());
            try (InputStream in = context.getAssets().open("pmb887x/en-us")) {
                Files.copy(in, new File(keys, "en-us").toPath());
            }
            ProcessBuilder builder = new ProcessBuilder(new File(nativeDir, "libpmb_parent.so").getPath(),
                    new File(nativeDir, libs.getProperty("ld-linux-aarch64.so.1")).getPath(), "--library-path", run.getPath(),
                    new File(nativeDir, libs.getProperty("qemu-system-arm")).getPath(),
                    "-L", run.getPath(), "-machine", "pmb887x,gsm-network=gsm0", "-accel", "tcg,vcpu-timers=on,cross-page-links=on",
                    "-object", "gsm-bts,id=gsm0", "-device", "gsm-sim,operator=00101",
                    "-drive", "if=pflash,format=raw,file=" + flash.getPath().replace(",", ",,"), "-audio", "none",
                    "-display", "vnc=unix:lcd", "-serial", "null", "-monitor", "none",
                    "-qmp", "stdio").directory(run);
            builder.redirectError(new File("/dev/null"));
            Map<String,String> env = builder.environment();
            env.remove("LD_PRELOAD");
            env.put("GLIBC_TUNABLES", "glibc.pthread.rseq=0");
            env.put("PMB887X_BOARD", new File(run, "board/" + board + ".toml").getPath());
            env.put("PMB887X_STARTUP", "ONLINE");
            Properties defaults = new Properties();
            try (InputStream in = context.getAssets().open("pmb887x/reference.properties")) { defaults.load(in); }
            for (String region : new String[]{"otp0","otp1","efa"}) {
                String var = "PMB887X_FLASH0_" + region.toUpperCase(Locale.ROOT);
                File local = new File(flash.getPath() + ".cfi-" + region);
                if (local.isFile()) env.put(var + "_FILE", local.getPath());
                else if (defaults.containsKey(region)) env.put(var, defaults.getProperty(region));
            }
            process = builder.start();
            // Drain QMP replies even when the app is paused.
            new Thread(() -> {
                try (InputStream in = process.getInputStream()) {
                    byte[] bytes = new byte[2048];
                    while (in.read(bytes) != -1) {}
                } catch (IOException ignored) {}
            }, "Siemens monitor").start();
            command("qmp_capabilities");
            socket = connect();
            socket.setSoTimeout(12000);
            display = new PhoneDisplay(socket.getInputStream(), socket.getOutputStream(), this::audio);
            // QEMU advertises a padded scanline width during its VNC handshake.
            // The first update carries the real LCD size for the shared game surface.
            while (!display.hasFrame()) display.readMessage();
            socket.setSoTimeout(0);
            new Thread(() -> {
                try { while (!closed.get()) display.readMessage(); }
                catch (IOException failure) { if (!closed.get()) error = "Siemens display disconnected"; }
            }, "Siemens LCD").start();
        } catch (IOException | RuntimeException e) { close(); throw e; }
    }

    private static void copyOnce(File source, File target) throws IOException {
        if (target.isFile()) return;
        Path tmp = Files.createTempFile(target.getParentFile().toPath(), "copy-", ".tmp");
        try {
            Files.copy(source.toPath(), tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, target.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }

    private static void copyBoards(Context context, String path, File to) throws IOException {
        Files.createDirectories(to.toPath());
        for (String item : context.getAssets().list(path)) {
            File dest = new File(to, item);
            if (item.endsWith(".toml")) {
                try (InputStream in = context.getAssets().open(path + "/" + item)) { Files.copy(in, dest.toPath()); }
            } else copyBoards(context, path + "/" + item, dest);
        }
    }

    private LocalSocket connect() throws IOException {
        LocalSocketAddress addr = new LocalSocketAddress(new File(run, "lcd").getPath(), LocalSocketAddress.Namespace.FILESYSTEM);
        long until = SystemClock.elapsedRealtime() + 12000;
        while (process.isAlive() && SystemClock.elapsedRealtime() < until) {
            LocalSocket client = new LocalSocket();
            try { client.connect(addr); return client; }
            catch (IOException e) { client.close(); SystemClock.sleep(40); }
        }
        throw new IOException(process.isAlive() ? "Siemens LCD did not open" :
                "Siemens engine stopped during startup (" + process.exitValue() + ")");
    }

    private void audio(byte[] bytes, int size) {
        synchronized (audioLock) {
            if (closed.get()) return;
            if (speaker == null) {
                int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                speaker = new AudioTrack(AudioManager.STREAM_MUSIC,44100,AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(min,8192), AudioTrack.MODE_STREAM);
                speaker.play();
            }
            speaker.write(bytes, 0, size, AudioTrack.WRITE_NON_BLOCKING);
        }
    }

    private synchronized void command(String name) {
        if (process == null || !process.isAlive()) return;
        try {
            OutputStream out = process.getOutputStream();
            out.write(("{\"execute\":\"" + name + "\"}\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            out.flush();
        } catch (IOException ignored) {}
    }

    void pause(boolean paused) { command(paused ? "stop" : "cont"); }
    void waitForExit() throws InterruptedException { process.waitFor(); }
    synchronized void key(int code, boolean down) {
        if (closed.get()) return;
        // The guest scans a key matrix on a timer. Keep short Android taps visible
        // for a scan and preserve a release interval between taps on the same key.
        long now = SystemClock.uptimeMillis();
        long when = Math.max(now, nextTransition.getOrDefault(code, now));
        nextTransition.put(code, when + (down ? 100 : 40));
        keypad.schedule(() -> {
            try { if (!closed.get() && display != null) display.key(code, down); }
            catch (IOException e) { if (!closed.get()) error = "Siemens keypad disconnected"; }
        }, when - now, TimeUnit.MILLISECONDS);
    }

    @Override public void close() {
        synchronized (this) {
            if (!closed.compareAndSet(false,true)) return;
            keypad.shutdownNow();
        }
        if (socket != null) try { socket.close(); } catch (IOException ignored) {}
        if (process != null) {
            command("quit");
            try { if (!process.waitFor(1500,TimeUnit.MILLISECONDS)) { process.destroyForcibly(); process.waitFor(); } }
            catch (InterruptedException e) { process.destroyForcibly(); Thread.currentThread().interrupt(); }
        }
        synchronized (audioLock) { if (speaker != null) { speaker.release(); speaker = null; } }
        if (lockChannel != null) try { lockChannel.close(); } catch (IOException ignored) {}
        deleteRun(run);
    }

    private static void deleteRun(File f) {
        if (!Files.isSymbolicLink(f.toPath()) && f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) for (File child : list) deleteRun(child);
        }
        f.delete();
    }
}
