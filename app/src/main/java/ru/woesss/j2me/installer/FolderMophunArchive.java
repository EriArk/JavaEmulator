// SPDX-License-Identifier: GPL-3.0-only
package ru.woesss.j2me.installer;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import androidx.annotation.WorkerThread;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import ru.playsoftware.j2meloader.catalog.AdditionalGames.FolderReviewException;

/** Private copy of the single MPN selected by a folder scan. Never open the entry as a path. */
public final class FolderMophunArchive implements AutoCloseable {
    private static final int MAX_BYTES = 16 << 20; // Same outer document limit as FolderPreviewReader.
    public final File game;
    public final String name;

    private FolderMophunArchive(File game, String entry) {
        this.game = game;
        name = GameArchive.leaf(entry);
    }

    @WorkerThread
    public static FolderMophunArchive open(Context context, Uri source, String name, String entry)
            throws IOException {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        boolean zip = lower.endsWith(".zip");
        if (source == null || !"content".equals(source.getScheme()) || source.getAuthority() == null
                || source.getAuthority().isEmpty() || source.getLastPathSegment() == null
                || source.getEncodedQuery() != null || source.getFragment() != null
                || (!zip && !lower.endsWith(".7z")) || !name.equals(GameArchive.leaf(name))
                || entry == null || entry.length() > 1024 || !GameArchive.mophun(entry))
            throw new FolderReviewException("Select a local archive containing one Mophun game");
        checkCancelled();
        try (Cursor cursor = context.getContentResolver().query(source,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst() || !name.equals(cursor.getString(0)) || cursor.moveToNext())
                throw new FolderReviewException("The archive document has changed");
        }
        File cache = context.getCacheDir();
        if (cache == null) throw new IOException("Private cache unavailable");
        File snapshot = File.createTempFile("folder-mpn-", ".tmp", cache);
        try {
            copy(context, source, snapshot);
            // GameArchive detects the container by its bytes. Also bind it to the preview's type.
            try (InputStream in = Files.newInputStream(snapshot.toPath())) {
                if (zip != (in.read() == 'P' && in.read() == 'K'))
                    throw new FolderReviewException("The archive type has changed");
            }
            File game = File.createTempFile("folder-mpn-", ".mpn", cache);
            try {
                List<String> games = GameArchive.list(snapshot);
                if (games.size() != 1 || !entry.equals(games.get(0)))
                    throw new FolderReviewException("The archive selection has changed");
                GameArchive.extract(snapshot, entry, game);
                return new FolderMophunArchive(game, entry);
            } catch (IOException | RuntimeException error) {
                game.delete();
                throw error;
            }
        } finally {
            snapshot.delete();
        }
    }

    private static void copy(Context context, Uri source, File snapshot) throws IOException {
        try (InputStream in = context.getContentResolver().openInputStream(source);
             OutputStream out = Files.newOutputStream(snapshot.toPath())) {
            if (in == null) throw new IOException("Cannot open archive document");
            byte[] buffer = new byte[32768];
            int remaining = MAX_BYTES;
            while (true) {
                checkCancelled();
                int n = in.read(buffer, 0, Math.min(buffer.length, remaining + 1));
                if (n == -1) return;
                if (n == 0) throw new IOException("No progress reading archive");
                if (n > remaining) throw new FolderReviewException("Archive exceeds 16 MiB");
                out.write(buffer, 0, n);
                remaining -= n;
            }
        }
    }

    private static void checkCancelled() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Archive import cancelled");
    }

    @Override public void close() {
        game.delete();
    }
}
