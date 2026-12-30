// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.SystemClock;
import io.github.eriark.abyssme.pmb887x.bridge.BuildConfig;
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
    private final Set<Integer> heldKeys = new HashSet<>(); // Keypad worker only
    private volatile int keyGeneration;
    private boolean paused;
    private Process process;
    private LocalSocket socket;
    private FileChannel lockChannel;
    private AudioTrack speaker;
    private final Object audioLock = new Object();
    private volatile boolean audioPaused;
    private boolean audioFailed;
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
            Path roms = BuildConfig.PORTABLE ? PmbImages.requireRoms(original, board, PmbLibrary.profiles(context)) : null;
            Properties libs = new Properties();
            try (InputStream in = context.getAssets().open("pmb887x/libraries")) { libs.load(in); }
            if (BuildConfig.PORTABLE && !"libpmb_portable_run.so".equals(libs.getProperty("qemu-system-arm")))
                throw new IOException("Missing portable Siemens engine");
            File flash = PmbImages.writable(original, saves, BuildConfig.PORTABLE);
            File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
            for (String name : libs.stringPropertyNames()) Files.createSymbolicLink(new File(run, name).toPath(),
                    new File(nativeDir, libs.getProperty(name)).toPath());
            copyBoards(context, "pmb887x/board", new File(run, "board"));
            File keys = new File(run, "keymaps");
            Files.createDirectory(keys.toPath());
            try (InputStream in = context.getAssets().open("pmb887x/en-us")) {
                Files.copy(in, new File(keys, "en-us").toPath());
            }
            String parent = BuildConfig.PORTABLE ? "libpmb_portable_parent.so" : "libpmb_parent.so";
            ProcessBuilder builder = new ProcessBuilder(new File(nativeDir, parent).getPath(),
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
            if (BuildConfig.PORTABLE) {
                env.keySet().removeIf(key -> key.startsWith("PMB887X_"));
                env.put("ABYSSME_PMB_ROM_DIR", roms.toString());
            }
            env.put("GLIBC_TUNABLES", "glibc.pthread.rseq=0");
            env.put("PMB887X_BOARD", new File(run, "board/" + board + ".toml").getPath());
            env.put("PMB887X_STARTUP", "ONLINE");
            Properties defaults = new Properties();
            if (!BuildConfig.PORTABLE) {
                try (InputStream in = context.getAssets().open("pmb887x/reference.properties")) { defaults.load(in); }
            }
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
            if (closed.get() || audioPaused || audioFailed || size == 0) return;
            try {
                if (speaker == null) {
                    int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    speaker = new AudioTrack(AudioManager.STREAM_MUSIC,44100,AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, Math.max(min,8192), AudioTrack.MODE_STREAM);
                }
                if (speaker.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) speaker.play();
                if (speaker.write(bytes, 0, size, AudioTrack.WRITE_NON_BLOCKING) < 0) disableAudio();
            } catch (RuntimeException e) { disableAudio(); }
        }
    }

    // Keep the LCD reader running even if Android loses the audio device.
    private void disableAudio() {
        audioFailed = true;
        if (speaker == null) return;
        try { speaker.release(); } catch (RuntimeException ignored) {}
        speaker = null;
    }

    private void silence() {
        audioPaused = true;
        synchronized (audioLock) {
            if (speaker == null) return;
            try {
                if (speaker.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                    speaker.pause();
                    speaker.flush();
                }
            } catch (RuntimeException e) { disableAudio(); }
            if (closed.get()) disableAudio();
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

    synchronized void pause(boolean value) {
        if (closed.get()) return;
        paused = value;
        if (value) {
            keyGeneration++;
            nextTransition.clear();
            silence();
        }
        int generation = keyGeneration;
        // Serialize releases, stop and cont with actual key writes. A key already
        // being written must be released too, without blocking the UI on the LCD.
        keypad.execute(() -> {
            if (closed.get()) return;
            if (value) for (int code : new ArrayList<>(heldKeys)) sendKey(code, false);
            synchronized (PmbSession.this) {
                if (closed.get()) return;
                command(value ? "stop" : "cont");
                if (!value && generation == keyGeneration) audioPaused = false;
            }
        });
    }

    void waitForExit() throws InterruptedException { process.waitFor(); }
    synchronized void key(int code, boolean down) {
        if (closed.get() || paused) return;
        // The guest scans a key matrix on a timer. Keep short Android taps visible
        // for a scan and preserve a release interval between taps on the same key.
        long now = SystemClock.uptimeMillis();
        long when = Math.max(now, nextTransition.getOrDefault(code, now));
        nextTransition.put(code, when + (down ? 100 : 40));
        int generation = keyGeneration;
        keypad.schedule(() -> {
            if (generation == keyGeneration) sendKey(code, down);
        }, when - now, TimeUnit.MILLISECONDS);
    }

    private void sendKey(int code, boolean down) {
        if (closed.get() || display == null) return;
        try {
            display.key(code, down);
            if (down) heldKeys.add(code);
            else heldKeys.remove(code);
        } catch (IOException e) { if (!closed.get()) error = "Siemens keypad disconnected"; }
    }

    @Override public void close() {
        synchronized (this) {
            if (!closed.compareAndSet(false,true)) return;
            keypad.shutdownNow();
        }
        silence();
        if (socket != null) try { socket.close(); } catch (IOException ignored) {}
        if (process != null) {
            command("quit");
            try { if (!process.waitFor(1500,TimeUnit.MILLISECONDS)) { process.destroyForcibly(); process.waitFor(); } }
            catch (InterruptedException e) { process.destroyForcibly(); Thread.currentThread().interrupt(); }
        }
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
