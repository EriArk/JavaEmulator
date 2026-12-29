// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.content.Context;
import io.github.eriark.abyssme.nokiageos.bridge.BuildConfig;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class GeosSession implements Closeable {
    static final int WIDTH = 640, HEIGHT = 200;
    private final Process child;
    private final OutputStream input;
    private final int[] lcd = new int[WIDTH * HEIGHT];
    private boolean fresh, closed;
    volatile String error;
    volatile long firstGuestFrame;
    volatile long delivered;
    static File writeConfiguration(File disk, File saves) throws IOException {
        File config = new File(saves, BuildConfig.PORTABLE ? "portable.conf" : "phone.conf");
        // The relative image path also works after a library is restored on another device.
        String settings = BuildConfig.PORTABLE ? GeosPortable.configuration(disk)
            : "[cpu]\ncore=normal\ncycles=10000\n[autoexec]\nimgmount 2 phone.img -t hdd -fs "
                          + "none -size 512,63,16,65\nboot -l c\n";
        // A restored configuration must never redirect a write into a writable game disk.
        Path temporary = Files.createTempFile(saves.toPath(), ".config-", ".tmp");
        try {
            Files.write(temporary, settings.getBytes(StandardCharsets.US_ASCII));
            Files.move(temporary, config.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return config;
    }
    GeosSession(Context c, File disk, File saves) throws IOException {
        File config = writeConfiguration(disk, saves);
        File libs = new File(c.getApplicationInfo().nativeLibraryDir);
        String runner = BuildConfig.PORTABLE ? "libnokiageos_run.so" : "libgeosrunner.so";
        ProcessBuilder builder = new ProcessBuilder(new File(libs, runner).getPath(),
            config.getAbsolutePath(), saves.getAbsolutePath());
        if (!BuildConfig.PORTABLE)
            builder.environment().put("LD_LIBRARY_PATH", libs.getPath());
        builder.directory(saves);
        builder.redirectError(new File(c.getCacheDir(), "nokiageos.log"));
        child = builder.start();
        input = child.getOutputStream();
        new Thread(this::readFrames, "Communicator display").start();
    }
    private void readFrames() {
        byte[] bytes = new byte[lcd.length * 4];
        IntBuffer pixels = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        try (DataInputStream in =
                 new DataInputStream(new BufferedInputStream(child.getInputStream(), 65536))) {
            int tag;
            while ((tag = in.read()) != -1) {
                if (tag == 'F' || tag == 'G') {
                    in.readFully(bytes);
                    if (tag == 'G' && firstGuestFrame == 0)
                        firstGuestFrame = android.os.SystemClock.uptimeMillis();
                    synchronized (lcd) {
                        pixels.position(0);
                        pixels.get(lcd);
                        fresh = true;
                    }
                } else if (tag == '=') {
                    synchronized (lcd) {
                        fresh = true;
                    }
                } else
                    throw new IOException("Unexpected Communicator display data");
                delivered++;
            }
            synchronized (this) {
                if (!closed)
                    error = "The Communicator session stopped";
            }
        } catch (IOException e) {
            synchronized (this) {
                if (!closed)
                    error = e.toString();
            }
        }
    }
    boolean frame(int[] target) {
        synchronized (lcd) {
            if (!fresh)
                return false;
            System.arraycopy(lcd, 0, target, 0, lcd.length);
            fresh = false;
            return true;
        }
    }
    synchronized void command(int type, int value) {
        if (closed)
            return;
        try {
            input.write(new byte[] {(byte) type, (byte) (value >> 8), (byte) value});
            input.flush();
        } catch (IOException e) {
            error = "Communicator controls disconnected";
        }
    }
    @Override
    public synchronized void close() {
        if (closed)
            return;
        command('Q', 0);
        closed = true;
        try {
            input.close();
        } catch (IOException ignored) {
        }
        try {
            if (!child.waitFor(1500, java.util.concurrent.TimeUnit.MILLISECONDS))
                child.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            child.destroy();
        }
    }
}
