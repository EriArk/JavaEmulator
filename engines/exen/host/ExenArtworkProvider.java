// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.exen;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import ru.playsoftware.j2meloader.applist.GameArtwork;

/** Optional cabinet art runs independently of both the library and the playing game. */
public final class ExenArtworkProvider extends ContentProvider {
    private static final long DECODE_TIMEOUT_MS = 3000;
    private final Handler deadlines = new Handler(Looper.getMainLooper());

    // Calls arrive from the library on Binder threads. The main looper stays free
    // to stop this dedicated process even if its native decoder stops returning.
    private int[] decode(File game, String id) {
        AtomicBoolean pending = new AtomicBoolean(true);
        Runnable timeout = () -> {
            if (pending.getAndSet(false)) {
                Log.w("ExenArtwork", "Timed out decoding icon for " + id);
                Process.killProcess(Process.myPid());
            }
        };
        deadlines.postDelayed(timeout, DECODE_TIMEOUT_MS);
        try {
            return ExenCore.icon(game.getPath());
        } finally {
            pending.set(false);
            deadlines.removeCallbacks(timeout);
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String id, Bundle extras) {
        if (!"extract".equals(method) || id == null || !id.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid ExEn artwork request");
        try {
            File game = new ExenLibrary().installed(getContext(), id);
            int[] pixels = decode(game, id);
            if (pixels == null) return Bundle.EMPTY;
            if (pixels.length < 2 || pixels[0] <= 0 || pixels[0] > 512 || pixels[1] <= 0
                    || pixels[1] > 512 || pixels.length != 2 + pixels[0] * pixels[1])
                throw new IOException("Invalid ExEn artwork dimensions");
            Bitmap image = Bitmap.createBitmap(pixels, 2, pixels[0], pixels[0], pixels[1], Bitmap.Config.ARGB_8888);
            try { GameArtwork.writeBitmap(new File(game.getParentFile(), "icon.png"), image); }
            finally { image.recycle(); }
        } catch (IOException | RuntimeException | LinkageError error) {
            Log.w("ExenArtwork", "Optional icon unavailable for " + id, error);
        }
        return Bundle.EMPTY;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String order) { throw new UnsupportedOperationException(); }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
