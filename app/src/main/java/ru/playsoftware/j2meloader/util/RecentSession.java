// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.*;
import java.util.function.Supplier;

/** One private, replaceable thumbnail. No gallery entry or save-state side effects. */
public final class RecentSession {
    // Only the replaceable picture is tagged. Keep the play timer and game identity unchanged.
    private static final String DISPLAY_FRAME = "display-v1:";
    private long start = -1;
    private long total = -1;
    private String game;

    private static AtomicFile timer(Context c, String key) {
        return new AtomicFile(new File(c.getFilesDir(), "played/" +
                java.util.UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
    private static AtomicFile picture(Context c) {
        return new AtomicFile(new File(c.getCacheDir(), "recent-frame"));
    }
    public static long elapsed(Context c, String key) {
        try (DataInputStream in = new DataInputStream(timer(c,key).openRead())) {
            return Math.max(0, in.readLong());
        } catch (IOException ignored) { return 0; }
    }
    public static Bitmap frame(Context c, String key) {
        try (DataInputStream in = new DataInputStream(picture(c).openRead())) {
            String stored = in.readUTF();
            if (key.equals(stored)) return Gp32Preview.legacy(c, BitmapFactory.decodeStream(in), key);
            return stored.equals(DISPLAY_FRAME + key) && Gp32Preview.isGame(key)
                    ? BitmapFactory.decodeStream(in) : null;
        } catch (IOException ignored) { return null; }
    }
    public void active(Context c, String key, boolean playing, Supplier<Bitmap> frame) {
        if (playing) {
            if (start < 0 && key != null) {
                if (!key.equals(game)) { game = key; total = elapsed(c, game); }
                start = SystemClock.elapsedRealtime();
            }
            return;
        }
        if (start < 0) return;
        long span = SystemClock.elapsedRealtime() - start;
        start = -1;
        total += span;
        AtomicFile file = timer(c,game);
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            new DataOutputStream(stream).writeLong(total);
            file.finishWrite(stream);
            if (span < 250) return;
            stream = null;
            Bitmap source = frame.get();
            if (source == null) return;
            String pictureKey = game;
            if (c instanceof Gp32Preview.Source && Gp32Preview.isGame(game)) {
                source = Gp32Preview.rotate(source, ((Gp32Preview.Source) c).previewRotation());
                pictureKey = DISPLAY_FRAME + game;
            }
            float scale = Math.min(1f, 384f / Math.max(source.getWidth(), source.getHeight()));
            Bitmap thumb = Bitmap.createScaledBitmap(source, Math.max(1, Math.round(source.getWidth()*scale)),
                    Math.max(1, Math.round(source.getHeight()*scale)), true);
            file = picture(c);
            stream = file.startWrite();
            new DataOutputStream(stream).writeUTF(pictureKey);
            if (!thumb.compress(Bitmap.CompressFormat.JPEG, 87, stream)) throw new IOException("thumbnail");
            file.finishWrite(stream);
        } catch (IOException | RuntimeException failure) {
            if (stream != null) file.failWrite(stream);
            android.util.Log.w("RecentSession","Skipping session preview",failure);
        }
    }
}
