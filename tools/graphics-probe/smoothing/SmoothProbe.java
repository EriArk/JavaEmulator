/* SPDX-License-Identifier: GPL-3.0-only */
import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import javax.microedition.lcdui.ViewHandler;
import javax.microedition.lcdui.graphics.EnhancementPipeline;
import javax.microedition.lcdui.graphics.PresentationFence;
import javax.microedition.lcdui.graphics.ShaderProgram;
import javax.microedition.lcdui.graphics.System;
import javax.microedition.util.ContextHolder;
import ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard;
import static android.opengl.GLES20.*;

/** Host fields for the production Canvas renderer methods inserted by prepare.py. */
public final class SmoothProbe {
    private static final int SIZE = 32;
    private static final String TAG = "SmoothProbe";
    interface GL10 {}
    interface MicroActivity { void picturePreviewFailed(); }
    static final class Color {
        static int red(int c) { return 0; }
        static int green(int c) { return 0; }
        static int blue(int c) { return 0; }
    }
    static final class Canvas { static int backgroundColor; }
    private final SmoothProbe mView = this;
    private final Runnable interpolationTick = () -> {};
    private void removeCallbacks(Runnable r) {}
    private void postOnAnimation(Runnable r) {}
    private final Object bufferLock = new Object(), shaderFilter = null;
    private final Bitmap offscreenCopy = new Bitmap();
    private final int[] bgTextureId = new int[1];
    private final ShaderProgram program = new ShaderProgram(null);
    private final FloatBuffer vbo = quad(), enhancedVbo = quad();
    private final InterpolationLoadGuard interpolationLoad = new InterpolationLoadGuard();
    private final AtomicBoolean historyDirty = new AtomicBoolean();
    private final AtomicLong presentedFrames = new AtomicLong();
    private final long refreshPeriod = InterpolationLoadGuard.refreshPeriod(60);
    private PresentationFence presentationFence;
    private EnhancementPipeline enhancements;
    private long frameSerial = 1, frameReadyNanos, countedSerial;
    private int clearColor, textureWidth, textureHeight, retroShader, fsrSharpness = 50;
    private int displayWidth = SIZE, displayHeight = SIZE, viewportWidth = SIZE, viewportHeight = SIZE;
    private int outputWidth = SIZE, outputHeight = SIZE;
    private boolean enhancementFailed, fsrEnabled, interpolationEnabled, filter, showFps, running;
    private boolean displayVisible = true, geometryDirty = true, filterDirty = true;

    // Canvas.GLRenderer methods

    private static FloatBuffer quad() {
        return ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .put(new float[]{-1,-1,0,1, -1,1,0,0, 1,-1,1,1, 1,1,1,0});
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static int state(int name) {
        int[] value = new int[1];
        glGetIntegerv(name, value, 0);
        return value[0];
    }

    private byte[] draw(boolean smooth) {
        filter = smooth;
        updateFilter();
        int defaultProgram = state(GL_CURRENT_PROGRAM);
        onDrawFrame(null);
        check((enhancements != null) == (interpolationEnabled || fsrEnabled), "Wrong draw path");
        check(state(GL_CURRENT_PROGRAM) == defaultProgram, "Canvas program was not restored");
        check(state(GL_ACTIVE_TEXTURE) == GL_TEXTURE0, "Wrong active unit");
        int bound = state(GL_TEXTURE_BINDING_2D);
        check(bound != 0 && (bound == bgTextureId[0]) == (enhancements == null), "Wrong texture");
        int[] value = new int[1];
        for (int parameter : new int[]{GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER}) {
            glGetTexParameteriv(GL_TEXTURE_2D, parameter, value, 0);
            int expected = enhancements == null && smooth ? GL_LINEAR : GL_NEAREST;
            check(value[0] == expected, "Unexpected filter after draw " + value[0]);
        }
        ByteBuffer pixels = ByteBuffer.allocateDirect(displayWidth * displayHeight * 4);
        glReadPixels(0, 0, displayWidth, displayHeight, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        check(glGetError() == GL_NO_ERROR, "GLES readback failed");
        byte[] rgba = new byte[pixels.capacity()];
        pixels.get(rgba);
        return rgba;
    }

    private byte[] nearest, linear;
    private int failures;

    private void compare(String label, boolean animating) {
        byte[] sharp = draw(false), smooth = draw(true), restored = draw(false);
        check((enhancements != null && enhancements.animating()) == animating, label + " motion phase");
        int mixed = 0;
        for (int i = 0; i < smooth.length; i += 4) {
            if (smooth[i] != 0 && smooth[i] != -1) mixed++;
        }
        if (nearest == null) {
            nearest = sharp;
            linear = smooth;
            for (int i = 0; i < sharp.length; i += 4) {
                int x = i / 4 % SIZE, y = i / 4 / SIZE;
                int expected = ((x / 4 + y / 4) & 1) == 0 ? 255 : 0;
                check((sharp[i] & 255) == expected, "Unexpected checkerboard");
            }
            check(mixed == 1008, "Expected bilinear edges in plain Smooth");
        }
        check(Arrays.equals(nearest, sharp) && Arrays.equals(sharp, restored), label + " nearest/restore");
        boolean match = Arrays.equals(linear, smooth);
        java.lang.System.out.println(label + " mixed=" + mixed + " matches plain Smooth=" + match);
        if (!match) failures++;
    }

    private void run() {
        initTex();
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            offscreenCopy.pixels.putInt(((x + y) & 1) == 0 ? 0xff : 0xffffffff);
        }
        offscreenCopy.pixels.rewind();
        compare("plain", false);
        interpolationEnabled = true;
        compare("first/cached", false);
        frameSerial++;
        frameReadyNanos = 50_000_000;
        System.now = 75_000_000;
        compare("midpoint", true);
        PresentationFence.late = true;
        compare("skipped", false);
        interpolationEnabled = false;
        compare("plain again", false);
        displayWidth = displayHeight = viewportWidth = viewportHeight = outputWidth = outputHeight = 4;
        byte[] smallSharp = draw(false), smallSmooth = draw(true);
        check(!Arrays.equals(smallSharp, smallSmooth), "Minification control");
        interpolationEnabled = true;
        check(Arrays.equals(smallSharp, draw(false)), "Nearest minification changed");
        boolean minified = Arrays.equals(smallSmooth, draw(true));
        if (!minified) failures++;
        fsrEnabled = true; // No upscaling or sharpening at 4x4. Smooth must still be excluded.
        check(Arrays.equals(smallSharp, draw(true)), "Unexpected smoothing with FSR");
        java.lang.System.out.println("Minification matches plain Smooth=" + minified + ", FSR guard passed");
        enhancements.close();
        check(failures == 0, failures + " Smooth comparisons failed");
    }

    public static void main(String[] args) {
        java.lang.System.load(args[0]);
        open(SIZE);
        try {
            String renderer = glGetString(GL_RENDERER);
            java.lang.System.out.println(renderer + " / " + glGetString(GL_VERSION));
            check(renderer.contains("softpipe") || renderer.contains("llvmpipe"), "Software Mesa required");
            new SmoothProbe().run();
        } finally {
            close();
        }
    }
}
