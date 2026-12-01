package javax.microedition.lcdui;

import android.content.Context;
import android.view.LayoutInflater;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.microedition.lcdui.event.EventQueue;
import javax.microedition.lcdui.event.RunnableEvent;
import javax.microedition.shell.MicroActivity;
import javax.microedition.util.ContextHolder;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.databinding.ActivityMicroBinding;
import static org.junit.Assert.*;

/** Guest display lifecycle with a host that deliberately never creates an Android Surface. */
public class CanvasLifecycleTest {
    @Test public void hiddenKeypadReleasesViewportAndHitTargets() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field dw = Canvas.class.getDeclaredField("displayWidth"), dh = Canvas.class.getDeclaredField("displayHeight");
        Field bounds = Canvas.class.getDeclaredField("virtualScreen");
        dw.setAccessible(true); dh.setAccessible(true); bounds.setAccessible(true);
        Displayable.setVirtualSize(240, 320);
        try {
            Screen canvas = screen();
            canvas.setFullScreenMode(true);
            for (int layout : new int[]{0, 1, 2, 3}) {
                ru.playsoftware.j2meloader.config.ProfileModel p = new ru.playsoftware.j2meloader.config.ProfileModel(host.getCacheDir());
                p.touchLayout = layout;
                p.vkType = 1; // Legacy phone layout.
                javax.microedition.lcdui.keyboard.VirtualKeyboard vk = new javax.microedition.lcdui.keyboard.VirtualKeyboard(p);
                ContextHolder.setVk(vk);
                vk.setTarget(canvas);
                for (int[] size : new int[][]{{480, 800}, {800, 480}}) {
                    dw.setInt(canvas, size[0]); dh.setInt(canvas, size[1]);
                    Canvas.setScale(2, 1, 100);
                    vk.setControlsEnabled(true);
                    canvas.updateSize();
                    vk.setControlsEnabled(false);
                    assertTrue(vk.getTouchDeck().getKeys().isEmpty());
                    assertEquals(new android.graphics.RectF(0, 0, size[0], size[1]), vk.getGameArea(size[0], size[1]));
                    android.graphics.RectF b = (android.graphics.RectF) bounds.get(canvas);
                    assertEquals(size[0] / 2f, b.centerX(), .5f);
                    assertEquals(size[1] / 2f, b.centerY(), .5f);
                    assertEquals(Math.min(size[0] / 240f, size[1] / 320f), b.width() / 240f, .01f);
                    assertEquals(240, canvas.getWidth()); assertEquals(320, canvas.getHeight());
                    assertFalse(vk.pointerPressed(0, 5, size[1] - 1));
                    vk.setControlsEnabled(true);
                }
                vk.setTarget(null);
            }
        } finally { Displayable.setVirtualSize(oldW, oldH); }
    }

    @Test public void integerScalePreservesGuestSizeAndPixelBoundsAcrossRotations() throws Exception {
        int oldW=Displayable.getVirtualWidth(),oldH=Displayable.getVirtualHeight();
        Field dw=Canvas.class.getDeclaredField("displayWidth"),dh=Canvas.class.getDeclaredField("displayHeight");
        Field bounds=Canvas.class.getDeclaredField("virtualScreen");
        dw.setAccessible(true); dh.setAccessible(true); bounds.setAccessible(true);
        try {
            Displayable.setVirtualSize(128,160);
            Screen canvas=screen();
            for(boolean fullscreen:new boolean[]{true,false}) {
                canvas.setFullScreenMode(fullscreen);
                for(int rotation:new int[]{0,90,180,270}) for(int[] area:new int[][]{{601,901},{901,601},{601,601},{64,80}}) {
                    dw.setInt(canvas,area[0]); dh.setInt(canvas,area[1]);
                    Canvas.setScreenRotation(rotation); Canvas.setScale(2,1,100); canvas.updateSize();
                    int logicalW=canvas.getWidth(), logicalH=canvas.getHeight();
                    Canvas.setScale(2,3,50); canvas.updateSize();
                    assertEquals(logicalW,canvas.getWidth()); assertEquals(logicalH,canvas.getHeight());
                    android.graphics.RectF b=(android.graphics.RectF)bounds.get(canvas);
                    assertEquals(Math.floor(b.left),b.left,0); assertEquals(Math.floor(b.top),b.top,0);
                    assertTrue(b.left>=0 && b.top>=0 && b.right<=area[0] && b.bottom<=area[1]);
                    if(area[0]>128 && area[1]>160) {
                        int sw=rotation%180==0?logicalW:logicalH,sh=rotation%180==0?logicalH:logicalW;
                        assertEquals(0,((int)b.width())%sw); assertEquals(0,((int)b.height())%sh);
                        assertEquals(b.width()/sw,b.height()/sh,0);
                    }
                }
            }
        } finally { Displayable.setVirtualSize(oldW,oldH); Canvas.setScale(2,1,100); Canvas.setScreenRotation(0); }
    }
    private Display display, oldDisplay;
    private MicroActivity oldActivity;
    private javax.microedition.lcdui.keyboard.VirtualKeyboard oldKeyboard;
    private Field instance;
    private boolean oldImmediate;
    private Host host;

    private static class Host extends MicroActivity {
        private volatile Displayable selected;
        Host(Context context) {
            attachBaseContext(new android.view.ContextThemeWrapper(context, R.style.AppTheme));
            binding = ActivityMicroBinding.inflate(LayoutInflater.from(getBaseContext()));
        }
        @Override public void setCurrent(Displayable value) { selected = value; }
        @Override public Displayable getCurrent() { return selected; }
    }

    private static class Screen extends Canvas {
        Screen() { super(true); }
        final List<String> events = Collections.synchronizedList(new ArrayList<>());
        volatile int frame, painted = -1, keys;
        volatile int color = 0x00FF00;
        boolean quadrants;
        int notifiedW, notifiedH;
        boolean failShow;
        Runnable onSize, onShow;
        protected void sizeChanged(int w, int h) {
            notifiedW = w; notifiedH = h;
            events.add("size"); if (onSize != null) onSize.run();
        }
        protected void showNotify() {
            events.add("show");
            if (onShow != null) onShow.run();
            if (failShow) throw new IllegalStateException("test show");
        }
        protected void hideNotify() { events.add("hide"); }
        protected void keyPressed(int key) { keys++; }
        protected void paint(Graphics g) {
            events.add("paint"); painted = frame;
            g.setColor(color); g.fillRect(0, 0, getWidth(), getHeight());
            if(quadrants) {
                g.setColor(0xFF0000); g.fillRect(0,0,getWidth()/2,getHeight()/2);
                g.setColor(0x00FF00); g.fillRect(getWidth()/2,0,getWidth(),getHeight()/2);
                g.setColor(0x0000FF); g.fillRect(0,getHeight()/2,getWidth()/2,getHeight());
                g.setColor(0xFFFFFF); g.fillRect(getWidth()/2,getHeight()/2,getWidth(),getHeight());
            }
        }
    }

    private static class TestAlert extends Alert {
        int shows;
        TestAlert() { super("Test alert"); }
        @Override boolean isDialogShowing() { return shows > 0; }
        @Override public androidx.appcompat.app.AlertDialog prepareDialog() {
            return new androidx.appcompat.app.AlertDialog(ContextHolder.getActivity().getBaseContext()) {
                @Override public void show() { shows++; }
            };
        }
    }

    @Before public void setup() throws Exception {
        oldActivity = ContextHolder.getActivity(); oldKeyboard = ContextHolder.getVk();
        oldImmediate = EventQueue.isImmediate(); EventQueue.setImmediate(false);
        drain();
        instance = Display.class.getDeclaredField("instance"); instance.setAccessible(true);
        oldDisplay = (Display) instance.get(null);
        java.lang.reflect.Constructor<Display> constructor = Display.class.getDeclaredConstructor();
        constructor.setAccessible(true); display = constructor.newInstance(); instance.set(null, display);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            host = new Host(InstrumentationRegistry.getInstrumentation().getTargetContext());
            ContextHolder.setCurrentActivity(host);
            ContextHolder.setVk(null);
        });
    }

    @After public void cleanup() throws Exception {
        if (instance != null) { Display.setForeground(false); drain(); instance.set(null, oldDisplay); }
        ContextHolder.setCurrentActivity(oldActivity); ContextHolder.setVk(oldKeyboard);
        EventQueue.setImmediate(oldImmediate);
    }

    private Screen screen() {
        Screen[] result = new Screen[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> result[0] = new Screen());
        return result[0];
    }

    private static void drain() throws Exception {
        // A show callback posts a paint; the second barrier drains that follow-up too.
        for (int i = 0; i < 2; i++) {
            CountDownLatch done = new CountDownLatch(1);
            Display.getEventQueue().postEventQueued(RunnableEvent.getInstance(done::countDown));
            assertTrue("Event queue must remain responsive", done.await(5, TimeUnit.SECONDS));
        }
    }

    @Test public void liveLogicalResizeNotifiesGuestBeforeAutomaticPaint() throws Exception {
        Field w = Displayable.class.getDeclaredField("virtualWidth"), h = Displayable.class.getDeclaredField("virtualHeight");
        w.setAccessible(true); h.setAccessible(true);
        int oldW = w.getInt(null), oldH = h.getInt(null);
        try {
            w.setInt(null, 128); h.setInt(null, 160);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            for (int[] size : new int[][]{{240,320},{480,800},{176,220},{128,160}}) {
                canvas.events.clear();
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    try { w.setInt(null, size[0]); h.setInt(null, size[1]); }
                    catch (Exception e) { throw new AssertionError(e); }
                    canvas.updateSize();
                });
                drain();
                assertEquals(size[0], canvas.getWidth()); assertEquals(size[1], canvas.getHeight());
                assertEquals("size", canvas.events.get(0));
                assertEquals(1, Collections.frequency(canvas.events, "size"));
                assertTrue(canvas.events.contains("paint"));
                canvas.events.clear(); canvas.updateSize(); drain();
                assertFalse("Presentation-only updates are not guest resize events", canvas.events.contains("size"));
            }
        } finally { w.setInt(null, oldW); h.setInt(null, oldH); }
    }

    @Test public void hiddenLogicalResizeIsDeliveredOnResume() throws Exception {
        Field w = Displayable.class.getDeclaredField("virtualWidth"); w.setAccessible(true);
        int old = w.getInt(null);
        try {
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            Display.setForeground(false); drain(); canvas.events.clear();
            w.setInt(null, canvas.getWidth() + 16); canvas.updateSize(); drain();
            assertTrue(canvas.events.isEmpty());
            Display.setForeground(true); drain();
            assertEquals(java.util.Arrays.asList("size", "show", "paint"), canvas.events);
        } finally { w.setInt(null, old); }
    }

    @Test public void internalResizePaintStaysBehindSizeNotificationInImmediateMode() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        try {
            Displayable.setVirtualSize(128, 160);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            EventQueue.setImmediate(true); canvas.events.clear();
            Displayable.setVirtualSize(240, 320); canvas.updateSize(); drain();
            assertEquals("size", canvas.events.get(0));
            assertTrue(canvas.events.contains("paint"));
        } finally { Displayable.setVirtualSize(oldW, oldH); }
    }

    private static CountDownLatch holdEventQueue() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        Display.getEventQueue().postEventQueued(RunnableEvent.getInstance(() -> {
            entered.countDown();
            try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Queue hold timed out"); }
            catch (InterruptedException e) { throw new AssertionError(e); }
        }));
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        return release;
    }

    @Test public void alreadyQueuedPaintReceivesLatestResizeBeforeDrawing() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        CountDownLatch release = null;
        try {
            Displayable.setVirtualSize(128, 160);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            canvas.events.clear(); release = holdEventQueue();
            canvas.repaint();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                Displayable.setVirtualSize(240, 320); canvas.updateSize();
            });
            release.countDown(); drain();
            assertEquals("size", canvas.events.get(0));
            assertEquals(1, Collections.frequency(canvas.events, "size"));
            assertTrue(canvas.events.contains("paint"));
        } finally { if (release != null) release.countDown(); Displayable.setVirtualSize(oldW, oldH); }
    }

    @Test public void queuedResizesCoalesceToCurrentDimensions() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        CountDownLatch release = null;
        try {
            Displayable.setVirtualSize(128, 160);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            List<String> sizes = new ArrayList<>();
            canvas.onSize = () -> sizes.add(canvas.notifiedW + "x" + canvas.notifiedH);
            canvas.events.clear(); release = holdEventQueue();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (int[] size : new int[][]{{240,320},{480,800},{176,220}}) {
                    Displayable.setVirtualSize(size[0], size[1]); canvas.updateSize();
                }
            });
            release.countDown(); drain();
            assertEquals(Collections.singletonList("176x220"), sizes);
            assertEquals(1, Collections.frequency(canvas.events, "size"));
            assertEquals("size", canvas.events.get(0));
        } finally { if (release != null) release.countDown(); Displayable.setVirtualSize(oldW, oldH); }
    }

    @Test public void pendingResizeWaitsForForegroundAndPrecedesShow() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        CountDownLatch release = null;
        try {
            Displayable.setVirtualSize(128, 160);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            canvas.events.clear(); release = holdEventQueue();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                Displayable.setVirtualSize(240, 320); canvas.updateSize();
            });
            Display.setForeground(false); release.countDown(); drain();
            assertEquals(Collections.singletonList("hide"), canvas.events);
            canvas.events.clear(); Display.setForeground(true); drain();
            assertEquals(java.util.Arrays.asList("size", "show", "paint"), canvas.events);
        } finally { if (release != null) release.countDown(); Displayable.setVirtualSize(oldW, oldH); }
    }

    @Test public void hiddenGameCanvasResizeUpdatesCachedGraphicsBeforeShow() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        try {
            Displayable.setVirtualSize(128, 160);
            javax.microedition.lcdui.game.GameCanvas canvas = new javax.microedition.lcdui.game.GameCanvas(false) {
                private final Graphics cached = getGraphics();
                @Override protected void showNotify() {
                    cached.setColor(0x123456); cached.fillRect(0, 0, getWidth(), getHeight());
                    flushGraphics();
                }
            };
            canvas.setFullScreenMode(true); display.setCurrent(canvas); Display.setForeground(true); drain();
            Field copy = Canvas.class.getDeclaredField("offscreenCopy"); copy.setAccessible(true);
            for (int[] size : new int[][]{{480,800},{176,220},{240,320}}) {
                Display.setForeground(false); drain();
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    Displayable.setVirtualSize(size[0], size[1]); canvas.updateSize();
                });
                drain(); Display.setForeground(true); drain();
                assertEquals(0xFF123456, ((Image) copy.get(canvas)).getBitmap().getPixel(size[0]-1, size[1]-1));
            }
        } finally { Displayable.setVirtualSize(oldW, oldH); }
    }

    @Test public void canvasRepaintAndGameCanvasFlushUseTheConfiguredFrameBudget() throws Exception {
        Field fps = Canvas.class.getDeclaredField("fpsLimit"); fps.setAccessible(true);
        int previous = fps.getInt(null);
        try {
            Canvas.setLimitFps(20);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            long start = System.nanoTime();
            for (int i = 0; i < 11; i++) { canvas.repaint(); canvas.serviceRepaints(); }
            assertTrue("Ten Canvas intervals at 20 FPS", System.nanoTime() - start >= 500_000_000L);
            javax.microedition.lcdui.game.GameCanvas game = new javax.microedition.lcdui.game.GameCanvas(false);
            game.setFullScreenMode(true);
            display.setCurrent(game); drain();
            assertTrue(game.getWidth() > 0 && game.getHeight() > 0);
            start = System.nanoTime();
            for (int i = 0; i < 11; i++) game.flushGraphics();
            assertTrue("Ten GameCanvas intervals at 20 FPS", System.nanoTime() - start >= 500_000_000L);
            Canvas.setLimitFps(60);
            game.flushGraphics();
            Display.setForeground(false); drain(); Display.setForeground(true); drain();
            assertTrue(game.isShown());
        } finally { fps.setInt(null, previous); }
    }

    @Test public void allSubmissionPathsRecordPixelCompletionTime() throws Exception {
        Field ready=Canvas.class.getDeclaredField("frameReadyNanos"); ready.setAccessible(true);
        Field serial=Canvas.class.getDeclaredField("frameSerial"); serial.setAccessible(true);
        Field lock=Canvas.class.getDeclaredField("bufferLock"); lock.setAccessible(true);
        Screen canvas=screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
        Image pixels=Image.createImage(canvas.getWidth(),canvas.getHeight(),0xFF123456);
        for(int path=0;path<3;path++) {
            long before;
            synchronized(lock.get(canvas)) { before=serial.getLong(canvas); }
            long start=System.nanoTime();
            if(path==0) { canvas.repaint(); canvas.serviceRepaints(); drain(); }
            else if(path==1) canvas.flushBuffer(pixels,0,0,canvas.getWidth(),canvas.getHeight());
            else canvas.flushBuffer(pixels,0,0);
            long end=System.nanoTime();
            synchronized(lock.get(canvas)) {
                assertTrue("Submission path "+path,serial.getLong(canvas)>before);
                assertTrue(ready.getLong(canvas)>=start);
                assertTrue(ready.getLong(canvas)<=end);
            }
        }
    }

    @Test public void gameCanvasCachedGraphicsCanDrawIntoAnExpandedScreen() throws Exception {
        Field w = Displayable.class.getDeclaredField("virtualWidth"), h = Displayable.class.getDeclaredField("virtualHeight");
        w.setAccessible(true); h.setAccessible(true);
        int oldW = w.getInt(null), oldH = h.getInt(null);
        try {
            w.setInt(null, 128); h.setInt(null, 160);
            javax.microedition.lcdui.game.GameCanvas canvas = new javax.microedition.lcdui.game.GameCanvas(false);
            canvas.setFullScreenMode(true);
            display.setCurrent(canvas); Display.setForeground(true); drain();
            Graphics graphics = canvas.getGraphics();
            w.setInt(null, 240); h.setInt(null, 320); canvas.updateSize(); drain();
            graphics.setColor(0x12AB34); graphics.fillRect(0, 0, 240, 320); canvas.flushGraphics();
            Field copy = Canvas.class.getDeclaredField("offscreenCopy"); copy.setAccessible(true);
            assertEquals(0xFF12AB34, ((Image) copy.get(canvas)).getBitmap().getPixel(239, 319));
        } finally { w.setInt(null, oldW); h.setInt(null, oldH); }
    }

    @Test public void glesPixelsSurviveLiveResizeAndSurfaceRecreation() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field mode = Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        int oldMode = mode.getInt(null);
        Field view = Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        Screen[] canvas = new Screen[1];
        try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario =
                     androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1, false); Canvas.setScale(2, 1, 100);
                Displayable.setVirtualSize(128, 160);
                canvas[0] = new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            });
            drain(); assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
            for (int color : new int[]{0x123456, 0xFF0000, 0x00FF00}) {
                scenario.onActivity(activity -> { canvas[0].color = color; canvas[0].repaint(); });
                drain(); assertSurfaceColor((android.view.SurfaceView) view.get(canvas[0]), 0xFF000000 | color);
            }
            for (int rotation : new int[]{90, 180, 270, 0}) {
                scenario.onActivity(activity -> {
                    Displayable.setVirtualSize(rotation == 180 ? 128 : 480, rotation == 180 ? 160 : 800);
                    Canvas.setScreenRotation(rotation); Canvas.setFilterBitmap(rotation == 90);
                    canvas[0].updateSize(); canvas[0].updateRenderingSettings();
                });
                drain(); assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
            }
            android.view.SurfaceView oldView = (android.view.SurfaceView) view.get(canvas[0]);
            scenario.onActivity(activity -> oldView.setVisibility(android.view.View.GONE));
            android.os.SystemClock.sleep(150);
            scenario.onActivity(activity -> {
                Displayable.setVirtualSize(176, 220); canvas[0].updateSize();
                oldView.setVisibility(android.view.View.VISIBLE);
            });
            drain(); assertGreenSurface(oldView);
        } finally {
            Displayable.setVirtualSize(oldW, oldH); Canvas.setGraphicsMode(oldMode, false);
            Canvas.setScreenRotation(0); Canvas.setFilterBitmap(false);
        }
    }

    private static void assertGreenSurface(android.view.SurfaceView view) throws Exception {
        assertSurfaceColor(view, 0xFF00FF00);
    }

    @Test public void enhancementsSurviveResizeRotationToggleAndContextRecreation() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field mode = Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        int oldMode = mode.getInt(null);
        Field view = Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        Field renderer = Canvas.class.getDeclaredField("renderer"); renderer.setAccessible(true);
        Screen[] canvas = new Screen[1];
        try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario =
                     androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1, false); Canvas.setScale(2, 1, 100);
                Canvas.setEnhancements(true, true, 50); Displayable.setVirtualSize(128, 160);
                canvas[0] = new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            });
            drain(); assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
            for (int rotation : new int[]{90, 180, 270, 0}) {
                scenario.onActivity(activity -> {
                    Displayable.setVirtualSize(rotation == 180 ? 176 : 240, rotation == 180 ? 220 : 320);
                    Canvas.setScreenRotation(rotation); canvas[0].updateSize(); canvas[0].updateRenderingSettings();
                });
                drain(); assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
            }
            Object gl = renderer.get(canvas[0]);
            Field failed = gl.getClass().getDeclaredField("enhancementFailed"); failed.setAccessible(true);
            assertFalse("Pixels must come from enhancements, not the fallback", failed.getBoolean(gl));
            Field pipeline = gl.getClass().getDeclaredField("enhancements"); pipeline.setAccessible(true);
            assertNotNull(pipeline.get(gl));
            Display.setForeground(false); drain();
            assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
            Display.setForeground(true); drain();
            assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
            for (boolean enabled : new boolean[]{false, true}) {
                scenario.onActivity(activity -> {
                    Canvas.setEnhancements(enabled, enabled, 50); canvas[0].color = enabled ? 0x00FF00 : 0xFF0000;
                    canvas[0].repaint(); canvas[0].updateRenderingSettings();
                });
                drain(); assertSurfaceColor((android.view.SurfaceView) view.get(canvas[0]), enabled ? 0xFF00FF00 : 0xFFFF0000);
            }
            android.view.SurfaceView surface = (android.view.SurfaceView) view.get(canvas[0]);
            scenario.onActivity(activity -> surface.setVisibility(android.view.View.GONE));
            android.os.SystemClock.sleep(150);
            scenario.onActivity(activity -> surface.setVisibility(android.view.View.VISIBLE));
            drain(); assertGreenSurface(surface); assertFalse(failed.getBoolean(gl));
            assertNotNull(pipeline.get(gl));
        } finally {
            Canvas.setEnhancements(false, false, 50); Displayable.setVirtualSize(oldW, oldH);
            Canvas.setScreenRotation(0); Canvas.setGraphicsMode(oldMode, false);
        }
    }

    @Test public void retroModesPresentNewGuestFramesAcrossRotationAndSurfaceRecreation() throws Exception {
        int oldW=Displayable.getVirtualWidth(), oldH=Displayable.getVirtualHeight();
        Field mode=Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        int oldMode=mode.getInt(null);
        Field view=Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        Field renderer=Canvas.class.getDeclaredField("renderer"); renderer.setAccessible(true);
        Screen[] canvas=new Screen[1];
        try(androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario=
                    androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1,false); Canvas.setScale(2,1,100);
                Displayable.setVirtualSize(128,160);
                canvas[0]=new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            }); drain();
            for(int retro:new int[]{1,2,0,2,1}) {
                scenario.onActivity(activity -> {
                    Canvas.setEnhancements(true,true,100,retro);
                    Canvas.setScreenRotation(retro==2?90:0);
                    Displayable.setVirtualSize(retro==2?176:240,retro==2?220:320);
                    canvas[0].color=retro==2?0xFF0000:0x00FF00;
                    canvas[0].updateSize(); canvas[0].repaint(); canvas[0].updateRenderingSettings();
                }); drain();
                android.view.SurfaceView surface=(android.view.SurfaceView)view.get(canvas[0]);
                assertSurfaceDominantColor(surface,retro==2);
                scenario.onActivity(a -> surface.setVisibility(android.view.View.GONE));
                android.os.SystemClock.sleep(150);
                scenario.onActivity(a -> surface.setVisibility(android.view.View.VISIBLE));
                drain(); assertSurfaceDominantColor(surface,retro==2);
                Object gl=renderer.get(canvas[0]);
                Field failed=gl.getClass().getDeclaredField("enhancementFailed"); failed.setAccessible(true);
                assertFalse("Not the fallback renderer",failed.getBoolean(gl));
                Field pipeline=gl.getClass().getDeclaredField("enhancements"); pipeline.setAccessible(true);
                assertNotNull(pipeline.get(gl));
            }
        } finally {
            Canvas.setEnhancements(false,false,50); Displayable.setVirtualSize(oldW,oldH);
            Canvas.setScreenRotation(0); Canvas.setGraphicsMode(oldMode,false);
        }
    }

    private static void assertSurfaceDominantColor(android.view.SurfaceView view,boolean red) throws Exception {
        for(int attempt=0;attempt<30;attempt++) {
            if(view.getWidth()>0 && view.getHeight()>0 && view.getHolder().getSurface().isValid()) {
                android.graphics.Bitmap frame=android.graphics.Bitmap.createBitmap(view.getWidth(),view.getHeight(),
                        android.graphics.Bitmap.Config.ARGB_8888);
                CountDownLatch ready=new CountDownLatch(1); int[] result={-1};
                android.view.PixelCopy.request(view,frame,code->{result[0]=code;ready.countDown();},
                        new android.os.Handler(android.os.Looper.getMainLooper()));
                assertTrue(ready.await(5,TimeUnit.SECONDS));
                int pixel=frame.getPixel(frame.getWidth()/2,frame.getHeight()/2); frame.recycle();
                int r=android.graphics.Color.red(pixel),g=android.graphics.Color.green(pixel);
                if(result[0]==android.view.PixelCopy.SUCCESS && (red?r>80 && g<5:g>80 && r<5)) return;
            }
            android.os.SystemClock.sleep(100);
        }
        fail("The retro shader must display the latest guest color");
    }

    @Test public void enhancedPresentationDoesNotHoldGuestBufferOrCountANewerSubmission() throws Exception {
        int oldW=Displayable.getVirtualWidth(), oldH=Displayable.getVirtualHeight();
        Field mode=Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        int oldMode=mode.getInt(null);
        Field view=Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        Field renderer=Canvas.class.getDeclaredField("renderer"); renderer.setAccessible(true);
        Field lock=Canvas.class.getDeclaredField("bufferLock"); lock.setAccessible(true);
        Field serial=Canvas.class.getDeclaredField("frameSerial"); serial.setAccessible(true);
        Screen[] canvas=new Screen[1];
        CountDownLatch presenting=new CountDownLatch(1), release=new CountDownLatch(1), done=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicBoolean lockHeld=new java.util.concurrent.atomic.AtomicBoolean();
        Field ready=Canvas.class.getDeclaredField("frameReadyNanos"); ready.setAccessible(true);
        long[] captured=new long[4];
        try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario=
                     androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1,false); Canvas.setScale(2,1,100);
                Canvas.setEnhancements(true,true,50); Displayable.setVirtualSize(128,160);
                canvas[0]=new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            });
            drain();
            android.opengl.GLSurfaceView surface=(android.opengl.GLSurfaceView)view.get(canvas[0]);
            assertGreenSurface(surface);
            Object gl=renderer.get(canvas[0]), bufferLock=lock.get(canvas[0]);
            Field program=gl.getClass().getDeclaredField("program"); program.setAccessible(true);
            Field counted=gl.getClass().getDeclaredField("countedSerial"); counted.setAccessible(true);
            surface.queueEvent(() -> {
                Object original=null;
                try {
                    original=program.get(gl);
                    // Stall final presentation deterministically, without changing the production pipeline.
                    program.set(gl,new javax.microedition.lcdui.graphics.ShaderProgram(null) {
                        @Override public void loadVbo(java.nio.FloatBuffer vertices,float w,float h) {
                            lockHeld.set(Thread.holdsLock(bufferLock));
                            try {
                                Field pipeline=gl.getClass().getDeclaredField("enhancements"); pipeline.setAccessible(true);
                                Object p=pipeline.get(gl);
                                Field clock=p.getClass().getDeclaredField("clock"); clock.setAccessible(true);
                                Object c=clock.get(p);
                                Field last=c.getClass().getDeclaredField("last"); last.setAccessible(true);
                                captured[3]=last.getLong(c);
                            } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
                            presenting.countDown();
                            try { if(!release.await(5,TimeUnit.SECONDS)) throw new AssertionError("Presentation hold timed out"); }
                            catch(InterruptedException e) { throw new AssertionError(e); }
                            super.loadVbo(vertices,w,h);
                        }
                    });
                    synchronized(bufferLock) { captured[0]=serial.getLong(canvas[0]); captured[2]=ready.getLong(canvas[0]); }
                    ((android.opengl.GLSurfaceView.Renderer)gl).onDrawFrame(null);
                    captured[1]=counted.getLong(gl);
                } catch(Throwable e) { failure.set(e); }
                finally {
                    try { if(original!=null) program.set(gl,original); } catch(Exception e) { failure.set(e); }
                    done.countDown();
                }
            });
            try {
                assertTrue(presenting.await(10,TimeUnit.SECONDS));
                assertFalse("GPU presentation must not hold the guest buffer",lockHeld.get());
                Image next=Image.createImage(128,160,0xFF123456);
                CountDownLatch flushed=new CountDownLatch(1);
                Thread producer=new Thread(() -> { canvas[0].flushBuffer(next,0,0); flushed.countDown(); });
                producer.start();
                assertTrue("A new guest frame can be submitted while GPU presentation is held",flushed.await(2,TimeUnit.SECONDS));
                producer.join(2000);
                canvas[0].postKeyPressed(Canvas.KEY_FIRE); drain();
                assertTrue("Input callbacks remain responsive",canvas[0].keys>0);
            } finally { release.countDown(); assertTrue(done.await(10,TimeUnit.SECONDS)); }
            if(failure.get()!=null) throw new AssertionError(failure.get());
            assertEquals("Only the uploaded submission is counted",captured[0],captured[1]);
            assertEquals("Interpolation uses that submission's completion time",captured[2],captured[3]);
            assertSurfaceColor(surface,0xFF123456);
        } finally {
            release.countDown(); Canvas.setEnhancements(false,false,50);
            Displayable.setVirtualSize(oldW,oldH); Canvas.setGraphicsMode(oldMode,false);
        }
    }

    @Test public void loadProtectionShowsCurrentFrameWithoutChangingEnhancementSettings() throws Exception {
        int oldW=Displayable.getVirtualWidth(), oldH=Displayable.getVirtualHeight();
        Field mode=Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        int oldMode=mode.getInt(null);
        Field view=Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        Field renderer=Canvas.class.getDeclaredField("renderer"); renderer.setAccessible(true);
        Screen[] canvas=new Screen[1];
        CountDownLatch done=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        try(androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario=
                    androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1,false); Canvas.setScale(2,1,100); Canvas.setEnhancements(true,true,50);
                Displayable.setVirtualSize(128,160);
                canvas[0]=new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            });
            drain(); android.opengl.GLSurfaceView surface=(android.opengl.GLSurfaceView)view.get(canvas[0]);
            assertGreenSurface(surface); Object gl=renderer.get(canvas[0]);
            surface.queueEvent(() -> {
                try {
                    Field guard=gl.getClass().getDeclaredField("interpolationLoad"); guard.setAccessible(true);
                    ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard g=
                            (ru.playsoftware.j2meloader.runtime.InterpolationLoadGuard)guard.get(gl);
                    g.reset(); long now=System.nanoTime();
                    for(int i=0;i<3;i++) g.submitted(now,30_000_000,16_666_666);
                    assertFalse(g.allow(now,false));
                    canvas[0].flushBuffer(Image.createImage(128,160,0xFF123456),0,0);
                    ((android.opengl.GLSurfaceView.Renderer)gl).onDrawFrame(null);
                    Field pipeline=gl.getClass().getDeclaredField("enhancements"); pipeline.setAccessible(true);
                    javax.microedition.lcdui.graphics.EnhancementPipeline p=
                            (javax.microedition.lcdui.graphics.EnhancementPipeline)pipeline.get(gl);
                    assertNotNull(p); assertFalse("No synthetic redraw chain under pressure",p.animating());
                    Field failed=gl.getClass().getDeclaredField("enhancementFailed"); failed.setAccessible(true);
                    assertFalse("Not the error fallback",failed.getBoolean(gl));
                    for(String setting:new String[]{"fsrEnabled","interpolationEnabled"}) {
                        Field field=Canvas.class.getDeclaredField(setting); field.setAccessible(true);
                        assertTrue("Keep the user's selected enhancement",field.getBoolean(null));
                    }
                } catch(Throwable e) { failure.set(e); }
                finally { done.countDown(); }
            });
            assertTrue(done.await(10,TimeUnit.SECONDS));
            if(failure.get()!=null) throw new AssertionError(failure.get());
            assertSurfaceColor(surface,0xFF123456);
        } finally {
            Canvas.setEnhancements(false,false,50); Displayable.setVirtualSize(oldW,oldH);
            Canvas.setGraphicsMode(oldMode,false);
        }
    }

    @Test public void enhancedGeometryKeepsColoredCornersThroughResizeAndRotation() throws Exception {
        int oldW=Displayable.getVirtualWidth(), oldH=Displayable.getVirtualHeight();
        Field mode=Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        Field raw=Canvas.class.getDeclaredField("screenshotRawMode"); raw.setAccessible(true);
        int oldMode=mode.getInt(null); boolean oldRaw=raw.getBoolean(null);
        Screen[] canvas=new Screen[1];
        int[][] corners={{0xFFFF0000,0xFF00FF00,0xFF0000FF,0xFFFFFFFF},
                {0xFF0000FF,0xFFFF0000,0xFFFFFFFF,0xFF00FF00},
                {0xFFFFFFFF,0xFF0000FF,0xFF00FF00,0xFFFF0000},
                {0xFF00FF00,0xFFFFFFFF,0xFFFF0000,0xFF0000FF}};
        try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario=
                     androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            raw.setBoolean(null,false);
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1,false); Canvas.setScale(2,1,100);
                Canvas.setEnhancements(true,true,50); Displayable.setVirtualSize(128,160);
                canvas[0]=new Screen(); canvas[0].quadrants=true;
                activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            });
            for(int rotation=0;rotation<360;rotation+=90) {
                final int angle=rotation;
                scenario.onActivity(activity -> {
                    Displayable.setVirtualSize(angle==180?176:240,angle==180?220:320);
                    Canvas.setScreenRotation(angle); canvas[0].updateSize(); canvas[0].updateRenderingSettings();
                });
                drain();
                android.graphics.Bitmap picture=canvas[0].getScreenShot().blockingGet();
                try {
                    for(int i=0;i<4;i++) assertEquals("Rotation "+angle+", corner "+i,corners[angle/90][i],
                            picture.getPixel(picture.getWidth()*(i%2==0?1:9)/10,picture.getHeight()*(i<2?1:9)/10));
                } finally { picture.recycle(); }
            }
        } finally {
            raw.setBoolean(null,oldRaw); Canvas.setEnhancements(false,false,50);
            Canvas.setScreenRotation(0); Displayable.setVirtualSize(oldW,oldH); Canvas.setGraphicsMode(oldMode,false);
        }
    }

    @Test public void glesScreenshotRedrawsDiscardedBackBuffer() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field mode = Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        Field raw = Canvas.class.getDeclaredField("screenshotRawMode"); raw.setAccessible(true);
        Field view = Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        int oldMode = mode.getInt(null); boolean oldRaw = raw.getBoolean(null);
        Screen[] canvas = new Screen[1];
        try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario =
                     androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            raw.setBoolean(null, false);
            scenario.onActivity(activity -> {
                ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                Canvas.setGraphicsMode(1, false); Canvas.setScale(2, 1, 100);
                Displayable.setVirtualSize(128, 160);
                canvas[0] = new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                display.setCurrent(canvas[0]); Display.setForeground(true);
            });
            drain();
            android.opengl.GLSurfaceView surface = (android.opengl.GLSurfaceView) view.get(canvas[0]);
            assertGreenSurface(surface);
            // The swapped back buffer is not retained by contract. Model its discarded contents.
            CountDownLatch discarded = new CountDownLatch(1);
            surface.queueEvent(() -> {
                android.opengl.GLES20.glClearColor(0, 0, 0, 1);
                android.opengl.GLES20.glClear(android.opengl.GLES20.GL_COLOR_BUFFER_BIT);
                discarded.countDown();
            });
            assertTrue(discarded.await(5, TimeUnit.SECONDS));
            android.graphics.Bitmap picture = canvas[0].getScreenShot().blockingGet();
            try { assertEquals(0xFF00FF00, picture.getPixel(picture.getWidth()/2, picture.getHeight()/2)); }
            finally { picture.recycle(); }
        } finally {
            raw.setBoolean(null, oldRaw); Displayable.setVirtualSize(oldW, oldH);
            Canvas.setGraphicsMode(oldMode, false);
        }
    }

    @Test public void presentationChangesPreserveDirectlyFlushedFrameWithoutGuestPaint() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field copy = Canvas.class.getDeclaredField("offscreenCopy"); copy.setAccessible(true);
        try {
            Displayable.setVirtualSize(128, 160);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            Image frame = Image.createImage(128, 160, 0xFF123456);
            canvas.flushBuffer(frame, 0, 0); canvas.events.clear();
            for (int rotation : new int[]{90, 180, 270, 0}) {
                Canvas.setScreenRotation(rotation); Canvas.setScale(2, rotation == 90 ? 2 : 1, 100);
                Canvas.setFilterBitmap(rotation == 180);
                canvas.updateSize(); canvas.updateRenderingSettings(); drain();
                assertEquals("Host changes must not overwrite a directly flushed frame", 0xFF123456,
                        ((Image) copy.get(canvas)).getBitmap().getPixel(32, 32));
                assertTrue("No guest lifecycle/paint for presentation changes", canvas.events.isEmpty());
            }
            Display.setForeground(false); drain(); canvas.events.clear();
            canvas.updateSize(); canvas.updateRenderingSettings(); drain();
            assertEquals(0xFF123456, ((Image) copy.get(canvas)).getBitmap().getPixel(32, 32));
            assertTrue(canvas.events.isEmpty());
        } finally {
            Displayable.setVirtualSize(oldW, oldH); Canvas.setScreenRotation(0);
            Canvas.setScale(2, 1, 100); Canvas.setFilterBitmap(false);
        }
    }

    @Test public void flushedPixelsSurviveHostChangesAndSurfaceRecreationAcrossRenderers() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field mode = Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        int oldMode = mode.getInt(null);
        Field view = Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        try {
            for (int renderer : new int[]{0, 1, 3}) {
                Screen[] canvas = new Screen[1];
                try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario =
                             androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
                    scenario.onActivity(activity -> {
                        ContextHolder.setCurrentActivity(host); ContextHolder.setVk(null);
                        Canvas.setGraphicsMode(renderer, renderer != 1); Canvas.setScale(2, 1, 100);
                        Displayable.setVirtualSize(128, 160);
                        canvas[0] = new Screen(); activity.setContentView(canvas[0].getDisplayableView());
                        display.setCurrent(canvas[0]); Display.setForeground(true);
                    });
                    drain();
                    android.view.SurfaceView surface = (android.view.SurfaceView) view.get(canvas[0]);
                    assertGreenSurface(surface);
                    canvas[0].flushBuffer(Image.createImage(128, 160, 0xFF123456), 0, 0);
                    assertSurfaceColor(surface, 0xFF123456);
                    for (int rotation : new int[]{90, 180, 270, 0}) {
                        scenario.onActivity(activity -> {
                            Canvas.setScreenRotation(rotation); Canvas.setFilterBitmap(rotation == 90);
                            Canvas.setScale(2, rotation == 180 ? 2 : 1, 100);
                            canvas[0].updateSize(); canvas[0].updateRenderingSettings();
                        });
                        drain(); assertSurfaceColor(surface, 0xFF123456);
                    }
                    scenario.onActivity(activity -> surface.setVisibility(android.view.View.GONE));
                    android.os.SystemClock.sleep(250);
                    scenario.onActivity(activity -> surface.setVisibility(android.view.View.VISIBLE));
                    drain(); assertSurfaceColor(surface, 0xFF123456);
                }
            }
        } finally {
            Displayable.setVirtualSize(oldW, oldH); Canvas.setGraphicsMode(oldMode, false);
            Canvas.setScreenRotation(0); Canvas.setScale(2, 1, 100); Canvas.setFilterBitmap(false);
        }
    }

    private static void assertSurfaceColor(android.view.SurfaceView view, int expected) throws Exception {
        for (int attempt = 0; attempt < 30; attempt++) {
            if (view.getWidth() > 0 && view.getHeight() > 0 && view.getHolder().getSurface().isValid()) {
                android.graphics.Bitmap frame = android.graphics.Bitmap.createBitmap(view.getWidth(), view.getHeight(),
                        android.graphics.Bitmap.Config.ARGB_8888);
                CountDownLatch ready = new CountDownLatch(1);
                int[] result = {-1};
                android.view.PixelCopy.request(view, frame, code -> { result[0] = code; ready.countDown(); },
                        new android.os.Handler(android.os.Looper.getMainLooper()));
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                int pixel = frame.getPixel(frame.getWidth() / 2, frame.getHeight() / 2); frame.recycle();
                if (result[0] == android.view.PixelCopy.SUCCESS && pixel == expected) return;
            }
            android.os.SystemClock.sleep(100);
        }
        fail("The actual GLES surface must contain the current guest color: " + Integer.toHexString(expected));
    }

    @Test public void startCompletionPublishesSizeShowAndPaintWithoutSurface() throws Exception {
        Screen canvas = screen(); display.setCurrent(canvas); canvas.repaint(); canvas.serviceRepaints(); drain();
        assertFalse(canvas.isShown()); assertTrue(canvas.events.isEmpty());
        Display.setForeground(true); drain();
        assertTrue(canvas.isShown());
        assertEquals(java.util.Arrays.asList("size", "show", "paint"), canvas.events);
        assertEquals(0, canvas.painted);
        Field image = Canvas.class.getDeclaredField("offscreenCopy"); image.setAccessible(true);
        assertEquals(0xFF00FF00, ((Image) image.get(canvas)).getBitmap().getPixel(0, 0));
    }

    @Test public void synchronousFramesAreNotDiscardedWhileHostSurfaceIsMissing() throws Exception {
        Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
        for (int frame = 1; frame <= 30; frame++) {
            canvas.frame = frame; canvas.repaint(); canvas.serviceRepaints();
            assertEquals("Frame-dependent initialization must not be skipped", frame, canvas.painted);
        }
    }

    @Test public void pauseResumeAndRepeatedResumeHaveBalancedNotifications() throws Exception {
        Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
        Display.setForeground(false); drain();
        canvas.frame = 1; canvas.repaint(); canvas.serviceRepaints(); drain();
        assertFalse(canvas.isShown()); assertEquals(0, canvas.painted);
        Display.setForeground(true); Display.setForeground(true); drain();
        assertEquals(1, canvas.painted);
        assertEquals(2, Collections.frequency(canvas.events, "show"));
        assertEquals(1, Collections.frequency(canvas.events, "hide"));
    }

    @Test public void switchingScreensSuppressesOldPaintAndInput() throws Exception {
        Screen first = screen(), second = screen();
        display.setCurrent(first); Display.setForeground(true); drain();
        display.setCurrent(second); drain();
        first.frame = 7; first.repaint(); first.serviceRepaints(); first.postKeyPressed(Canvas.KEY_NUM5);
        second.postKeyPressed(Canvas.KEY_NUM5); drain();
        assertFalse(first.isShown()); assertTrue(second.isShown());
        assertEquals(0, first.painted); assertEquals(0, first.keys); assertEquals(1, second.keys);
        assertEquals(1, Collections.frequency(first.events, "hide"));
    }

    @Test public void hiddenRequestsCannotWedgeLaterRepaints() throws Exception {
        Screen canvas = screen();
        for (int i = 0; i < 20; i++) canvas.repaint();
        display.setCurrent(canvas); Display.setForeground(true); drain();
        canvas.frame = 2; canvas.repaint(); canvas.serviceRepaints();
        assertEquals(2, canvas.painted);
        display.setCurrent(null); drain(); assertFalse(canvas.isShown());
    }

    @Test public void rapidSelectionDoesNotResurrectAnObsoleteCanvas() throws Exception {
        Screen first = screen(), second = screen();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        Display.postEvent(RunnableEvent.getInstance(() -> {
            entered.countDown();
            try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }));
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        try {
            Display.setForeground(true); display.setCurrent(first); display.setCurrent(second);
        } finally { release.countDown(); }
        drain(); assertFalse(first.isShown()); assertTrue(second.isShown());
        assertFalse(first.events.contains("paint"));
    }

    @Test public void failingShowCallbackDoesNotLoseAutomaticRepaint() throws Exception {
        Screen canvas = screen(); canvas.failShow = true;
        display.setCurrent(canvas); Display.setForeground(true); drain();
        assertEquals(0, canvas.painted);
    }

    @Test public void sizeCallbackCanSelectAnotherScreenWithoutShowingOldOne() throws Exception {
        Screen first = screen(), second = screen();
        first.onSize = () -> display.setCurrent(second);
        display.setCurrent(first); Display.setForeground(true); drain(); drain();
        assertFalse(first.isShown()); assertTrue(second.isShown());
        assertFalse(first.events.contains("show")); assertFalse(first.events.contains("paint"));
        assertSame(second, host.getCurrent());
    }

    @Test public void showCallbackCanSelectAnotherScreen() throws Exception {
        Screen first = screen(), second = screen();
        first.onShow = () -> display.setCurrent(second);
        display.setCurrent(first); Display.setForeground(true); drain(); drain();
        assertFalse(first.isShown()); assertTrue(second.isShown());
        assertFalse(first.events.contains("paint"));
        assertEquals(1, Collections.frequency(first.events, "hide"));
        assertSame(second, host.getCurrent());
    }

    @Test public void formRoundTripRestoresCanvasWithoutASecondSizeNotification() throws Exception {
        Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
        Form form = new Form("Test form"); display.setCurrent(form); drain();
        assertFalse(canvas.isShown()); assertSame(form, host.getCurrent());
        display.setCurrent(canvas); drain();
        assertTrue(canvas.isShown()); assertSame(canvas, host.getCurrent());
        assertEquals(1, Collections.frequency(canvas.events, "size"));
        assertEquals(2, Collections.frequency(canvas.events, "show"));
    }

    @Test public void immediateModeDoesNotRunLifecycleWhileDisplayIsLocked() throws Exception {
        Screen first = screen(), second = screen();
        EventQueue.setImmediate(true);
        CountDownLatch changed = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean completedInsideCallback = new java.util.concurrent.atomic.AtomicBoolean();
        first.onShow = () -> {
            Thread worker = new Thread(() -> { display.setCurrent(second); changed.countDown(); });
            worker.start();
            try { completedInsideCallback.set(changed.await(3, TimeUnit.SECONDS)); }
            catch (InterruptedException e) { throw new AssertionError(e); }
        };
        display.setCurrent(first); Display.setForeground(true); drain(); drain();
        assertTrue("Guest callbacks must not hold the Display monitor", completedInsideCallback.get());
        assertEquals(0, changed.getCount()); assertTrue(second.isShown());
        assertFalse(first.isShown()); assertSame(second, host.getCurrent());
    }

    @Test public void clearingCanvasViewReleasesOverlayBeforeNativeScreenAndReattaches() throws Exception {
        int oldW = Displayable.getVirtualWidth(), oldH = Displayable.getVirtualHeight();
        Field mode = Canvas.class.getDeclaredField("graphicsMode"); mode.setAccessible(true);
        Field view = Canvas.class.getDeclaredField("innerView"); view.setAccessible(true);
        Field visible = javax.microedition.lcdui.overlay.OverlayView.class.getDeclaredField("visible");
        visible.setAccessible(true);
        Field layers = javax.microedition.lcdui.overlay.OverlayView.class.getDeclaredField("layers");
        layers.setAccessible(true);
        int oldMode = mode.getInt(null);
        try {
            for (int renderer : new int[]{0, 1, 3}) {
                Canvas.setGraphicsMode(renderer, renderer != 1);
                Canvas.setScale(2, 1, 100);
                Displayable.setVirtualSize(128, 160);
                Screen[] canvas = new Screen[1];
                try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario =
                             androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
                    scenario.onActivity(activity -> {
                        ContextHolder.setCurrentActivity(host);
                        canvas[0] = new Screen();
                        activity.setContentView(canvas[0].getDisplayableView());
                        display.setCurrent(canvas[0]); Display.setForeground(true);
                    });
                    drain(); assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
                    assertTrue(visible.getBoolean(host.binding.overlayView));
                    scenario.onActivity(activity -> {
                        canvas[0].clearDisplayableView();
                        activity.setContentView(new android.widget.TextView(activity));
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    assertFalse("Old Canvas controls must not cover a native screen",
                            visible.getBoolean(host.binding.overlayView));
                    assertTrue("Old soft bar and LCD layers must be detached",
                            ((java.util.List<?>) layers.get(host.binding.overlayView)).isEmpty());
                    scenario.onActivity(activity -> activity.setContentView(canvas[0].getDisplayableView()));
                    drain(); assertGreenSurface((android.view.SurfaceView) view.get(canvas[0]));
                    assertTrue("Returning to Canvas restores the overlay",
                            visible.getBoolean(host.binding.overlayView));
                    scenario.onActivity(activity -> canvas[0].clearDisplayableView());
                }
            }
        } finally { mode.setInt(null, oldMode); Displayable.setVirtualSize(oldW, oldH); }
    }

    private javax.microedition.lcdui.game.GameCanvas gameCanvas(boolean suppress) throws Exception {
        javax.microedition.lcdui.game.GameCanvas[] result = new javax.microedition.lcdui.game.GameCanvas[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                result[0] = new javax.microedition.lcdui.game.GameCanvas(suppress));
        display.setCurrent(result[0]); Display.setForeground(true); drain();
        return result[0];
    }

    @Test public void gameCanvasLatchesShortPressesUntilNextPoll() throws Exception {
        for (boolean suppress : new boolean[]{false, true}) {
            javax.microedition.lcdui.game.GameCanvas canvas = gameCanvas(suppress);
            canvas.postKeyPressed(Canvas.KEY_NUM5);
            canvas.postKeyReleased(Canvas.KEY_NUM5);
            assertEquals("A complete tap between frames must not disappear",
                    javax.microedition.lcdui.game.GameCanvas.FIRE_PRESSED, canvas.getKeyStates());
            assertEquals("A released tap is reported once", 0, canvas.getKeyStates());
        }
    }

    @Test public void remappedTouchKeysReachGuestCanvasCallbacksInBothOrientations() throws Exception {
        List<String> inputs = Collections.synchronizedList(new ArrayList<>());
        Screen[] target = new Screen[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> target[0] = new Screen() {
            protected void keyPressed(int code) { inputs.add("+" + code); }
            protected void keyReleased(int code) { inputs.add("-" + code); }
        });
        display.setCurrent(target[0]); Display.setForeground(true); drain();
        ru.playsoftware.j2meloader.config.ProfileModel profile = new ru.playsoftware.j2meloader.config.ProfileModel();
        profile.touchLayout = 1; profile.touchGamepadMappings = new java.util.HashMap<>();
        for (int[] size : new int[][]{{360,640},{640,360}}) {
            for (int code : new int[]{-1,-2,-3,-4,-5,-6,-7,48,49,50,51,52,53,54,55,56,57,42,35}) {
                inputs.clear(); profile.touchGamepadMappings.put("action_top", code);
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    ru.playsoftware.j2meloader.input.TouchDeck deck = new ru.playsoftware.j2meloader.input.TouchDeck(profile,1,
                            new ru.playsoftware.j2meloader.input.TouchDeck.Sink() {
                        public void press(int key) { target[0].postKeyPressed(key); }
                        public void release(int key) { target[0].postKeyReleased(key); }
                        public void repeat(int key) { target[0].postKeyRepeated(key); }
                        public void feedback() { } public void invalidate() { }
                    });
                    deck.layout(size[0],size[1]);
                    for (ru.playsoftware.j2meloader.input.TouchDeck.Key key : deck.getKeys()) if ("action_top".equals(key.id)) {
                        deck.down(0,key.bounds.centerX(),key.bounds.centerY()); deck.up(0);
                    }
                    deck.cancel();
                });
                drain();
                int expected = javax.microedition.lcdui.keyboard.KeyMapper.convertKeyCode(code);
                assertEquals(java.util.Arrays.asList("+" + expected,"-" + expected), inputs);
            }
        }
    }

    @Test public void gameCanvasKeepsHeldKeysAndIndependentAliases() throws Exception {
        javax.microedition.lcdui.game.GameCanvas canvas = gameCanvas(true);
        int left = javax.microedition.lcdui.game.GameCanvas.LEFT_PRESSED;
        canvas.postKeyPressed(Canvas.KEY_LEFT);
        canvas.postKeyPressed(Canvas.KEY_NUM4);
        assertEquals(left, canvas.getKeyStates());
        canvas.postKeyReleased(Canvas.KEY_LEFT);
        assertEquals("Releasing one alias must not release the other", left, canvas.getKeyStates());
        assertEquals("Polling does not release a held key", left, canvas.getKeyStates());
        canvas.postKeyRepeated(Canvas.KEY_NUM4);
        canvas.postKeyReleased(Canvas.KEY_NUM4);
        assertEquals("Repeat is not a new press", 0, canvas.getKeyStates());
    }

    @Test public void gameCanvasLatchesMultipleActionsAcrossThreads() throws Exception {
        javax.microedition.lcdui.game.GameCanvas canvas = gameCanvas(true);
        for (int i = 0; i < 100; i++) {
            Thread input = new Thread(() -> {
                canvas.postKeyPressed(Canvas.KEY_NUM2);
                canvas.postKeyPressed(Canvas.KEY_NUM5);
                canvas.postKeyReleased(Canvas.KEY_NUM2);
                canvas.postKeyReleased(Canvas.KEY_NUM5);
            });
            input.start(); input.join(2000);
            assertFalse(input.isAlive());
            assertEquals(javax.microedition.lcdui.game.GameCanvas.UP_PRESSED
                    | javax.microedition.lcdui.game.GameCanvas.FIRE_PRESSED, canvas.getKeyStates());
            assertEquals(0, canvas.getKeyStates());
        }
    }

    @Test public void gameCanvasDoesNotReportKeysWhileHiddenOrReplayThemOnResume() throws Exception {
        javax.microedition.lcdui.game.GameCanvas canvas = gameCanvas(true);
        canvas.postKeyPressed(Canvas.KEY_NUM5);
        Display.setForeground(false); drain();
        assertEquals("Hidden canvases report no keys", 0, canvas.getKeyStates());
        canvas.postKeyPressed(Canvas.KEY_NUM4);
        canvas.postKeyReleased(Canvas.KEY_NUM4);
        Display.setForeground(true); drain();
        assertEquals("Resume must not replay stale keys", 0, canvas.getKeyStates());
        canvas.postKeyReleased(Canvas.KEY_NUM5);
        assertEquals(0, canvas.getKeyStates());
        canvas.postKeyPressed(Canvas.KEY_NUM5);
        assertEquals(javax.microedition.lcdui.game.GameCanvas.FIRE_PRESSED, canvas.getKeyStates());
    }

    @Test public void gameCanvasFlushAndKeyPollingSurvivePauseWithoutSurface() throws Exception {
        Field fullscreen = Canvas.class.getDeclaredField("forceFullscreen"); fullscreen.setAccessible(true);
        boolean oldFullscreen = fullscreen.getBoolean(null);
        javax.microedition.lcdui.game.GameCanvas[] result = new javax.microedition.lcdui.game.GameCanvas[1];
        try {
            fullscreen.setBoolean(null, true);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    result[0] = new javax.microedition.lcdui.game.GameCanvas(true));
        } finally { fullscreen.setBoolean(null, oldFullscreen); }
        javax.microedition.lcdui.game.GameCanvas canvas = result[0];
        display.setCurrent(canvas); Display.setForeground(true); drain();
        Graphics g = canvas.getGraphics(); g.setColor(0xFF0000);
        g.fillRect(0, 0, canvas.getWidth(), canvas.getHeight()); canvas.flushGraphics();
        Field image = Canvas.class.getDeclaredField("offscreenCopy"); image.setAccessible(true);
        assertEquals(0xFFFF0000, ((Image) image.get(canvas)).getBitmap().getPixel(0, 0));
        canvas.postKeyPressed(Canvas.KEY_NUM5);
        assertEquals(javax.microedition.lcdui.game.GameCanvas.FIRE_PRESSED, canvas.getKeyStates());
        Display.setForeground(false); drain(); Display.setForeground(true); drain();
        assertEquals(0, canvas.getKeyStates()); assertTrue(canvas.isShown());
        assertEquals(0xFFFF0000, ((Image) image.get(canvas)).getBitmap().getPixel(0, 0));
    }

    @Test public void alertDeferredByPauseAppearsOnResumeOnlyOnce() throws Exception {
        TestAlert alert = new TestAlert();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        ViewHandler.postEvent(() -> {
            entered.countDown();
            try { release.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        try {
            display.setCurrent(alert); Display.setForeground(true); drain();
            Display.setForeground(false); drain();
        } finally { release.countDown(); }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        assertEquals(0, alert.shows);
        Display.setForeground(true); drain();
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        assertEquals(1, alert.shows);
        Display.setForeground(false); drain(); Display.setForeground(true); drain();
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        assertEquals(1, alert.shows);
    }

    @Test public void fullscreenChangeWhileHiddenDeliversSizeBeforeNextPaint() throws Exception {
        Field ratio = Canvas.class.getDeclaredField("scaleRatio"); ratio.setAccessible(true);
        int oldRatio = ratio.getInt(null);
        try {
            ratio.setInt(null, 100);
            Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
            Display.setForeground(false); drain(); canvas.events.clear();
            canvas.setFullScreenMode(false); drain();
            assertTrue(canvas.events.isEmpty());
            Display.setForeground(true); drain();
            assertEquals(java.util.Arrays.asList("size", "show", "paint"), canvas.events);
        } finally { ratio.setInt(null, oldRatio); }
    }

    @Test public void queuedPaintDiscardedWhileHiddenDoesNotBlockNextFrame() throws Exception {
        Screen canvas = screen(); display.setCurrent(canvas); Display.setForeground(true); drain();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        Display.getEventQueue().postEventQueued(RunnableEvent.getInstance(() -> {
            entered.countDown();
            try { release.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }));
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        try {
            canvas.frame = 1; canvas.repaint(); Display.setForeground(false);
        } finally { release.countDown(); }
        drain(); assertEquals(0, canvas.painted);
        Display.setForeground(true); drain();
        canvas.frame = 2; canvas.repaint(); canvas.serviceRepaints();
        assertEquals(2, canvas.painted);
    }
}
