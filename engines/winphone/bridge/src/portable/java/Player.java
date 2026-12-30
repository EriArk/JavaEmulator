// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;

/** The existing WP7 host installs its shared controls and FPS overlay over this surface. */
public final class Player extends Activity implements PlayerSession.Output, SurfaceHolder.Callback {
    private final HandlerThread thread = new HandlerThread("XNA game");
    private Handler worker;
    private Display display;
    private volatile PlayerSession session;
    private volatile boolean playing;
    private boolean resumed, surfaceReady;
    private File pendingGame;
    private AlertDialog saveDialog;
    private Bitmap bitmap;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        display = new Display();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        root.addView(display, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(root);
        thread.start();
        worker = new Handler(thread.getLooper());
        display.getHolder().addCallback(this);
        String path = getIntent().getStringExtra("packagePath");
        String id = getIntent().getStringExtra("installed");
        File file = path == null ? null : new File(path);
        if (id == null || !id.matches("[a-f0-9]{64}") || file == null || !file.getName().equals("game.xap") ||
                file.getParentFile() == null || !file.getParentFile().getName().equals(id)) {
            report(new IOException("Choose an installed Windows Phone game"));
            return;
        }
        worker.post(() -> load(file, false));
    }

    private void load(File file, boolean confirmed) {
        try {
            File card = file.getParentFile();
            String key = "separate-saves-" + card.getName();
            if (!confirmed && Settings.hasOnlyWprData(card) && !getPreferences(MODE_PRIVATE).getBoolean(key, false)) {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    pendingGame = file;
                    sync();
                });
                return;
            }
            PlayerSession loaded = new PlayerSession(file, this);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) {
                    closeGame(loaded);
                    return;
                }
                // Games without settings should only ask once, without creating an empty save.
                if (confirmed) getPreferences(MODE_PRIVATE).edit().putBoolean(key, true).apply();
                session = loaded;
                display.requestLayout();
                sync();
            });
        } catch (IOException | RuntimeException error) { report(error); }
    }

    private void chooseSave(DialogInterface dialog, boolean start) {
        if (dialog != saveDialog || !resumed || isFinishing() || isDestroyed()) return;
        File file = pendingGame;
        pendingGame = null;
        saveDialog = null;
        if (start) worker.post(() -> load(file, true));
        else finish();
    }

    private void dismissSaveDialog() {
        if (saveDialog != null) {
            saveDialog.dismiss();
            saveDialog = null;
        }
    }

    private final class Display extends SurfaceView {
        Display() { super(Player.this); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            Xna current = session == null ? null : session.game;
            int width = current == null ? 800 : current.screen.width;
            int height = current == null ? 480 : current.screen.height;
            Screen.Rect size = Screen.fit(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec), width, height);
            setMeasuredDimension(size.width, size.height);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (session == null || !playing) return true;
            Xna current = session.game;
            int device = event.getDeviceId(), action = event.getActionMasked();
            if (action == MotionEvent.ACTION_CANCEL) {
                current.touches.cancel(device);
                return true;
            }
            // A single multi-pointer event must not straddle two TouchPanel snapshots.
            synchronized (current.touches) {
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int state = Touches.MOVED;
                    if (i == event.getActionIndex()) {
                        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)
                            state = Touches.PRESSED;
                        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                            state = Touches.RELEASED;
                    }
                    current.touches.event(device, event.getPointerId(i), state,
                            Screen.coordinate(event.getX(i), getWidth(), current.screen.width),
                            Screen.coordinate(event.getY(i), getHeight(), current.screen.height));
                }
            }
            return true;
        }
    }

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            PlayerSession current = session;
            if (!playing || current == null) return;
            try {
                current.advance(System.nanoTime());
                if (current.game.exited) {
                    runOnUiThread(Player.this::finish);
                    return;
                }
                if (playing) worker.postDelayed(this, current.delayMillis(System.nanoTime()));
            } catch (IOException | RuntimeException error) { report(error); }
        }
    };

    @Override public boolean isPlaying() { return playing; }

    @Override public boolean present(Screen screen) {
        if (!playing) return false;
        if (bitmap == null) bitmap = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(screen.pixels, 0, screen.width, 0, 0, screen.width, screen.height);
        // A pause can arrive during the copy. Once locked, the canvas must be posted.
        if (!playing) return false;
        SurfaceHolder holder = display.getHolder();
        Canvas canvas = holder.lockCanvas();
        if (canvas == null) return false;
        try {
            canvas.drawBitmap(bitmap, null, new Rect(0, 0, canvas.getWidth(), canvas.getHeight()), null);
        } finally { holder.unlockCanvasAndPost(canvas); }
        return true;
    }

    @Override public PlayerSession.Voice start(Xap.Sound effect) {
        if (!playing) return null;
        AudioTrack sound = null;
        try {
            sound = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(effect.rate)
                            .setChannelMask(effect.channels == 1 ? AudioFormat.CHANNEL_OUT_MONO :
                                    AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(effect.samples.length * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC).build();
            if (sound.write(effect.samples, 0, effect.samples.length) == effect.samples.length && playing) {
                sound.play();
                return new Track(sound, effect.samples.length / effect.channels);
            }
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException error) {
            Log.w("AbyssXNA", "Cannot play XNA effect", error);
        }
        if (sound != null) sound.release();
        return null;
    }

    private static final class Track implements PlayerSession.Voice {
        private final AudioTrack sound;
        private final int frames;

        Track(AudioTrack sound, int frames) {
            this.sound = sound;
            this.frames = frames;
        }

        @Override public boolean finished() {
            return sound.getPlayState() == AudioTrack.PLAYSTATE_STOPPED || sound.getPlaybackHeadPosition() >= frames;
        }

        @Override public void release() { sound.release(); }
    }

    private void sync() {
        boolean active = resumed && hasWindowFocus() && !isFinishing() && !isDestroyed();
        if (active && pendingGame != null && saveDialog == null) {
            saveDialog = new AlertDialog.Builder(this)
                    .setTitle("Separate saves")
                    .setMessage("This player can't load your WPR saves. Use WPR to resume your progress. " +
                            "Starting here leaves your WPR data intact.")
                    .setPositiveButton("Start separately", (dialog, which) -> chooseSave(dialog, true))
                    .setNegativeButton("Cancel", (dialog, which) -> chooseSave(dialog, false))
                    .setOnCancelListener(dialog -> chooseSave(dialog, false))
                    .show();
        }
        boolean run = active && surfaceReady && session != null;
        if (playing == run) return;
        playing = run;
        if (run) {
            session.resume(System.nanoTime());
            worker.post(() -> {
                worker.removeCallbacks(loop);
                loop.run();
            });
        } else {
            worker.removeCallbacks(loop);
            try { session.pause(); }
            catch (IOException error) { report(error); }
        }
    }

    private void report(Exception error) {
        Log.e("AbyssXNA", "Cannot run portable XNA game", error);
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            String message = error instanceof IOException || error instanceof IllegalArgumentException ?
                    error.getMessage() : null;
            Toast.makeText(this, message != null ? message : "Unsupported Windows Phone game", Toast.LENGTH_LONG).show();
            finish();
        });
    }

    @Override public void surfaceCreated(SurfaceHolder holder) { surfaceReady = true; sync(); }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { surfaceReady = false; sync(); }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); sync(); }
    @Override protected void onResume() { super.onResume(); resumed = true; sync(); }
    @Override protected void onPause() {
        resumed = false;
        dismissSaveDialog();
        sync();
        super.onPause();
    }

    private void closeGame(PlayerSession current) {
        try { current.close(); }
        catch (IOException error) { Log.e("AbyssXNA", "Cannot close XNA game", error); }
    }

    @Override protected void onDestroy() {
        playing = false;
        dismissSaveDialog();
        thread.quitSafely();
        if (session != null) closeGame(session);
        super.onDestroy();
    }
}
