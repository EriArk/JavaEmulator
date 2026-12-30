/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

import android.content.Context;
import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Exclude concurrent portable sessions, media creation and library transfers across the app and :gp32. */
final class Gp32SaveLock implements Closeable {
    private static Gp32SaveLock owner;
    private final FileLock lock;

    private Gp32SaveLock(FileLock lock) { this.lock = lock; }

    private static Path file(Context context) {
        return context.getFilesDir().toPath().resolve("gp32-homebrew.lock");
    }

    static synchronized boolean available(Context context) throws IOException {
        if (owner != null) return false;
        Path path = file(context);
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return true;
        try (Gp32SaveLock probe = tryAcquire(path, false)) {
            return probe != null;
        }
    }

    static synchronized Gp32SaveLock acquire(Context context) throws IOException {
        Gp32SaveLock result = tryAcquire(file(context), true);
        if (result == null) throw new IOException("GP32 saves are in use");
        return result;
    }

    private static Gp32SaveLock tryAcquire(Path path, boolean create) throws IOException {
        // On Linux closing a second descriptor can drop this process's existing lock.
        // Check before opening and never unlink the shared lock file.
        if (owner != null) return null;
        if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return null;
        FileChannel channel = create
                ? FileChannel.open(path, StandardOpenOption.WRITE, StandardOpenOption.CREATE, LinkOption.NOFOLLOW_LINKS)
                : FileChannel.open(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        try {
            FileLock lock = channel.tryLock();
            if (lock != null) owner = new Gp32SaveLock(lock);
            return owner;
        } catch (OverlappingFileLockException busy) {
            return null;
        } finally {
            if (owner == null) channel.close();
        }
    }

    @Override public void close() throws IOException {
        synchronized (Gp32SaveLock.class) {
            if (owner != this) return;
            try { lock.channel().close(); } // Also releases the file lock.
            finally { owner = null; }
        }
    }
}
