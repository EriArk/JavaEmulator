/*
 * Copyright 2012 Kulikov Dmitriy
 * Copyright 2017-2022 Nikita Shakarun
 * Copyright 2018-2022 Yriy Kharchenko
 * Copyright 2023 Arman Jussupgaliyev
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package javax.microedition.lcdui;

import static android.opengl.GLES20.*;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import javax.microedition.lcdui.commands.AbstractSoftKeysBar;
import javax.microedition.lcdui.event.CanvasEvent;
import javax.microedition.lcdui.event.Event;
import javax.microedition.lcdui.event.EventFilter;
import javax.microedition.lcdui.graphics.CanvasView;
import javax.microedition.lcdui.graphics.CanvasWrapper;
import javax.microedition.lcdui.graphics.GlesView;
import javax.microedition.lcdui.graphics.ShaderProgram;
import javax.microedition.lcdui.graphics.ScreenRotation;
import javax.microedition.lcdui.keyboard.KeyMapper;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import javax.microedition.lcdui.overlay.Layer;
import javax.microedition.lcdui.overlay.Overlay;
import javax.microedition.lcdui.overlay.OverlayView;
import javax.microedition.shell.MicroActivity;
import javax.microedition.util.ContextHolder;

import io.reactivex.Single;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ShaderInfo;

@SuppressWarnings({"WeakerAccess", "unused"})
public abstract class Canvas extends Displayable {
	private static final String TAG = Canvas.class.getName();

	public static final int KEY_POUND = 35;
	public static final int KEY_STAR = 42;
	public static final int KEY_NUM0 = 48;
	public static final int KEY_NUM1 = 49;
	public static final int KEY_NUM2 = 50;
	public static final int KEY_NUM3 = 51;
	public static final int KEY_NUM4 = 52;
	public static final int KEY_NUM5 = 53;
	public static final int KEY_NUM6 = 54;
	public static final int KEY_NUM7 = 55;
	public static final int KEY_NUM8 = 56;
	public static final int KEY_NUM9 = 57;

	public static final int KEY_UP = -1;
	public static final int KEY_DOWN = -2;
	public static final int KEY_LEFT = -3;
	public static final int KEY_RIGHT = -4;
	public static final int KEY_FIRE = -5;
	public static final int KEY_SOFT_LEFT = -6;
	public static final int KEY_SOFT_RIGHT = -7;
	public static final int KEY_CLEAR = -8;
	public static final int KEY_SEND = -10;
	public static final int KEY_END = -11;

	public static final int UP = 1;
	public static final int LEFT = 2;
	public static final int RIGHT = 5;
	public static final int DOWN = 6;
	public static final int FIRE = 8;
	public static final int GAME_A = 9;
	public static final int GAME_B = 10;
	public static final int GAME_C = 11;
	public static final int GAME_D = 12;

	private static final float FULLSCREEN_HEIGHT_RATIO = 0.85f;
	private static final float GAMEPAD_AXIS_DEADZONE = 0.35f;

	private static boolean filter;
	private static boolean touchInput;
	private static int graphicsMode;
	private static ShaderInfo shaderFilter;
	private static boolean parallelRedraw;
	private static boolean forceFullscreen;
	private static volatile boolean showFps;
	private static volatile int backgroundColor;
	private static int scaleRatio;
	private static volatile int fpsLimit;
	private static boolean screenshotRawMode;
	private static int scaleType;
	private static int screenGravity;
	private static int screenRotation;
	private volatile int drawRotation;

	private final Object bufferLock = new Object();
	private final Object surfaceLock = new Object();
	private final PaintEvent paintEvent = new PaintEvent();
	private final SoftBar softBar = new SoftBar();
	private final CanvasWrapper canvasWrapper = new CanvasWrapper(filter);
	private final RectF virtualScreen = new RectF();

	protected int width, height;
	protected int maxHeight;
	private LinearLayout layout;
	private SurfaceView innerView;
	private FrameLayout surfaceFrame;
	private volatile FrameLayout guestLayer;
	private final java.util.ArrayList<View> guestViews = new java.util.ArrayList<>();
	private ViewCallbacks viewCallbacks;
	private Surface surface;
	private GLRenderer renderer;
	private int displayWidth;
	private int displayHeight;
	private boolean fullscreen;
	private volatile boolean visible;
	private volatile boolean displayVisible;
	private volatile boolean sizeChangedCalled;
	private volatile int keypadInset;
	private int notifiedWidth, notifiedHeight;
	private Image offscreen;
	private Image offscreenCopy;
	private long frameSerial;
	private long frameReadyNanos = System.nanoTime();
	private static volatile boolean fsrEnabled, interpolationEnabled;
	private static volatile int fsrSharpness = 50;
	private static volatile int retroShader;
	public static void setEnhancements(boolean fsr, boolean interpolation, int sharpness) {
		setEnhancements(fsr, interpolation, sharpness, 0);
	}
	public static void setEnhancements(boolean fsr, boolean interpolation, int sharpness, int retro) {
		retroShader = (retro == 1 || retro == 2) ? retro : 0;
		fsrEnabled = fsr && retroShader == 0;
		interpolationEnabled = interpolation && retroShader == 0;
		fsrSharpness = Math.max(0, Math.min(100, sharpness));
	}
	private int onX, onY, onWidth, onHeight;
	private static volatile int lcdMode, lcdIntensity;
	private final RectF lcdClip = new RectF();
	private final ru.playsoftware.j2meloader.ui.LcdEffect lcdEffect = new ru.playsoftware.j2meloader.ui.LcdEffect();
	private final Layer lcdLayer = g -> {
		int save = g.getCanvas().save();
		g.getCanvas().clipRect(lcdClip);
		lcdEffect.draw(g.getCanvas(), virtualScreen, width, height, drawRotation,
				retroShader == 0 || graphicsMode != 1 || shaderFilter != null ? lcdMode : 0, lcdIntensity);
		g.getCanvas().restoreToCount(save);
	};
	public static void setScreenEffect(int mode, int intensity) { lcdMode = mode; lcdIntensity = intensity; }
	private final FramePacer framePacer = new FramePacer(() -> fpsLimit);
	private FramePresenter framePresenter;
	private Overlay overlay;
	private final java.util.concurrent.atomic.AtomicLong presentedFrames = new java.util.concurrent.atomic.AtomicLong();

	public long presentedFrames() { return presentedFrames.get(); }
	private boolean skipLeftSoft;
	private boolean skipRightSoft;
	private final int[][] lastPointerPos = new int[32][2];
	private final boolean[] gamePointers = new boolean[32];

	protected Canvas() {
		this(forceFullscreen);
	}

	protected Canvas(boolean fullscreen) {
		this.fullscreen = fullscreen;
		super.softBar = softBar;
		if (graphicsMode == 1) {
			renderer = new GLRenderer();
		}
		if (parallelRedraw) {
			Handler uiHandler = new Handler(Looper.getMainLooper());
			framePresenter = new FramePresenter(uiHandler::post, this::repaintScreen);
		}
		displayWidth = ContextHolder.getDisplayWidth();
		displayHeight = ContextHolder.getDisplayHeight();
		updateSize();
	}

	public static void setShaderFilter(ShaderInfo shader) {
		Canvas.shaderFilter = shader;
	}

	public static void setScale(int screenGravity, int scaleType, int scaleRatio) {
		Canvas.screenGravity = screenGravity;
		Canvas.scaleType = scaleType;
		Canvas.scaleRatio = scaleRatio;
	}

	public static void setBackgroundColor(int color) {
		backgroundColor = color | 0xFF000000;
	}

	public static void setScreenRotation(int degrees) {
		screenRotation = ScreenRotation.normalize(degrees);
	}

	public static void setFilterBitmap(boolean filter) {
		Canvas.filter = filter;
	}

	public void updateRenderingSettings() {
		ContextHolder.getActivity().binding.overlayView.postInvalidate();
		canvasWrapper.setFilterBitmap(filter);
		if (renderer != null) {
			renderer.updateFilter();
		}
		requestFlushToScreen();
	}

	public static void setHasTouchInput(boolean touchInput) {
		Canvas.touchInput = touchInput;
	}

	public static void setGraphicsMode(int mode, boolean parallel) {
		Canvas.graphicsMode = mode;
		Canvas.parallelRedraw = (mode == 0 || mode == 3) && parallel;
	}

	public static void setForceFullscreen(boolean forceFullscreen) {
		Canvas.forceFullscreen = forceFullscreen;
	}

	public static void setShowFps(boolean showFps) {
		Canvas.showFps = showFps;
	}

	public static void setLimitFps(int fpsLimit) {
		if (fpsLimit == 0 && (graphicsMode == 1 || graphicsMode == 2)) {
			// hack for async redraw
			fpsLimit = 1000;
		}
		Canvas.fpsLimit = fpsLimit;
	}

	public static void setScreenshotRawMode(boolean enable) {
		screenshotRawMode = enable;
	}

	public int getKeyCode(int gameAction) {
		int res = KeyMapper.getKeyCode(gameAction);
		if (res != Integer.MAX_VALUE) {
			return res;
		} else {
			throw new IllegalArgumentException("unknown game action " + gameAction);
		}
	}

	public int getGameAction(int keyCode) {
		return KeyMapper.getGameAction(keyCode);
	}

	public String getKeyName(int keyCode) {
		String res = KeyMapper.getKeyName(keyCode);
		if (res != null) {
			return res;
		} else {
			throw new IllegalArgumentException("unknown keycode " + keyCode);
		}
	}

    private volatile int ezplusKeyState;

    public final int getEzplusKeyState() {
        return ezplusKeyState;
    }

    protected final synchronized void updateEzplusKey(int key, boolean down) {
        int bit;
        switch (key) {
            case KEY_STAR: bit = 10; break;
            case KEY_POUND: bit = 11; break;
            case KEY_UP: bit = 12; break;
            case KEY_LEFT: bit = 13; break;
            case KEY_RIGHT: bit = 14; break;
            case KEY_DOWN: bit = 15; break;
            case KEY_FIRE: bit = 16; break;
            case KEY_SOFT_LEFT: bit = 17; break;
            case KEY_SOFT_RIGHT: bit = 18; break;
            case KEY_CLEAR: bit = 24; break;
            default:
                if (key < KEY_NUM0 || key > KEY_NUM9) return;
                bit = key - KEY_NUM0;
        }
        if (down) ezplusKeyState |= 1 << bit;
        else ezplusKeyState &= ~(1 << bit);
    }

    public void postKeyPressed(int keyCode) {
        updateEzplusKey(keyCode, true);
		if (gestureKey(keyCode, CanvasEvent.KEY_PRESSED)) return;
		if (keyCode == KEY_SOFT_LEFT && softBar.fireLeftSoft()) {
			skipLeftSoft = true;
			return;
		} else if (keyCode == KEY_SOFT_RIGHT && softBar.fireRightSoft()) {
			skipRightSoft = true;
			return;
		}
		Display.postEvent(CanvasEvent.getInstance(this,
				CanvasEvent.KEY_PRESSED,
				KeyMapper.convertKeyCode(keyCode)));
	}

	public void postKeyReleased(int keyCode) {
        updateEzplusKey(keyCode, false);
		if (gestureKey(keyCode, CanvasEvent.KEY_RELEASED)) return;
		if (keyCode == KEY_SOFT_LEFT && skipLeftSoft) {
			skipLeftSoft = false;
			return;
		} else if (keyCode == KEY_SOFT_RIGHT && skipRightSoft) {
			skipRightSoft = false;
			return;
		}
		Display.postEvent(CanvasEvent.getInstance(this,
				CanvasEvent.KEY_RELEASED,
				KeyMapper.convertKeyCode(keyCode)));
	}

	public void postKeyRepeated(int keyCode) {
		if (gestureKey(keyCode, CanvasEvent.KEY_REPEATED)) return;
		if (keyCode == KEY_SOFT_LEFT && skipLeftSoft) {
			return;
		} else if (keyCode == KEY_SOFT_RIGHT && skipRightSoft) {
			return;
		}
		Display.postEvent(CanvasEvent.getInstance(this,
				CanvasEvent.KEY_REPEATED,
				KeyMapper.convertKeyCode(keyCode)));
	}

	public void doShowNotify() {
		if (!displayVisible || visible) return;
		framePacer.reset();
		dispatchSizeChanged();
		if (!displayVisible) return;
		visible = true;
		try { showNotify(); }
		finally { repaintInternal(); }
	}

	/** Deliver the current size on the guest event thread, not stale queued dimensions. */
	public final void dispatchSizeChanged() {
		if (!displayVisible) return;
		int w = width, h = getHeight();
		if (sizeChangedCalled && notifiedWidth == w && notifiedHeight == h) return;
		notifiedWidth = w;
		notifiedHeight = h;
		sizeChangedCalled = true;
		try { doSizeChanged(w, h); }
		catch (Exception e) { Log.e(TAG, "sizeChanged: ", e); }
	}

	public void doHideNotify() {
		if (displayVisible || !visible) return;
		framePacer.reset();
		visible = false;
        ezplusKeyState = 0;
		if (gestureInput != null) gestureInput.cancel();
		hideNotify();
	}

	@Override
	public boolean isShown() {
		return displayVisible && visible;
	}

	void setDisplayVisible(boolean value) {
		displayVisible = value;
		if (renderer != null) renderer.invalidateHistory();
		Display.getEventQueue().postEventQueued(CanvasEvent.getInstance(this,
				value ? CanvasEvent.SHOW_NOTIFY : CanvasEvent.HIDE_NOTIFY));
	}

	public void onDraw(android.graphics.Canvas canvas) {
		if (graphicsMode != 2) return; // Fix for Android Pie
		CanvasWrapper g = canvasWrapper;
		g.bind(canvas);
		g.clear(backgroundColor);
		synchronized (bufferLock) {
			offscreenCopy.getBitmap().prepareToDraw();
			g.drawImage(offscreenCopy, virtualScreen, drawRotation);
		}
		if (showFps) presentedFrames.incrementAndGet();
	}

    private int controllerFingers;
    public Bitmap controllerZoneFrame() {
        synchronized (bufferLock) {
            if (offscreenCopy == null || width <= 0 || height <= 0) return null;
            Bitmap frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            new android.graphics.Canvas(frame).drawBitmap(offscreenCopy.getBitmap(), 0, 0, null);
            return frame;
        }
    }
    public int controllerContacts() {
        if (!hasPointerEvents()) return 0;
        for (boolean down : gamePointers) if (down) return 0;
        return Display.isMultiTouchSupported() ? 8 : 1;
    }
    public void controllerPointer(int slot, int action, int x, int y) {
        int phase;
        switch (action) {
            case android.view.MotionEvent.ACTION_DOWN: controllerFingers |= 1 << slot; phase = CanvasEvent.POINTER_PRESSED; break;
            case android.view.MotionEvent.ACTION_UP: controllerFingers &= ~(1 << slot); phase = CanvasEvent.POINTER_RELEASED; break;
            default: phase = CanvasEvent.POINTER_DRAGGED;
        }
        Display.postEvent(CanvasEvent.getInstance(this, phase, slot, x, y, android.os.SystemClock.uptimeMillis()));
    }

	public Single<Bitmap> getScreenShot() {
		if (renderer != null && !screenshotRawMode) {
			return renderer.takeScreenShot();
		}
		return Single.create(emitter -> {
			Bitmap bitmap;
			if (screenshotRawMode) {
				synchronized (bufferLock) {
					// A full-size createBitmap may alias the live game buffer.
					bitmap = Bitmap.createBitmap(offscreenCopy.getWidth(), offscreenCopy.getHeight(), Bitmap.Config.ARGB_8888);
					new android.graphics.Canvas(bitmap).drawBitmap(offscreenCopy.getBitmap(), 0, 0, null);
				}
			} else {
				bitmap = Bitmap.createBitmap(onWidth, onHeight, Bitmap.Config.ARGB_8888);
				// Capturing on a worker must not rebind the live renderer's canvas.
				CanvasWrapper screenshotCanvas = new CanvasWrapper(filter);
				screenshotCanvas.bind(new android.graphics.Canvas(bitmap));
				synchronized (bufferLock) {
					screenshotCanvas.drawImage(offscreenCopy, new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()), drawRotation);
				}
			}
			emitter.onSuccess(bitmap);
		});
	}

	public Single<Bitmap> getScreenShot(ru.playsoftware.j2meloader.util.ScreenshotEffect effect) {
		boolean quarter = !screenshotRawMode && drawRotation % 180 != 0;
		int guestWidth = quarter ? height : width, guestHeight = quarter ? width : height;
		return getScreenShot().map(frame -> {
			try {
				Bitmap output = effect.render(frame, guestWidth, guestHeight);
				if (output != frame) frame.recycle();
				return output;
			} catch (RuntimeException | Error error) { frame.recycle(); throw error; }
		});
	}

	/**
	 * Update the size and position of the virtual screen relative to the real one.
	 */
	public void updateSize() {
		int oldWidth = width, oldHeight = height;
		if (drawRotation != screenRotation) {
			cancelGestureInput();
			for (int p = 0; p < gamePointers.length; p++) {
				if (gamePointers[p]) Display.postEvent(CanvasEvent.getInstance(this,
						CanvasEvent.POINTER_RELEASED, p, lastPointerPos[p][0], lastPointerPos[p][1]));
				gamePointers[p] = false;
			}
			drawRotation = screenRotation;
		}
		/*
		 * We turn the sizes of the virtual screen into the sizes of the visible canvas.
		 *
		 * At the same time, we take into account that one or both virtual sizes can be less
		 * than zero, which means auto-selection of this size so that the resulting canvas
		 * has the same aspect ratio as the actual screen of the device.
		 */
		int scaledDisplayHeight;
		VirtualKeyboard vk = ContextHolder.getVk();
		boolean isPhoneSkin = vk != null && vk.isPhone();
		RectF available = vk != null && vk.isControlsEnabled() && vk.hasTouchDeck()
				? vk.getGameArea(displayWidth, displayHeight) : new RectF(0, 0, displayWidth, displayHeight);
		int scaledDisplayWidth = Math.max(1, (int) available.width());

		// if phone keyboard layout is active, then scale down the virtual screen
		if (isPhoneSkin) {
			float vkHeight = vk.getPhoneKeyboardHeight(displayWidth, displayHeight);
			scaledDisplayHeight = (int) (displayHeight - vkHeight - 1);
		} else {
			scaledDisplayHeight = Math.max(1, (int) available.height());
		}
		if (virtualWidth > 0) {
			if (virtualHeight > 0) {
				/*
				 * the width and height of the canvas are strictly set
				 */
				width = virtualWidth;
				height = virtualHeight;
			} else {
				/*
				 * only the canvas width is set
				 * height is selected by the ratio of the real screen
				 */
				width = virtualWidth;
				height = scaledDisplayHeight * virtualWidth / displayWidth;
			}
		} else {
			if (virtualHeight > 0) {
				/*
				 * only the canvas height is set
				 * width is selected by the ratio of the real screen
				 */
				width = displayWidth * virtualHeight / scaledDisplayHeight;
				height = virtualHeight;
			} else {
				/*
				 * nothing is set - screen-sized canvas
				 */
				width = displayWidth;
				height = scaledDisplayHeight;
			}
		}

		/*
		 * We turn the size of the canvas into the size of the image
		 * that will be displayed on the screen of the device.
		 */
		boolean integerScale = scaleType == ru.playsoftware.j2meloader.ui.PictureScale.INTEGER;
		int scaleRatio = integerScale ? 100 : Canvas.scaleRatio;
		switch (scaleType) {
			case 0:
				// without scaling
				onWidth = width;
				onHeight = height;
				break;
			case 3: // Resolve integer presentation after reserving the native soft-key bar.
			case 1:
				// try to fit in width
				onWidth = scaledDisplayWidth;
				onHeight = height * scaledDisplayWidth / width;
				if (onHeight > scaledDisplayHeight) {
					// if height is too big, then fit in height
					onHeight = scaledDisplayHeight;
					onWidth = width * scaledDisplayHeight / height;
				}
				if (scaleRatio > 100) {
					scaleRatio = 100;
				}
				break;
			case 2:
				// scaling without preserving the aspect ratio:
				// just stretch the picture to full screen
				onWidth = scaledDisplayWidth;
				onHeight = scaledDisplayHeight;
				if (scaleRatio > 100) {
					scaleRatio = 100;
				}
				break;
		}

		onWidth = onWidth * scaleRatio / 100;
		onHeight = onHeight * scaleRatio / 100;

		switch (Canvas.screenGravity) {
			case 0: // left
				onX = 0;
				onY = (scaledDisplayHeight - onHeight) / 2;
				break;
			case 1: // top
				onX = (scaledDisplayWidth - onWidth) / 2;
				onY = 0;
				break;
			case 2: // center
				onX = (scaledDisplayWidth - onWidth) / 2;
				onY = (scaledDisplayHeight - onHeight) / 2;
				break;
			case 3: // right
				onX = scaledDisplayWidth - onWidth;
				onY = (scaledDisplayHeight - onHeight) / 2;
				break;
			case 4: // bottom
				onX = (scaledDisplayWidth - onWidth) / 2;
				onY = scaledDisplayHeight - onHeight;
				break;
		}


		/*
		 * calculate the maximum height
		 */
		onX += (int) available.left;
		onY += (int) available.top;
		maxHeight = height;

		softBar.resize();
		/*
		 * calculate the current height
		 */
		float softBarHeight = softBar.bounds.height();
		if (softBarHeight > 0) {
			float scaleY = (float) onHeight / height;
			height = (int) (height - softBarHeight / scaleY);
			onHeight -= softBarHeight;
		}

		// Rotate presentation only, after determining the MIDlet's unchanged logical size.
		if (ScreenRotation.swapsAxes(drawRotation) || integerScale) {
			int availableHeight = Math.max(1, scaledDisplayHeight - (int) softBarHeight);
			if (integerScale) {
				boolean quarter = ScreenRotation.swapsAxes(drawRotation);
				int sourceW = quarter ? height : width, sourceH = quarter ? width : height;
				float factor = ru.playsoftware.j2meloader.ui.PictureScale.integerFit(
						sourceW, sourceH, scaledDisplayWidth, availableHeight);
				onWidth = Math.max(1, (int)(sourceW * factor));
				onHeight = Math.max(1, (int)(sourceH * factor));
			} else if (scaleType == 0) {
				onWidth = height;
				onHeight = width;
			} else if (scaleType == 2) {
				onWidth = scaledDisplayWidth;
				onHeight = availableHeight;
			} else {
				onWidth = scaledDisplayWidth;
				onHeight = width * scaledDisplayWidth / Math.max(1, height);
				if (onHeight > availableHeight) {
					onHeight = availableHeight;
					onWidth = height * availableHeight / Math.max(1, width);
				}
			}
			onWidth = Math.max(1, onWidth * scaleRatio / 100);
			onHeight = Math.max(1, onHeight * scaleRatio / 100);
			onX = (int) available.left + (screenGravity == 0 ? 0 : screenGravity == 3
					? scaledDisplayWidth - onWidth : (scaledDisplayWidth - onWidth) / 2);
			onY = (int) available.top + (screenGravity == 1 ? 0 : screenGravity == 4
					? availableHeight - onHeight : (availableHeight - onHeight) / 2);
			softBar.resize();
		}

		RectF screen = new RectF(0, 0, displayWidth, displayHeight);
		virtualScreen.set(onX, onY, onX + onWidth, onY + onHeight);
		lcdClip.set(available);
		KeyboardViewport keyboard = ContextHolder.getActivity().getKeyboardViewport();
		if (keyboard != null) keyboard.canvasMoved();
		FrameLayout layer = guestLayer;
		if (layer != null) layer.post(this::positionGuestLayer);
		ContextHolder.getActivity().binding.overlayView.postInvalidate();

		synchronized (bufferLock) {
			if (offscreen == null) {
				offscreen = Image.createImage(width, maxHeight, 0);
				offscreenCopy = Image.createImage(width, maxHeight, 0);
			}
			if (offscreen.getWidth() != width || offscreen.getHeight() != height) {
				offscreen.setSize(width, height);
				offscreenCopy.setSize(width, height);
			}
			if (graphicsMode == 1) {
				float gl = 2.0f * virtualScreen.left / displayWidth - 1.0f;
				float gt = 1.0f - 2.0f * virtualScreen.top / displayHeight;
				float gr = 2.0f * virtualScreen.right / displayWidth - 1.0f;
				float gb = 1.0f - 2.0f * virtualScreen.bottom / displayHeight;
				float th = (float) height / offscreen.getBitmap().getHeight();
				float tw = (float) width / offscreen.getBitmap().getWidth();
				renderer.updateSize(gl, gt, gr, gb, th, tw);
			}
		}
		if (overlay != null) {
			overlay.resize(screen, onX, onY, onX + onWidth, onY + onHeight + softBarHeight);
		}

		if (width != oldWidth || height != oldHeight) {
			if (isShown()) {
				Display.getEventQueue().postEventQueued(CanvasEvent.getInstance(this,
						CanvasEvent.SIZE_CHANGED, width, height));
			}
			repaintInternal();
		} else {
			// Scaling, filtering and host surface changes present the last guest frame.
			// Calling paint() here can overwrite frames submitted through direct-flush APIs.
			requestFlushToScreen();
		}
	}

	/**
	 * Convert the screen coordinates of the pointer into the virtual ones.
	 *
	 * @param x the pointer coordinate on the real screen
	 * @return the corresponding pointer coordinate on the virtual screen
	 */
	private float convertPointerX(float x, float y) {
		float normalized = ScreenRotation.sourceX((x - onX) / onWidth, (y - onY) / onHeight, drawRotation);
		return Math.max(0, Math.min(width - 1, normalized * width));
	}

	/**
	 * Convert the screen coordinates of the pointer into the virtual ones.
	 *
	 * @param y the pointer coordinate on the real screen
	 * @return the corresponding pointer coordinate on the virtual screen
	 */
	private float convertPointerY(float x, float y) {
		float normalized = ScreenRotation.sourceY((x - onX) / onWidth, (y - onY) / onHeight, drawRotation);
		return Math.max(0, Math.min(height - 1, normalized * height));
	}

	@SuppressLint("ClickableViewAccessibility")
	@Override
	public View getDisplayableView() {
		if (layout == null) {
			layout = (LinearLayout) super.getDisplayableView();
			MicroActivity activity = ContextHolder.getActivity();
			if (graphicsMode == 1) {
				GlesView glesView = new GlesView(activity);
				glesView.setRenderer(renderer);
				glesView.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
				renderer.setView(glesView);
				innerView = glesView;
			} else {
				CanvasView canvasView = new CanvasView(this, activity);
				if (graphicsMode == 2) {
					canvasView.setWillNotDraw(false);
				}
				canvasView.getHolder().setFormat(PixelFormat.RGBA_8888);
				innerView = canvasView;
			}
			ViewCallbacks callback = new ViewCallbacks(innerView);
			viewCallbacks = callback;
			innerView.getHolder().addCallback(callback);
			innerView.setOnTouchListener(callback);
			innerView.setOnKeyListener(callback);
			innerView.setOnGenericMotionListener(callback);
			innerView.setFocusableInTouchMode(true);
			surfaceFrame = new FrameLayout(activity);
			surfaceFrame.addView(innerView);
			layout.addView(surfaceFrame, -1, -1);
			for (View item : guestViews) mountGuestView(item);
			innerView.requestFocus();
		}
		return layout;
	}

	void mapWindowOverlap(android.graphics.Rect overlap, int[] location) {
		if (innerView == null || !innerView.isAttachedToWindow()) {
			overlap.setEmpty();
			return;
		}
		innerView.getLocationInWindow(location);
		if (!overlap.intersect(location[0] + (int) lcdClip.left, location[1] + (int) lcdClip.top,
				location[0] + (int) Math.ceil(lcdClip.right), location[1] + (int) Math.ceil(lcdClip.bottom))) {
			overlap.setEmpty();
			return;
		}
		KeyboardViewport.toGuest(overlap, location[0] + onX, location[1] + onY,
				onWidth, onHeight, width, height, drawRotation);
	}

	public void postGuestCallback(Runnable callback) {
		Display.getEventQueue().postEventQueued(javax.microedition.lcdui.event.RunnableEvent.getInstance(callback));
	}

	/** Native guest controls share the game image's coordinate system. UI thread only. */
	public void attachGuestView(View item) {
		if (guestViews.contains(item)) return;
		guestViews.add(item);
		if (surfaceFrame != null) mountGuestView(item);
	}

	private void mountGuestView(View item) {
		if (guestLayer == null) {
			guestLayer = new FrameLayout(surfaceFrame.getContext());
			guestLayer.setPivotX(0);
			guestLayer.setPivotY(0);
			surfaceFrame.addView(guestLayer);
			positionGuestLayer();
		}
		guestLayer.addView(item);
	}

	private void positionGuestLayer() {
		if (guestLayer == null || width <= 0 || height <= 0) return;
		boolean quarter = ScreenRotation.swapsAxes(drawRotation);
		FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) guestLayer.getLayoutParams();
		params.gravity = Gravity.TOP | Gravity.LEFT;
		params.width = width;
		params.height = height;
		guestLayer.setLayoutParams(params);
		guestLayer.setScaleX((float) (quarter ? onHeight : onWidth) / width);
		guestLayer.setScaleY((float) (quarter ? onWidth : onHeight) / height);
		guestLayer.setRotation(drawRotation);
		guestLayer.setTranslationX(onX + (drawRotation == 90 || drawRotation == 180 ? onWidth : 0));
		guestLayer.setTranslationY(onY + (drawRotation == 180 || drawRotation == 270 ? onHeight : 0));
	}

	public void restoreGameInputFocus() {
		if (innerView != null && innerView.isAttachedToWindow()) innerView.requestFocus();
	}

	public void detachGuestView(View item) {
		guestViews.remove(item);
		if (guestLayer == null) return;
		guestLayer.removeView(item);
		if (guestViews.isEmpty()) {
			surfaceFrame.removeView(guestLayer);
			guestLayer = null;
		}
	}

	@Override
	public void clearDisplayableView() {
		// Detach now: the later surfaceDestroyed callback rejects obsolete innerView instances.
		if (viewCallbacks != null) viewCallbacks.releaseSurface();
		viewCallbacks = null;
		if (guestLayer != null) guestLayer.removeAllViews();
		guestLayer = null;
		surfaceFrame = null;
		super.clearDisplayableView();
		layout = null;
		innerView = null;
	}

	public void setFullScreenMode(boolean flag) {
		if (fullscreen == flag) {
			return;
		}
		fullscreen = flag;
		updateSize();
		softBar.notifyChanged();
	}

	public boolean hasPointerEvents() {
		return touchInput;
	}

	public boolean hasPointerMotionEvents() {
		return touchInput;
	}

	public boolean hasRepeatEvents() {
		return true;
	}

	public boolean isDoubleBuffered() {
		return true;
	}

	@Override
	public int getWidth() {
		return width;
	}

	@Override
	public int getHeight() {
		return Math.max(0, height - keypadInset);
	}

	void setKeypadInset(int inset) {
		if (inset == keypadInset) return;
		keypadInset = inset;
		postGuestCallback(this::dispatchSizeChanged);
		repaint();
	}

	protected abstract void paint(Graphics g);

	private Graphics guestPaintTarget;
    protected void paintGuestFrame(Graphics g) {
        guestPaintTarget = g;
        try { paint(g); } finally { guestPaintTarget = null; }
    }

    public void drawGuestMediaImage(Image image, int x, int y, int w, int h) {
        android.graphics.RectF destination = new android.graphics.RectF(x, y, x + w, y + h);
        Graphics target = guestPaintTarget;
        if (target != null) target.getCanvas().drawBitmap(image.getBitmap(), null, destination, null);
        else {
            synchronized (bufferLock) {
                if (offscreenCopy == null) return;
                offscreenCopy.getSingleGraphics().getCanvas().drawBitmap(image.getBitmap(), null, destination, null);
                frameSerial++;
                frameReadyNanos = System.nanoTime();
            }
            requestFlushToScreen();
        }
    }

	protected final void resizeGameBuffer(Image image) {
		image.setSize(width, maxHeight);
	}

	public final void repaint() {
		repaint(0, 0, width, height);
	}

	public final void repaint(int x, int y, int width, int height) {
		if (!isShown()) return;
		limitFps();
		boolean post;
		synchronized (paintEvent) {
			post = paintEvent.invalidateClip(this, x, y, x + width, y + height) && !paintEvent.isPending;
			if (post) {
				paintEvent.isPending = true;
			}
		}
		if (post) {
			Display.postEvent(paintEvent);
		}
	}

	private void repaintInternal() {
		synchronized (paintEvent) {
			paintEvent.invalidateClip(this, 0, 0, width, height);
		}
		Display.getEventQueue().postEventQueued(paintEvent);
	}

	// GameCanvas
	public void flushBuffer(Image image, int x, int y, int width, int height) {
		if (width <= 0 || height <= 0 ||
				x + width < 0 || y + height < 0 ||
				x >= this.width || y >= this.height) {
			return;
		}
		limitFps();
		synchronized (bufferLock) {
			offscreenCopy.getSingleGraphics().flush(image, x, y, width, height);
			frameSerial++;
			frameReadyNanos = System.nanoTime();
		}
		requestFlushToScreen();
	}

	// ExtendedImage
	public void flushBuffer(Image image, int x, int y) {
		limitFps();
		synchronized (bufferLock) {
			image.copyTo(offscreenCopy, x, y);
			frameSerial++;
			frameReadyNanos = System.nanoTime();
		}
		requestFlushToScreen();
	}

	private void limitFps() {
		framePacer.awaitFrame();
	}

	@SuppressLint("NewApi")
	private boolean repaintScreen() {
		Surface surface = this.surface;
		if (surface == null || !surface.isValid()) {
			return true;
		}
		try {
			synchronized (surfaceLock) {
				android.graphics.Canvas canvas = graphicsMode == 3 ?
						surface.lockHardwareCanvas() : surface.lockCanvas(null);
				if (canvas == null) {
					return true;
				}
				CanvasWrapper g = this.canvasWrapper;
				g.bind(canvas);
				g.clear(backgroundColor);
				synchronized (bufferLock) {
					g.drawImage(offscreenCopy, virtualScreen, drawRotation);
				}
				surface.unlockCanvasAndPost(canvas);
			}
			if (showFps) presentedFrames.incrementAndGet();
		} catch (Exception e) {
			Log.w(TAG, "repaintScreen: " + e);
		}
		return true;
	}

	/**
	 * After calling this method, an immediate redraw is guaranteed to occur,
	 * and the calling thread is blocked until it is completed.
	 */
	public final void serviceRepaints() {
		Display.getEventQueue().serviceRepaints(paintEvent);
	}

	protected void showNotify() {
	}

	protected void hideNotify() {
	}

	protected void keyPressed(int keyCode) {
	}

	protected void keyRepeated(int keyCode) {
	}

	protected void keyReleased(int keyCode) {
	}

	/** Optional handset gesture listener. Coordinates are in the MIDlet canvas. */
	public interface GestureInput {
		void pointer(int type, int id, int x, int y, long time);
		void cancel();
		boolean acceptsKey(int key);
		void key(int key, boolean down, long time);
	}

	public volatile GestureInput gestureInput;
	public static volatile boolean nokiaGestureKeys;

	private void cancelGestureInput() {
		GestureInput gestures = gestureInput;
		if (gestures != null) Display.postEvent(javax.microedition.lcdui.event.RunnableEvent.getInstance(gestures::cancel));
	}

	protected final boolean gestureKey(int key, int phase) {
		GestureInput input = gestureInput;
		if (!nokiaGestureKeys || input == null || !input.acceptsKey(key)) return false;
		if (phase != CanvasEvent.KEY_REPEATED) {
			long time = android.os.SystemClock.uptimeMillis();
			Display.postEvent(javax.microedition.lcdui.event.RunnableEvent.getInstance(() -> {
				if (isShown() && gestureInput == input && nokiaGestureKeys)
					input.key(key, phase == CanvasEvent.KEY_PRESSED, time);
			}));
		}
		return true;
	}

	public void pointerPressed(int pointer, float x, float y) {
		if (Display.isMultiTouchSupported()) {
			Display.setPointerNumber(pointer);
			pointerPressed(Math.round(x), Math.round(y));
			Display.resetPointerNumber();
		} else if (pointer == 0) {
			pointerPressed(Math.round(x), Math.round(y));
		}
	}

	public void pointerDragged(int pointer, float x, float y) {
		if (Display.isMultiTouchSupported()) {
			Display.setPointerNumber(pointer);
			pointerDragged(Math.round(x), Math.round(y));
			Display.resetPointerNumber();
		} else if (pointer == 0) {
			pointerDragged(Math.round(x), Math.round(y));
		}
	}

	public void pointerReleased(int pointer, float x, float y) {
		if (Display.isMultiTouchSupported()) {
			Display.setPointerNumber(pointer);
			pointerReleased(Math.round(x), Math.round(y));
			Display.resetPointerNumber();
		} else if (pointer == 0) {
			pointerReleased(Math.round(x), Math.round(y));
		}
	}

	protected void pointerPressed(int x, int y) {
	}

	protected void pointerDragged(int x, int y) {
	}

	protected void pointerReleased(int x, int y) {
	}

	public void doKeyPressed(int keyCode) {
		keyPressed(keyCode);
	}

	public void doKeyRepeated(int keyCode) {
		keyRepeated(keyCode);
	}

	public void doKeyReleased(int keyCode) {
		keyReleased(keyCode);
	}

	private class GLRenderer implements GLSurfaceView.Renderer {
		private final FloatBuffer vbo = ByteBuffer.allocateDirect(8 * 2 * 4)
				.order(ByteOrder.nativeOrder()).asFloatBuffer();
		private GLSurfaceView mView;
		private final int[] bgTextureId = new int[1];
		private ShaderProgram program;
		private int clearColor;
		private volatile boolean geometryDirty = true;
		private volatile boolean filterDirty = true;
		private int textureWidth, textureHeight;
		private int outputWidth, outputHeight, viewportWidth, viewportHeight;
		private javax.microedition.lcdui.graphics.EnhancementPipeline enhancements;
		private boolean enhancementFailed;
		private final ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard interpolationLoad =
				new ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard();
		private javax.microedition.lcdui.graphics.PresentationFence presentationFence;
		private long refreshPeriod = ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard.refreshPeriod(60);
		private long countedSerial = Long.MIN_VALUE;
		private volatile boolean running;
		private final java.util.concurrent.atomic.AtomicBoolean historyDirty = new java.util.concurrent.atomic.AtomicBoolean();
		private final FloatBuffer enhancedVbo = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
		private final Runnable interpolationTick = () -> { if (running && displayVisible) mView.requestRender(); };

		void invalidateHistory() {
			historyDirty.set(true);
			if (mView != null) {
				mView.removeCallbacks(interpolationTick);
				mView.requestRender();
			}
		}

		@Override
		public void onSurfaceCreated(GL10 gl, EGLConfig config) {
			resetInterpolationLoad();
			// All previous GL names belonged to the lost context.
			enhancements = null; enhancementFailed = false;
			countedSerial = Long.MIN_VALUE;
			program = new ShaderProgram(shaderFilter);
			clearColor = 0; // All guest background colors are opaque. Force a refresh on first draw.
			glDisable(GL_BLEND);
			glDisable(GL_DEPTH_TEST);
			glDepthMask(false);
			initTex();
			textureWidth = textureHeight = 0;
			geometryDirty = true;
			filterDirty = true;
			if (shaderFilter != null && shaderFilter.values != null) {
				glUniform4fv(program.uSetting, 1, shaderFilter.values, 0);
			}
		}

		@Override
		public void onSurfaceChanged(GL10 gl, int width, int height) {
			android.view.Display display = mView.getDisplay();
			refreshPeriod = ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard.refreshPeriod(
					display == null ? 60 : display.getRefreshRate());
			glViewport(0, 0, width, height);
			glUniform2f(program.uPixelDelta, 1.0f / width, 1.0f / height);
		}

		@Override
		public void onDrawFrame(GL10 gl) {
			glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
			glViewport(0, 0, displayWidth, displayHeight);
			// A live trial or its rollback can change the letterbox color without recreating this surface.
			int color = Canvas.backgroundColor;
			if (color != clearColor) {
				glClearColor(Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f, 1f);
				clearColor = color;
			}
			glClear(GL_COLOR_BUFFER_BIT);
			if (historyDirty.getAndSet(false) && enhancements != null) enhancements.resetHistory();
			if (shaderFilter == null && !enhancementFailed && (fsrEnabled || interpolationEnabled || retroShader != 0)) {
				try {
					drawEnhancedFrame();
					return;
				} catch (RuntimeException e) {
					android.util.Log.w(TAG, "Enhancements unavailable; using original presentation", e);
					enhancementFailed = true;
					ViewHandler.postEvent(() -> {
						MicroActivity activity = ContextHolder.getActivity();
						if (activity != null) activity.picturePreviewFailed();
						android.widget.Toast.makeText(ContextHolder.getAppContext(),
								"Enhancements unavailable. Original picture restored.", android.widget.Toast.LENGTH_LONG).show();
					});
				}
			}
			resetInterpolationLoad();
			synchronized (bufferLock) {
				// Client-side vertex memory must stay unchanged until GL consumes the draw.
				synchronized (vbo) {
					if (enhancements != null) { enhancements.close(); enhancements = null; geometryDirty = true; }
					if (!fsrEnabled && !interpolationEnabled && retroShader == 0) enhancementFailed = false;
					mView.removeCallbacks(interpolationTick);
					glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); glViewport(0, 0, displayWidth, displayHeight);
					program.use(); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, bgTextureId[0]);
					if (geometryDirty) {
						geometryDirty = false;
						Bitmap bitmap = offscreenCopy.getBitmap();
						program.loadVbo(vbo, bitmap.getWidth(), bitmap.getHeight());
					}
					if (filterDirty) {
						filterDirty = false;
						glBindTexture(GL_TEXTURE_2D, bgTextureId[0]);
						glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter ? GL_LINEAR : GL_NEAREST);
						glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter ? GL_LINEAR : GL_NEAREST);
					}
					Bitmap frame = offscreenCopy.getBitmap();
					if (textureWidth != frame.getWidth() || textureHeight != frame.getHeight()) {
						GLUtils.texImage2D(GL_TEXTURE_2D, 0, frame, 0);
						textureWidth = frame.getWidth(); textureHeight = frame.getHeight();
					} else {
						GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, frame);
					}
					glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
					countGuestFrame(frameSerial);
				}
			}
		}

		private void drawEnhancedFrame() {
			long started = System.nanoTime();
			if (enhancements == null) enhancements = new javax.microedition.lcdui.graphics.EnhancementPipeline();
			int retro = retroShader;
			enhancements.setRetroShader(retro);
			boolean fsr = fsrEnabled && retro == 0, motion = interpolationEnabled && displayVisible && retro == 0;
			boolean allowMotion = true;
			if (motion) {
				if (presentationFence == null) presentationFence = new javax.microedition.lcdui.graphics.PresentationFence();
				allowMotion = interpolationLoad.allow(started, presentationFence.behind(started, refreshPeriod));
			} else resetInterpolationLoad();
			int sharpness = fsrSharpness;
			int w, h, outW, outH, screenW, screenH;
			long serial;
			// Only upload reads the mutable guest pixels. Snapshot geometry for this exact submission.
			synchronized (bufferLock) {
				synchronized (vbo) {
					Bitmap frame = offscreenCopy.getBitmap();
					w = offscreenCopy.getWidth(); h = offscreenCopy.getHeight(); serial = frameSerial;
					outW = outputWidth; outH = outputHeight;
					screenW = viewportWidth; screenH = viewportHeight;
					enhancedVbo.clear();
					float tw = (float) w / frame.getWidth(), th = (float) h / frame.getHeight();
					for (int i = 0; i < 16; i += 4) enhancedVbo.put(vbo.get(i)).put(vbo.get(i+1))
							.put(vbo.get(i+2)/tw).put(vbo.get(i+3)/th);
					enhancements.upload(frame, serial, w, h, motion, frameReadyNanos);
				}
			}
			if (!allowMotion) enhancements.skipInterpolation();
			int texture = enhancements.renderForPresentation(outW, outH, fsr, sharpness);
			glViewport(0, 0, screenW, screenH);
			program.use(); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, texture);
			glUniform1i(program.uTextureUnit, 0);
			program.loadVbo(enhancedVbo, w, h);
			if (!enhancements.presentSharpened(enhancedVbo)) glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
			program.use(); // Surface callbacks update this program's uniforms between draws.
			if (motion) {
				long submitted = System.nanoTime();
				presentationFence.submitted(submitted);
				long finished = System.nanoTime();
				interpolationLoad.submitted(finished, finished - started, refreshPeriod);
			}
			mView.removeCallbacks(interpolationTick);
			if (running && displayVisible && enhancements.animating()) mView.postOnAnimation(interpolationTick);
			countGuestFrame(serial);
		}

		private void resetInterpolationLoad() {
			interpolationLoad.reset();
			if (presentationFence != null) { presentationFence.close(); presentationFence = null; }
		}

		private void countGuestFrame(long serial) {
			if (countedSerial != serial) {
				countedSerial = serial;
				if (showFps) presentedFrames.incrementAndGet();
			}
		}

		private void initTex() {
			glGenTextures(1, bgTextureId, 0);
			glActiveTexture(GL_TEXTURE0);
			glBindTexture(GL_TEXTURE_2D, bgTextureId[0]);
			glTexParameteri(GLES20.GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter ? GL_LINEAR : GL_NEAREST);
			glTexParameteri(GLES20.GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter ? GL_LINEAR : GL_NEAREST);
			glTexParameteri(GLES20.GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			glTexParameteri(GLES20.GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

			// юнит текстуры
			glUniform1i(program.uTextureUnit, 0);
		}

		public void updateFilter() {
			filterDirty = true;
		}

		public void updateSize(float gl, float gt, float gr, float gb, float th, float tw) {
			synchronized (vbo) {
				boolean rotated = Math.floorMod(drawRotation, 180) != 0;
				outputWidth = rotated ? onHeight : onWidth; outputHeight = rotated ? onWidth : onHeight;
				viewportWidth = displayWidth; viewportHeight = displayHeight;
				FloatBuffer vertex_bg = vbo;
				vertex_bg.rewind();
				putVertex(vertex_bg, gl, gt, 0, 0, tw, th);
				putVertex(vertex_bg, gl, gb, 0, 1, tw, th);
				putVertex(vertex_bg, gr, gt, 1, 0, tw, th);
				putVertex(vertex_bg, gr, gb, 1, 1, tw, th);
				geometryDirty = true;
			}
		}

		public void requestRender() {
			mView.requestRender();
		}

		private void putVertex(FloatBuffer buffer, float x, float y, float u, float v, float tw, float th) {
			buffer.put(x).put(y).put(ScreenRotation.sourceX(u, v, drawRotation) * tw)
					.put(ScreenRotation.sourceY(u, v, drawRotation) * th);
		}

		public void setView(GLSurfaceView mView) {
			this.mView = mView;
		}

		public void stop() {
			running = false; mView.removeCallbacks(interpolationTick);
			mView.queueEvent(() -> {
				resetInterpolationLoad();
				if (enhancements != null) enhancements.resetHistory();
			});
			mView.onPause();
		}

		public void start() {
			running = true;
			mView.onResume();
		}

		private Single<Bitmap> takeScreenShot() {
			return Single.<Bitmap>create(emitter -> {
						mView.requestRender();
						mView.queueEvent(() -> {
							if (emitter.isDisposed()) return;
							try {
								if (surface == null || !surface.isValid())
									throw new IllegalStateException("Game surface is unavailable");
								// A queued event can precede the requested draw; swapped buffers are not retained.
								onDrawFrame(null);
								int w = onWidth, h = onHeight;
								ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
								glReadPixels(onX, displayHeight - h - onY, w, h, GL_RGBA, GL_UNSIGNED_BYTE, buf);
								Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
								buf.rewind();
								bitmap.copyPixelsFromBuffer(buf);
								emitter.onSuccess(bitmap);
							} catch (Throwable e) {
								emitter.tryOnError(e);
							}
						});
					}).timeout(3, TimeUnit.SECONDS)
					.subscribeOn(Schedulers.computation())
					.observeOn(Schedulers.computation())
					.map(rawBitmap -> {
						Matrix m = new Matrix();
						m.setScale(1.0f, -1.0f);
						try {
							return Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.getWidth(), rawBitmap.getHeight(), m, false);
						} finally { rawBitmap.recycle(); }
					});
		}
	}

	private class PaintEvent extends Event implements EventFilter {
		private int clipLeft;
		private int clipTop;
		private int clipRight;
		private int clipBottom;

		private boolean isPending;

		private int enqueued = 0;

		@Override
		public void process() {
			// A repaint queued before a host resize must still follow its guest notification.
			if (isShown()) dispatchSizeChanged();
			int l, t, r, b;
			synchronized (this) {
				isPending = false;
				l = clipLeft;
				t = clipTop;
				r = clipRight;
				b = clipBottom;
				clipLeft = 0;
				clipTop = 0;
				clipRight = 0;
				clipBottom = 0;
			}
			if (!isShown() || r - l <= 0 || b - t <= 0) {
				return;
			}
			Graphics g = offscreen.getSingleGraphics();
			g.reset(l, t, r, b);
			try {
				paintGuestFrame(g);
			} catch (Throwable e) {
				Log.e(TAG, "Error in paint()", e);
			}
			synchronized (bufferLock) {
				offscreen.copyTo(offscreenCopy);
				frameSerial++;
				frameReadyNanos = System.nanoTime();
			}
			if (surface == null || !surface.isValid()) {
				return;
			}
			requestFlushToScreen();
		}

		@Override
		public void recycle() {
		}

		@Override
		public void enterQueue() {
			enqueued++;
		}

		@Override
		public void leaveQueue() {
			enqueued--;
		}

		/**
		 * The queue should contain no more than two repaint events
		 * <p>
		 * One won't be smooth enough, and if you add more than two,
		 * then how to determine exactly how many of them need to be added?
		 */
		@Override
		public boolean placeableAfter(Event event) {
			return event != this;
		}

		@Override
		public boolean accept(Event event) {
			return event == this;
		}

		private boolean invalidateClip(Canvas canvas, int l, int t, int r, int b) {
			boolean empty = clipRight - clipLeft <= 0 && clipBottom - clipTop <= 0;
			if (empty) {
				clipLeft = l;
				clipTop = t;
				clipRight = r;
				clipBottom = b;
			} else {
				if (clipLeft > l) clipLeft = l;
				if (clipTop > t) clipTop = t;
				if (clipRight < r) clipRight = r;
				if (clipBottom < b) clipBottom = b;
			}
			int w = width;
			int h = height;

			if (clipLeft < 0) clipLeft = 0;
			if (clipTop < 0) clipTop = 0;
			if (clipRight > w) clipRight = w;
			if (clipBottom > h) clipBottom = h;

			return empty;
		}
	}

	private class ViewCallbacks implements View.OnTouchListener, SurfaceHolder.Callback, View.OnKeyListener,
			View.OnGenericMotionListener {
		private final View mView;
		OverlayView overlayView;
		private boolean joystickLeft;
		private boolean joystickRight;
		private boolean joystickUp;
		private boolean joystickDown;

		public ViewCallbacks(View view) {
			mView = view;
			overlayView = ContextHolder.getActivity().binding.overlayView;
		}

		@Override
		public boolean onKey(View v, int keyCode, KeyEvent event) {
			switch (event.getAction()) {
				case KeyEvent.ACTION_DOWN:
					return onKeyDown(keyCode, event);
				case KeyEvent.ACTION_UP:
					return onKeyUp(keyCode, event);
				case KeyEvent.ACTION_MULTIPLE:
					if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
						String characters = event.getCharacters();
						for (int i = 0; i < characters.length(); i++) {
							int cp = characters.codePointAt(i);
							postKeyPressed(cp);
							postKeyReleased(cp);
						}
						return true;
					} else {
						return onKeyDown(keyCode, event);
					}
			}
			return false;
		}

		public boolean onKeyDown(int keyCode, KeyEvent event) {
			keyCode = KeyMapper.convertAndroidKeyCode(keyCode, event);
			if (keyCode == 0) {
				return false;
			}
			if (event.getRepeatCount() == 0) {
				if (overlay == null || !overlay.keyPressed(keyCode)) {
					postKeyPressed(keyCode);
				}
			} else {
				if (overlay == null || !overlay.keyRepeated(keyCode)) {
					postKeyRepeated(keyCode);
				}
			}
			return true;
		}

		public boolean onKeyUp(int keyCode, KeyEvent event) {
			int midpKeyCode = KeyMapper.convertAndroidKeyCode(keyCode, event);
			if (midpKeyCode == 0) {
				return false;
			}
			if (overlay == null || !overlay.keyReleased(midpKeyCode)) {
				postKeyReleased(midpKeyCode);
			}
			return true;
		}

		@Override
		public boolean onGenericMotion(View v, MotionEvent event) {
			if (event.getAction() != MotionEvent.ACTION_MOVE
					|| !isFromSource(event, InputDevice.SOURCE_JOYSTICK)) {
				return false;
			}
			float x = getCenteredAxis(event, MotionEvent.AXIS_X);
			float y = getCenteredAxis(event, MotionEvent.AXIS_Y);
			float hatX = getCenteredAxis(event, MotionEvent.AXIS_HAT_X);
			float hatY = getCenteredAxis(event, MotionEvent.AXIS_HAT_Y);
			if (x == 0) {
				x = hatX;
			}
			if (y == 0) {
				y = hatY;
			}
			boolean handled = false;
			handled |= updateJoystickInput(KeyMapper.INPUT_STICK_LEFT, x < -GAMEPAD_AXIS_DEADZONE);
			handled |= updateJoystickInput(KeyMapper.INPUT_STICK_RIGHT, x > GAMEPAD_AXIS_DEADZONE);
			handled |= updateJoystickInput(KeyMapper.INPUT_STICK_UP, y < -GAMEPAD_AXIS_DEADZONE);
			handled |= updateJoystickInput(KeyMapper.INPUT_STICK_DOWN, y > GAMEPAD_AXIS_DEADZONE);
			return handled;
		}

		private boolean updateJoystickInput(int inputCode, boolean pressed) {
			boolean current;
			switch (inputCode) {
				case KeyMapper.INPUT_STICK_LEFT:
					current = joystickLeft;
					break;
				case KeyMapper.INPUT_STICK_RIGHT:
					current = joystickRight;
					break;
				case KeyMapper.INPUT_STICK_UP:
					current = joystickUp;
					break;
				case KeyMapper.INPUT_STICK_DOWN:
					current = joystickDown;
					break;
				default:
					return false;
			}
			if (current == pressed) {
				return false;
			}
			int keyCode = KeyMapper.convertInputCode(inputCode);
			if (keyCode == 0) {
				return false;
			}
			if (pressed) {
				if (overlay == null || !overlay.keyPressed(keyCode)) {
					postKeyPressed(keyCode);
				}
			} else {
				if (overlay == null || !overlay.keyReleased(keyCode)) {
					postKeyReleased(keyCode);
				}
			}
			switch (inputCode) {
				case KeyMapper.INPUT_STICK_LEFT:
					joystickLeft = pressed;
					break;
				case KeyMapper.INPUT_STICK_RIGHT:
					joystickRight = pressed;
					break;
				case KeyMapper.INPUT_STICK_UP:
					joystickUp = pressed;
					break;
				case KeyMapper.INPUT_STICK_DOWN:
					joystickDown = pressed;
					break;
			}
			return true;
		}

		private boolean isFromSource(MotionEvent event, int source) {
			return (event.getSource() & source) == source;
		}

		private float getCenteredAxis(MotionEvent event, int axis) {
			InputDevice device = event.getDevice();
			InputDevice.MotionRange range = device == null ? null : device.getMotionRange(axis, event.getSource());
			float value = event.getAxisValue(axis);
			float flat = range == null ? GAMEPAD_AXIS_DEADZONE : range.getFlat();
			return Math.abs(value) > flat ? value : 0;
		}

		@Override
		@SuppressLint("ClickableViewAccessibility")
		public boolean onTouch(View v, MotionEvent event) {
			switch (event.getActionMasked()) {
				case MotionEvent.ACTION_DOWN:
					if (overlay != null) {
						overlay.show();
					}
				case MotionEvent.ACTION_POINTER_DOWN:
					int index = event.getActionIndex();
					int id = event.getPointerId(index);
					float x = event.getX(index);
					float y = event.getY(index);
					boolean consumed = false;
					if (overlay != null) {
						consumed = overlay.pointerPressed(id, x, y);
					}
					if (touchInput && controllerFingers == 0 && !consumed && virtualScreen.contains(x, y)) {
						gamePointers[id] = true;
						int cX = Math.round(convertPointerX(x, y));
						int cY = Math.round(convertPointerY(x, y));
						if (id < lastPointerPos.length) {
							lastPointerPos[id][0] = cX;
							lastPointerPos[id][1] = cY;
						}
						Display.postEvent(CanvasEvent.getInstance(Canvas.this,
								CanvasEvent.POINTER_PRESSED,
								id,
								cX,
								cY, event.getEventTime()));
					}
					break;
				case MotionEvent.ACTION_MOVE:
					int pointerCount = event.getPointerCount();
					int historySize = event.getHistorySize();
					for (int h = 0; h < historySize; h++) {
						for (int p = 0; p < pointerCount; p++) {
							id = event.getPointerId(p);
							x = event.getHistoricalX(p, h);
							y = event.getHistoricalY(p, h);
							if (overlay != null) {
								overlay.pointerDragged(id, x, y);
							}
							if (touchInput && gamePointers[id]) {
								int cX = Math.round(convertPointerX(x, y));
								int cY = Math.round(convertPointerY(x, y));
								if (id < lastPointerPos.length) {
									int oX = lastPointerPos[id][0];
									int oY = lastPointerPos[id][1];
									if (oX == cX && oY == cY) {
										continue;
									}
									lastPointerPos[id][0] = cX;
									lastPointerPos[id][1] = cY;
								}
								Display.postEvent(CanvasEvent.getInstance(Canvas.this,
										CanvasEvent.POINTER_DRAGGED,
										id,
										cX,
										cY, event.getHistoricalEventTime(h)));
							}
						}
					}
					for (int p = 0; p < pointerCount; p++) {
						id = event.getPointerId(p);
						x = event.getX(p);
						y = event.getY(p);
						if (overlay != null) {
							overlay.pointerDragged(id, x, y);
						}
						if (touchInput && gamePointers[id]) {
							int cX = Math.round(convertPointerX(x, y));
							int cY = Math.round(convertPointerY(x, y));
							if (id < lastPointerPos.length) {
								int oX = lastPointerPos[id][0];
								int oY = lastPointerPos[id][1];
								if (oX == cX && oY == cY) {
									continue;
								}
								lastPointerPos[id][0] = cX;
								lastPointerPos[id][1] = cY;
							}
							Display.postEvent(CanvasEvent.getInstance(Canvas.this,
									CanvasEvent.POINTER_DRAGGED,
									id,
									cX,
									cY, event.getEventTime()));
						}
					}
					break;
				case MotionEvent.ACTION_UP:
					if (overlay != null) {
						overlay.hide();
					}
				case MotionEvent.ACTION_POINTER_UP:
					index = event.getActionIndex();
					id = event.getPointerId(index);
					x = event.getX(index);
					y = event.getY(index);
					if (overlay != null) {
						overlay.pointerReleased(id, x, y);
					}
					if (touchInput && gamePointers[id]) {
						gamePointers[id] = false;
						int cX = Math.round(convertPointerX(x, y));
						int cY = Math.round(convertPointerY(x, y));
						lastPointerPos[id][0] = cX;
						lastPointerPos[id][1] = cY;
						Display.postEvent(CanvasEvent.getInstance(Canvas.this,
								CanvasEvent.POINTER_RELEASED,
								id,
								cX,
								cY, event.getEventTime()));
					}
					if (ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE && !touchInput && event.getActionMasked() == MotionEvent.ACTION_UP
							&& virtualScreen.contains(x, y)) {
						ContextHolder.getActivity().showQuickSettingsOverlay();
					}
					break;
				case MotionEvent.ACTION_CANCEL:
					cancelGestureInput();
					for (int p = 0; p < gamePointers.length; p++) {
						if (gamePointers[p]) Display.postEvent(CanvasEvent.getInstance(Canvas.this,
								CanvasEvent.POINTER_RELEASED, p, lastPointerPos[p][0], lastPointerPos[p][1]));
						gamePointers[p] = false;
					}
					if (overlay != null) {
						overlay.cancel();
					}
					break;
				default:
					return false;
			}
			return true;
		}

		@Override
		public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int newWidth, int newHeight) {
			if (mView != innerView || newWidth <= 0 || newHeight <= 0) return;
			if (displayWidth > displayHeight) {
				if (newWidth < newHeight) {
					softBar.closeMenu();
				}
			} else if (newWidth > newHeight) {
				softBar.closeMenu();
			}
			displayWidth = newWidth;
			displayHeight = newHeight;
			updateSize();
		}

		@Override
		public void surfaceCreated(@NonNull SurfaceHolder holder) {
			if (mView != innerView) return;
			if (renderer != null) {
				renderer.start();
			}
			surface = holder.getSurface();
			// Guest painting targets the offscreen buffer; Android surface creation is presentation only.
			requestFlushToScreen();
			overlayView.addLayer(softBar, 0);
			overlayView.addLayer(lcdLayer, 0);
			overlayView.setVisibility(true);
			overlay = ContextHolder.getVk();
			if (overlay != null) {
				overlay.setTarget(Canvas.this);
			}
		}

		@Override
		public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
			if (mView != innerView) return;
			releaseSurface();
		}

		private void releaseSurface() {
			if (renderer != null && surface != null) {
				renderer.stop();
			}
			synchronized (surfaceLock) {
				surface = null;
			}
			overlayView.removeLayer(softBar);
			overlayView.removeLayer(lcdLayer);
			softBar.closeMenu();
			overlayView.setVisibility(false);
			if (overlay != null) {
				overlay.setTarget(null);
				overlay.cancel();
				overlay = null;
			}
		}

	}

	private void requestFlushToScreen() {
		if (graphicsMode == 1) {
			if (innerView != null) {
				renderer.requestRender();
			}
		} else if (graphicsMode == 2) {
			if (innerView != null) {
				innerView.postInvalidate();
			}
		} else if (!parallelRedraw) {
			repaintScreen();
		} else {
			framePresenter.request();
		}
	}

	private class SoftBar extends AbstractSoftKeysBar implements Layer {
		private final OverlayView overlayView;
		private final float padding;
		private final int textColor;
		private final int bgColor;
		private final RectF bounds = new RectF();

		private String leftLabel;
		private String rightLabel;
		private float textScale = 1.0f;

		private SoftBar() {
			super(Canvas.this, false);
			MicroActivity activity = ContextHolder.getActivity();
			this.overlayView = activity.binding.overlayView;
			DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
			padding = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5, metrics);
			textColor = ContextCompat.getColor(activity, R.color.accent);
			bgColor = ContextCompat.getColor(activity, R.color.background);
			notifyChanged();
		}

		private void showPopup() {
			PopupWindow popup = prepareMenu(fullscreen ? 0 : 1);
			popup.setWidth(Math.min(displayWidth, displayHeight) / 2);
			popup.setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
			int x = (int) (displayWidth - bounds.right);
			int y = (int) (displayHeight - bounds.top);
			popup.showAtLocation(overlayView, Gravity.RIGHT | Gravity.BOTTOM, x, y);
		}

		@Override
		protected void onCommandsChanged() {
			super.onCommandsChanged();
			if (!fullscreen) {
				int size = commands.size();
				switch (size) {
					case 0:
						break;
					case 1:
						leftLabel = commands.get(0).getAndroidLabel();
						rightLabel = null;
						break;
					case 2:
						leftLabel = commands.get(1).getAndroidLabel();
						rightLabel = commands.get(0).getAndroidLabel();
						break;
					default:
						leftLabel = overlayView.getResources().getString(R.string.cmd_menu);
						rightLabel = commands.get(0).getAndroidLabel();
				}
			}
			overlayView.postInvalidate();
		}

		private boolean fireLeftSoft() {
			int size = commands.size();
			if (size == 0) {
				return false;
			}
			if (fullscreen) {
				if (listener != null) {
					showPopup();
					return true;
				}
				return false;
			}
			if (size > 2) {
				showPopup();
				return true;
			}
			if (listener != null) {
				fireCommandAction(commands.get(size > 1 ? 1 : 0));
			}
			return true;
		}

		private boolean fireRightSoft() {
			int size = commands.size();
			if (size == 0) {
				return false;
			}
			if (fullscreen) {
				if (size == 1) {
					return false;
				}
				if (listener != null) {
					showPopup();
					return true;
				}
				return false;
			}
			if (listener != null) {
				fireCommandAction(commands.get(0));
			}
			return true;
		}

		@Override
		public void paint(CanvasWrapper g) {
			if (bounds.isEmpty() || commands.size() == 0) {
				return;
			}
			g.setFillColor(bgColor);
			g.fillRect(bounds);

			if (leftLabel == null) {
				return;
			}
			g.setTextAlign(Paint.Align.LEFT);
			g.setTextScale(textScale);
			g.setTextColor(textColor);
			float y = bounds.centerY();
			g.drawString(leftLabel, bounds.left + padding * textScale, y);
			if (rightLabel != null) {
				g.setTextAlign(Paint.Align.RIGHT);
				g.drawString(rightLabel, bounds.right - padding * textScale, y);
			}

			g.setTextAlign(Paint.Align.CENTER);
			g.setTextScale(1.0f);
		}

		public void resize() {
			float left;
			float right;
			float bottom;
			VirtualKeyboard vk = ContextHolder.getVk();
			if (vk != null && vk.isPhone()) {
				float vkTop = displayHeight - vk.getPhoneKeyboardHeight(displayWidth, displayHeight) - 1;
				if (onWidth < displayWidth / 2.0f || onWidth > displayWidth) {
					textScale = 1.0f;
					left = 0;
					right = displayWidth;
					bottom = vkTop;
				} else {
					textScale = (float) onWidth / displayWidth;
					canvasWrapper.setTextScale(textScale);
					left = onX;
					right = onX + onWidth;
					bottom = onY + onHeight;
					if (bottom > vkTop) {
						bottom = vkTop;
					}
				}
			} else {
				float width = onWidth;
				float minSide = Math.min(displayWidth, displayHeight);
				if (width <= minSide) {
					textScale = width / minSide;
					canvasWrapper.setTextScale(textScale);
					left = onX;
				} else {
					left = (onX + onWidth) / 2.0f - minSide / 2.0f;
					if (left + minSide > displayWidth) {
						left = displayWidth / 2.0f - minSide / 2.0f;
					}
					width = minSide;
				}
				bottom = onY + onHeight;
				right = left + width;
				if (bottom > displayHeight) {
					bottom = displayHeight;
				}
			}
			float top = fullscreen ? bottom : bottom - canvasWrapper.getTextHeight();
			bounds.set(left, top, right, bottom);
			canvasWrapper.setTextScale(1.0f);
		}
	}
}
