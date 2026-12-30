// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.FrameChecks.check;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Self-instrumentation for the production Player in a separate test-only application. */
public final class Wp7Probe extends Instrumentation {
    private static final String TIDE = "5b71034baf1d23c776367d493fc55c4eb500247169ea1d9ea3ea0c3636dbceff";
    private static final String CHIMES = "8a74f62a4ddc050c215e2e9ec12f0a00c09cf7ddf0fdf20e6a78826e8badf8cc";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder trace = new StringBuilder();
    private String phase, step;
    private Player player;
    private SurfaceView surface;
    private Bitmap copy;
    private long downTime;
    private volatile CountDownLatch destroyed;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase = args == null ? "all" : args.getString("phase", "all");
        start();
    }

    @Override public void onStart() {
        int code = Activity.RESULT_CANCELED;
        Bundle result = new Bundle();
        try {
            copy = Bitmap.createBitmap(800, 480, Bitmap.Config.ARGB_8888);
            switch (phase) {
                case "all":
                    run("play");
                    run("restore");
                    run("audio");
                    break;
                case "play": case "restore": case "audio":
                    run(phase);
                    break;
                default: throw new IllegalArgumentException("Use phase all, play, restore or audio");
            }
            result.putString("stream", "\nPASS WP7 " + phase + " pid=" + android.os.Process.myPid() +
                    " posted=" + frames() + "\n");
            code = Activity.RESULT_OK;
        } catch (Throwable error) {
            result.putString("stream", "\nFAIL WP7 " + step + " posted=" + frames() + "\n" +
                    Log.getStackTraceString(error));
        }
        finish(code, result);
    }

    private static long frames() {
        return Long.getLong("abyssme.wp7.frames", 0L);
    }

    private <T> T ui(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        main.post(task);
        return task.get(5, TimeUnit.SECONDS);
    }

    private Path card(String id, String asset, boolean fresh) throws Exception {
        Path dir = getTargetContext().getFilesDir().toPath().resolve(id);
        Path file = dir.resolve("game.xap");
        if (fresh) {
            Files.createDirectories(dir);
            try (InputStream in = getTargetContext().getAssets().open(asset)) {
                Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
        check(id.equals(String.format(Locale.ROOT, "%064x", new BigInteger(1, digest))), "wrong " + asset);
        if (fresh) Files.deleteIfExists(dir.resolve("portable-settings.bin"));
        return dir;
    }

    private static void saved(Path dir, int expected) throws Exception {
        Object mask = new Settings(dir.toFile()).get("lights");
        check(Integer.valueOf(expected).equals(mask), "saved lights expected " + expected + " got " + mask);
    }

    private void run(String part) throws Exception {
        step = part + " card";
        trace.setLength(0);
        long before = frames();
        boolean audio = part.equals("audio");
        boolean restore = part.equals("restore");
        Path dir = audio ? card(CHIMES, "chimes.xap", true) : card(TIDE, "tide.xap", !restore);
        if (restore) saved(dir, 0x6200);
        step = part + " launch";
        Intent intent = new Intent(getTargetContext(), Player.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("installed", dir.getFileName().toString())
                .putExtra("packagePath", dir.resolve("game.xap").toString());
        destroyed = new CountDownLatch(1);
        ActivityMonitor monitor = addMonitor(Player.class.getName(), null, false);
        try {
            getTargetContext().startActivity(intent);
            player = (Player) monitor.waitForActivityWithTimeout(10000);
        } finally {
            removeMonitor(monitor);
        }
        check(player != null, "Player did not start");
        try {
            surface = ui(() -> findSurface(player.findViewById(android.R.id.content)));
            check(surface != null, "Player has no SurfaceView");
            if (audio) {
                capture("Chimes mono and right pan");
                FrameChecks.chimes(copy::getPixel);
            } else if (restore) {
                board("restored", 0x6200);
                tap(640, 360);
                board("solved", 0);
                saved(dir, 0);
                tap(400, 240);
                board("replay", 0x73e7);
            } else {
                board("initial", 0x73e7);
                touch(MotionEvent.ACTION_DOWN, 400, 240);
                board("held", 0x6223);
                touch(MotionEvent.ACTION_MOVE, 640, 360);
                board("drag", 0x6223);
                touch(MotionEvent.ACTION_CANCEL, 640, 360);
                board("cancel", 0x6223);
                tap(160, 120);
                board("upper left", 0x6200);
                saved(dir, 0x6200);
            }
        } finally {
            ui(() -> { player.finish(); return null; });
            check(destroyed.await(10, TimeUnit.SECONDS), "Player did not close");
        }
        step = part + " after close";
        if (!audio) saved(dir, restore ? 0x73e7 : 0x6200);
        Bundle status = new Bundle();
        status.putString("stream", "\nWP7 " + part + " OK posted=" + (frames() - before) + trace + "\n");
        sendStatus(1, status);
    }

    @Override public void callActivityOnDestroy(Activity activity) {
        super.callActivityOnDestroy(activity);
        if (activity instanceof Player) destroyed.countDown();
    }

    private static SurfaceView findSurface(View view) {
        if (view instanceof SurfaceView) return (SurfaceView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                SurfaceView child = findSurface(group.getChildAt(i));
                if (child != null) return child;
            }
        }
        return null;
    }

    private void board(String label, int expected) throws Exception {
        capture(label + " " + Integer.toHexString(expected));
        FrameChecks.board(copy::getPixel, expected);
    }

    private void capture(String label) throws Exception {
        step = label;
        // A frame can already be in flight when Android delivers the touch.
        long target = frames() + 3;
        long deadline = SystemClock.uptimeMillis() + 10000;
        while (frames() < target) {
            check(destroyed.getCount() != 0, "Player exited early, see AbyssXNA");
            check(SystemClock.uptimeMillis() < deadline, "waiting for frame " + target);
            SystemClock.sleep(35);
        }
        CompletableFuture<Integer> completed = new CompletableFuture<>();
        String size = ui(() -> {
            int w = surface.getWidth(), h = surface.getHeight();
            check(player.hasWindowFocus() && surface.getHolder().getSurface().isValid(), "inactive surface");
            check(w > 0 && h > 0 && Math.abs(w * 3 - h * 5) <= 5, "unexpected surface " + w + "x" + h);
            PixelCopy.request(surface, copy, completed::complete, main);
            return w + "x" + h;
        });
        int status = completed.get(5, TimeUnit.SECONDS);
        check(status == PixelCopy.SUCCESS, "PixelCopy status " + status);
        if (trace.length() == 0) trace.append(" surface=").append(size);
        trace.append(" / ").append(label);
    }

    private void tap(int x, int y) throws Exception {
        touch(MotionEvent.ACTION_DOWN, x, y);
        touch(MotionEvent.ACTION_UP, x, y);
    }

    private void touch(int action, int x, int y) throws Exception {
        step = "touch " + action + " at " + x + ", " + y;
        ui(() -> {
            int[] origin = new int[2];
            surface.getLocationInWindow(origin);
            long now = SystemClock.uptimeMillis();
            if (action == MotionEvent.ACTION_DOWN) downTime = now;
            MotionEvent event = MotionEvent.obtain(downTime, now, action,
                    origin[0] + x * surface.getWidth() / 800f,
                    origin[1] + y * surface.getHeight() / 480f, 0);
            try {
                event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                check(player.dispatchTouchEvent(event), "Player rejected touch");
            } finally {
                event.recycle();
            }
            return null;
        });
    }
}
