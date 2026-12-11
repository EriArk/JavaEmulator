// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import java.io.*;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CancellationException;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Keep authenticated completed artifacts apart from resumable partials. */
final class ArchiveTransfer {
    interface Progress { boolean received(long done, long total); }
    private ArchiveTransfer() {}

    static File fetch(File dir, String name, JSONObject record, Progress progress) throws IOException {
        long size = record.optLong("size");
        String hash = record.optString("sha256");
        if (size <= 0 || !hash.matches("[0-9a-f]{64}") || !name.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*"))
            throw new IOException("Invalid archive transfer");
        Files.createDirectories(dir.toPath());
        File target = new File(dir, name), partial = new File(dir, name + ".part");
        try (RandomAccessFile lock = new RandomAccessFile(new File(dir, name + ".lock"), "rw");
             FileLock guard = lock.getChannel().tryLock()) {
            if (guard == null) throw new IOException("Another transfer is in progress");
            if (target.isFile() && target.length() == size && hash.equals(SourceIdentity.sha256(target))) return target;
            if (partial.length() > size) Files.delete(partial.toPath());
            if (partial.length() < size && !progress.received(partial.length(), size)) throw new CancellationException();
            if (partial.length() < size) transfer(new URL(record.optString("url")), partial, size, progress);
            if (partial.length() != size || !hash.equals(SourceIdentity.sha256(partial))) {
                Files.deleteIfExists(partial.toPath());
                throw new IOException("Downloaded file failed its checksum");
            }
            Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (java.nio.channels.OverlappingFileLockException e) { throw new IOException("Another transfer is in progress", e); }
    }

    static void transfer(URL url, File partial, long size, Progress progress) throws IOException {
        long start = partial.length();
        HttpsURLConnection request = ArchiveFeed.connect(url, start);
        try {
            int status = request.getResponseCode();
            if (status == 200) start = 0;
            else if (status != 206 || !("bytes " + start + "-" + (size - 1) + "/" + size).equals(request.getHeaderField("Content-Range")))
                throw new IOException("Server returned an invalid download range");
            if (start > 0) android.util.Log.d("ArchiveTransfer", "Server resumed at byte " + start);
            long remaining = size - start;
            if (request.getContentLengthLong() >= 0 && request.getContentLengthLong() != remaining)
                throw new IOException("Unexpected download length");
            if (partial.getParentFile().getUsableSpace() + (start == 0 ? partial.length() : 0) < remaining)
                throw new IOException("Insufficient storage for download");
            try (RandomAccessFile out = new RandomAccessFile(partial, "rw"); InputStream in = request.getInputStream()) {
                out.setLength(start);
                out.seek(start);
                byte[] buffer = new byte[65536];
                long done = start;
                while (true) {
                    if (Thread.currentThread().isInterrupted() || !progress.received(done, size)) throw new CancellationException();
                    int n = in.read(buffer);
                    if (n == -1) break;
                    if (n > size - done) throw new IOException("Download exceeds expected size");
                    out.write(buffer, 0, n);
                    done += n;
                }
                if (done != size) throw new EOFException("Download interrupted");
                out.getFD().sync();
            }
        } finally { request.disconnect(); }
    }
}
