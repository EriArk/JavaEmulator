/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.iphone;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceHolder;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLSurface;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class IphoneActivity extends SDLActivity {
    private File game;
    private SDLSurface surface;
    private Bitmap capture;
    private int[] completedFrame;
    private final FrameCache frames = new FrameCache();
    private boolean legacyDisplay;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean ready, closing;
    private int directFingers;
    private int width = 320, height = 480;
    private float x, y;
    private boolean left, right, up, down, pressed, cursor;
    private long lastFrame;
    private static native long presentations();
    private static native long surfaceSwaps();

    private long displaySerial() {
        if (!legacyDisplay) {
            try {
                return surfaceSwaps();
            } catch (UnsatisfiedLinkError legacyCore) {
                legacyDisplay = true;
            }
        }
        return 0; // Historical platform bundles have no swap counter.
    }

    @Override protected long presentedFrames() { return presentations(); }
    private static native void pauseGuest(boolean value);
    private static native void wakeForQuit();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this) || mBrokenLibraries) return;
        try {
            String id = getIntent().getStringExtra("installed");
            IphoneLibrary library = new IphoneLibrary();
            File dir = library.installed(this,id);
            Properties meta = library.metadata(dir);
            game = new File(dir,"game.ipa");
            File data = new File(StoragePaths.library(this),"iphone/data/" + id);
            Files.createDirectories(data.toPath());
            nativeSetenv("ABYSSME_IPHONE_DATA", data.getAbsolutePath());
            if (meta.getProperty("orientation","").contains("Landscape")) { width = 480; height = 320; }
            x = width / 2f; y = height / 2f;
            completedFrame = new int[width * height];
            capture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            prepareSession(new File(Config.getConfigsDir(),"iphone-" + id));
            ready = true;
            sessionStarted(meta.getProperty("title"));
        } catch (IOException | RuntimeException e) { fail(e.toString()); }
    }
    @Override protected String[] getLibraries() { return new String[]{"SDL2","touchHLE"}; }
    @Override protected String[] getArguments() { return new String[]{game.getAbsolutePath()}; }
    @Override protected SDLSurface createSDLSurface(Context c) {
        surface = new SDLSurface(c);
        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) { frames.invalidate(false); }
            @Override public void surfaceDestroyed(SurfaceHolder holder) { frames.invalidate(false); }
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
                frames.invalidate(false);
            }
        });
        return surface;
    }
    @Override protected View guestSurface() { return mLayout; }
    @Override public void setOrientationBis(int w,int h,boolean resizable,String hint) {
        // SDL's hint follows UIKit even when the IPA has no orientation metadata.
        // Only resize the guest surface. Android rotation belongs to the game profile.
        boolean landscape = hint != null && hint.contains("Landscape");
        boolean portrait = hint != null && hint.contains("Portrait");
        if (landscape == portrait) return;
        ui.post(() -> {
            if (!ready || closing || landscape == (width > height)) return;
            int newWidth = landscape ? 480 : 320, newHeight = landscape ? 320 : 480;
            x = x * newWidth / width;
            y = y * newHeight / height;
            width = newWidth;
            height = newHeight;
            frames.invalidate(true);
            capture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            android.view.ViewGroup.LayoutParams layout = mLayout.getLayoutParams();
            layout.width = width;
            layout.height = height;
            mLayout.setLayoutParams(layout);
        });
    }
    @Override protected int framebufferGeometry() {
        return (width << 16) | height;
    }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected boolean multiTouch() { return true; }
    @Override protected boolean useTouchHistory() { return true; }
    @Override protected void guestTouch(int id, int action, float px, float py) {
        if (!ready || closing) return;
        if (id >= 0 && id < 32) {
            int bit = 1 << id;
            if (action == MotionEvent.ACTION_DOWN) directFingers |= bit;
            else if ((directFingers & bit) == 0) return;
            if (action == MotionEvent.ACTION_UP) {
                directFingers &= ~bit;
                // SDL2 reports the last motion position on release. Supply the
                // actual endpoint first. SDL drops unchanged moves, but would
                // turn a move for an unknown finger into a new press.
                touch(id, MotionEvent.ACTION_MOVE, px, py);
            }
        }
        cursor = false;
        touch(id,action,px,py);
    }
    private void touch(int id,int action,float px,float py) {
        if (ready) SDLActivity.onNativeTouch(1,id,action,px / width,py / height,action == MotionEvent.ACTION_UP ? 0f : 1f);
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int key) { button(key,true); }
            public void release(int key) { button(key,false); }
            public void repeat(int key) {}
        };
    }
    private void button(int key,boolean active) {
        cursor = true;
        switch (key) {
            case KEY_UP: up = active; break;
            case KEY_DOWN: down = active; break;
            case KEY_LEFT: left = active; break;
            case KEY_RIGHT: right = active; break;
            case KEY_FIRE:
                if (pressed != active) {
                    pressed = active;
                    touch(64,active ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP,x,y);
                }
                break;
        }
    }
    private void moveCursor() {
        long now = SystemClock.uptimeMillis();
        float step = Math.min(50, now - lastFrame) * .22f;
        lastFrame = now;
        int dx = (right ? 1 : 0) - (left ? 1 : 0), dy = (down ? 1 : 0) - (up ? 1 : 0);
        if (dx == 0 && dy == 0) return;
        x = Math.max(0,Math.min(width-1,x + dx * step));
        y = Math.max(0,Math.min(height-1,y + dy * step));
        if (pressed) touch(64,MotionEvent.ACTION_MOVE,x,y);
    }
    @Override protected boolean frame(int[] pixels) {
        moveCursor();
        if (!closing && surface.getWidth() == width && surface.getHeight() == height
                && surface.getHolder().getSurface().isValid() && frames.begin(displaySerial())) {
            Bitmap target = capture;
            try {
                PixelCopy.request(surface, target, status -> {
                    if (frames.complete(status == PixelCopy.SUCCESS && target == capture && !closing)) {
                        target.getPixels(completedFrame, 0, width, 0, 0, width, height);
                    }
                }, ui);
            } catch (IllegalArgumentException lostSurface) {
                // The producer may disappear after isValid() but before the request.
                frames.complete(false);
            }
        }
        if (!frames.draw(cursor ? (int)y * width + (int)x : -1)) return false;
        System.arraycopy(completedFrame, 0, pixels, 0, pixels.length);
        if (cursor) {
            int cx = (int)x, cy = (int)y;
            for (int i=-6; i<=6; i++) {
                int color = Math.abs(i) < 4 ? 0xffffffff : 0xff202020;
                if (cx+i>=0 && cx+i<width) pixels[cy*width+cx+i] = color;
                if (cy+i>=0 && cy+i<height) pixels[(cy+i)*width+cx] = color;
            }
        }
        return true;
    }
    // Only the UI thread calls these methods. Keep the last good frame
    // visible until the replacement is ready, except across a resize.
    static final class FrameCache {
        private long captured, requested;
        private boolean copying, hasFrame, dirty;
        private int generation, requestGeneration, lastCursor;

        void invalidate(boolean resize) {
            generation++;
            captured = 0;
            if (resize) hasFrame = dirty = false;
        }

        boolean begin(long swaps) {
            if (copying || (swaps != 0 && captured == swaps)) return false;
            requested = swaps;
            requestGeneration = generation;
            copying = true;
            return true;
        }

        boolean complete(boolean success) {
            copying = false;
            if (!success || generation != requestGeneration) return false;
            // A swap during PixelCopy still requires another copy. Never
            // acknowledge a newer serial than the one we requested.
            captured = requested;
            hasFrame = dirty = true;
            return true;
        }

        boolean draw(int cursorPosition) {
            if (!hasFrame || (!dirty && lastCursor == cursorPosition)) return false;
            lastCursor = cursorPosition;
            dirty = false;
            return true;
        }
    }

    @Override protected void pauseCore(boolean paused) { if (ready && !closing) pauseGuest(paused); }
    private static native void setGuestSpeed(int percent);
    @Override protected void setSpeed(int percent) { setGuestSpeed(percent); }
    @Override protected boolean exited() { return false; }
    @Override protected void stopCore() {
        if (!ready || closing) return;
        closing = true;
        try {
            wakeForQuit();
        } catch (UnsatisfiedLinkError legacyCore) {
            // The historical platform bundle predates separate audio suspension.
            pauseGuest(false);
        }
    }
    @Override public void onDestroy() {
        // SDL waits for its thread before calling HandheldActivity.onDestroy().
        stopCore();
        super.onDestroy();
        ready = false;
    }
}
