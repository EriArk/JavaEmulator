// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.config.Config;

/** The optional GP32 host supplies the rotation of its live, unrotated LCD buffer. */
public final class Gp32Preview {
    public interface Source {
        int previewRotation();
    }

    private static final int WIDTH = 320, HEIGHT = 240;
    private static final Executor WRITER = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "GP32 preview"));
    private final Executor writer;
    private final File directory;
    private int waitFrames;
    private int lastRotation = -1;
    private Bitmap title;

    public Gp32Preview(File directory, int warmup) {
        this(directory, warmup, WRITER);
    }

    Gp32Preview(File directory, int warmup, Executor writer) {
        this.directory = directory;
        this.waitFrames = warmup;
        this.writer = writer;
    }

    // Keep one original LCD frame. Rotation can change after the title was captured.
    // Never infer the previous angle from a PNG or rotate an already rotated image.
    public void offer(int[] pixels, int rotation) {
        if (rotation == lastRotation || (waitFrames > 0 && --waitFrames > 0)) return;
        if (title == null) {
            if (!hasContent(pixels)) {
                waitFrames = 60;
                return;
            }
            title = Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        }
        lastRotation = rotation;
        writer.execute(() -> {
            try {
                if (!directory.isDirectory() || !new File(directory, "card.properties").isFile()) return;
                for (String name : new String[]{"icon.png", "cover.png", GameArtwork.USER_ICON, GameArtwork.USER_COVER})
                    if (new File(directory, name).exists()) return;
                File target = new File(directory, "preview.png");
                if (Files.isSymbolicLink(target.toPath()) ||
                        (target.exists() && !Files.isRegularFile(target.toPath(), LinkOption.NOFOLLOW_LINKS))) return;
                Bitmap picture = rotate(title, rotation);
                try { GameArtwork.writeBitmap(target, picture); }
                finally { if (picture != title) picture.recycle(); }
            } catch (IOException | RuntimeException failure) {
                android.util.Log.d("Gp32Preview", "Preview unavailable", failure);
            }
        });
    }

    // Same sparse majority check as the handheld capture, including near-blank boot frames.
    private static boolean hasContent(int[] pixels) {
        int candidate = 0, votes = 0, different = 0;
        for (int i = 0; i < pixels.length; i += 7) {
            if (votes == 0) candidate = pixels[i];
            votes += pixels[i] == candidate ? 1 : -1;
        }
        for (int i = 0; i < pixels.length; i += 7)
            if (pixels[i] != candidate && ++different > pixels.length / 140) return true;
        return false;
    }

    static boolean isGame(String key) {
        return key.startsWith("gp32-") && key.matches("gp32-[0-9a-f]{64}");
    }

    static Bitmap rotate(Bitmap source, int degrees) {
        int angle = Math.floorMod(degrees, 360);
        if (source == null || angle == 0 || angle % 90 != 0) return source;
        Matrix matrix = new Matrix();
        matrix.setRotate(angle);
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, false);
    }

    // RC 13 cached a raw 320 x 240 JPEG. Read only the last saved picture angle.
    // Opening a game profile here could migrate settings just by visiting Home.
    static Bitmap legacy(Context context, Bitmap frame, String key) {
        if (!isGame(key) || frame == null || frame.getWidth() != WIDTH || frame.getHeight() != HEIGHT)
            return frame;
        return rotate(frame, savedRotation(context, key));
    }

    private static int savedRotation(Context context, String key) {
        try {
            File configs = new File(StoragePaths.library(context), Config.MIDLET_CONFIGS_DIR);
            File config = new File(new File(configs, key), Config.MIDLET_CONFIG_FILE);
            if (!Files.isRegularFile(config.toPath(), LinkOption.NOFOLLOW_LINKS) || config.length() > 1024 * 1024)
                return 0;
            try (JsonReader reader = new JsonReader(Files.newBufferedReader(config.toPath()))) {
                int degrees = 0;
                reader.beginObject();
                while (reader.hasNext()) {
                    if ("ScreenRotation".equals(reader.nextName()) && reader.peek() == JsonToken.NUMBER)
                        degrees = reader.nextInt();
                    else reader.skipValue();
                }
                reader.endObject();
                if (reader.peek() == JsonToken.END_DOCUMENT) return degrees;
            }
        } catch (IOException | RuntimeException ignored) {
            // Missing or unreadable settings leave the original preview usable.
        }
        return 0;
    }
}
