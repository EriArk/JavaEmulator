// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.graphics.Canvas;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.input.*;

/** Deterministic main-thread callbacks and generated one-pixel packets. */
public final class LifecycleProbe {
    private static int passed, failed;

    private interface Check { void run() throws Exception; }

    private static void test(String name, Check check) {
        try {
            check.run();
            System.out.println("PASS " + name);
            passed++;
        } catch (Throwable t) {
            System.out.println("FAIL " + name + " " + t);
            failed++;
        } finally {
            Handler.queue.clear();
        }
    }

    private static void expect(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected " + expected + ", got " + actual);
    }

    private static void drain() {
        while (!Handler.queue.isEmpty()) Handler.queue.remove().run();
    }

    private static final class Game extends HandheldActivity {
        final List<String> input = new ArrayList<>();
        final List<Boolean> pauses = new ArrayList<>();
        int stops;
        boolean fresh, done;
        ProfileModel settings;

        protected int width() { return 320; }
        protected int height() { return 240; }
        protected boolean frame(int[] pixels) {
            if (!fresh) return false;
            fresh = false;
            return true;
        }
        protected boolean exited() { return done; }
        protected void setSpeed(int speed) {}
        protected void pauseCore(boolean paused) { pauses.add(paused); }
        protected void stopCore() { stops++; }
        protected boolean usesStylus() { return true; }
        protected void stylus(float x,float y,boolean down) { input.add("pen " + down); }
        protected void guestAxes(float x,float y,float rx,float ry) { input.add("axis " + x); }
        protected ControllerInput.Sink keys() {
            return new ControllerInput.Sink() {
                public void press(int code) { input.add("+" + code); }
                public void repeat(int code) { input.add("=" + code); }
                public void release(int code) { input.add("-" + code); }
            };
        }
        protected void configureProfile(ProfileModel p) { settings = p; }
        Game prepare() throws IOException {
            prepareSession(new File("probe-game"));
            return this;
        }
        Game play(boolean show) throws IOException {
            prepare();
            settings.showFps = show;
            sessionStarted("probe");
            onResume();
            onWindowFocusChanged(true);
            input.clear();
            return this;
        }
        Object field(String name) throws Exception {
            Field f = HandheldActivity.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(this);
        }
        HandheldScreen screen() throws Exception { return (HandheldScreen)field("screen"); }
        FpsCounter hud() throws Exception { return (FpsCounter)field("fpsHud"); }
        void draw(boolean delivered) throws Exception {
            fresh = delivered;
            screen().onDraw(new Canvas());
        }
        void hold() throws Exception {
            dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,19,0));
            dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,96,0));
            physicalAxes(1,0,0,0);
            screen().onTouchEvent(new MotionEvent());
        }
        void checkReleased() {
            expect(List.of("+1","+2","axis 1.0","pen true","axis 0.0","pen false","-1","-2"),input);
        }
    }

    private static void tick(FpsCounter hud, long elapsed, String label) {
        expect(1, hud.timers.size());
        SystemClock.now += elapsed;
        hud.timers.remove(0).run();
        expect(label, hud.getText());
        expect(1, hud.timers.size());
    }

    private static void hidden(FpsCounter hud) {
        expect(View.GONE, hud.getVisibility());
        expect(0, hud.timers.size());
    }

    private static void gameplay() {
        test("20 deliveries in 60 draws, static scene, late sample and resume", () -> {
            Game g = new Game().play(true);
            for (int i=0; i<60; i++) g.draw(i%3 == 0);
            tick(g.hud(),1000,"20 FPS");
            g.draw(false);
            tick(g.hud(),1000,"0 FPS");
            g.onPause();
            hidden(g.hud());
            g.draw(true);
            expect(20L,g.presentedFrames());
            SystemClock.now += 12000;
            g.onResume();
            expect("… FPS",g.hud().getText());
            for (int i=0; i<25; i++) g.draw(true);
            tick(g.hud(),1250,"20 FPS");
            g.onDestroy();
        });
        test("gameplay preview undo refreshes Show FPS without a focus change", () -> {
            Game g = new Game().play(false);
            hidden(g.hud());
            g.openMenu();
            Method settings = HandheldActivity.class.getDeclaredMethod("settings");
            settings.setAccessible(true);
            ProfileModel draft = new ProfileModel();
            draft.showFps = true;
            ((GameSettingsPages)settings.invoke(g)).host.preview(draft);
            drain();
            expect(View.VISIBLE, g.hud().getVisibility());
            ((SettingsPreviewBar)g.field("preview")).undo.run();
            expect(false,g.settings.showFps);
            hidden(g.hud());
            g.onDestroy();
        });
        test("held direction, action, axes and stylus released on focus loss", () -> {
            Game g = new Game().play(true);
            g.hold();
            g.onWindowFocusChanged(false);
            g.checkReleased();
            hidden(g.hud());
            expect(false,g.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,96,0)));
            g.onWindowFocusChanged(true);
            expect("… FPS", g.hud().getText());
            g.onDestroy();
        });
        test("in-place rotation clears input and retains producer", () -> {
            Game g = new Game().play(true);
            g.hold();
            g.draw(true);
            g.onConfigurationChanged(new android.content.res.Configuration());
            g.checkReleased();
            tick(g.hud(),1000,"1 FPS");
            g.onDestroy();
        });
        test("controller touch zone is lifted on focus loss", () -> {
            Game g = new Game().play(true);
            g.settings.controllerTouchZones.put(96,new float[]{.5f,.5f,.1f});
            g.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,96,0));
            g.onWindowFocusChanged(false);
            expect(List.of("pen true","axis 0.0","pen false"),g.input);
            g.onDestroy();
        });
        test("menu, focus and background transitions pause the core once", () -> {
            Game g = new Game().play(true);
            g.pauses.clear();
            g.openMenu();
            g.onWindowFocusChanged(false);
            g.onPause();
            ((GameMenuDialog)g.field("menu")).dismiss();
            drain();
            g.onResume();
            hidden(g.hud());
            g.onWindowFocusChanged(true);
            expect(List.of(true,false),g.pauses);
            g.onDestroy();
        });
        test("queued menu dismissal cannot resume a restarting game", () -> {
            Game g = new Game().play(true);
            g.openMenu();
            ((GameMenuDialog)g.field("menu")).dismiss();
            g.recreate();
            drain();
            hidden(g.hud());
            expect(true,g.screen().paused);
            g.onDestroy();
        });
        test("a failure stays paused across focus and resume", () -> {
            Game g = new Game().play(true);
            g.fail("generated failure");
            g.onWindowFocusChanged(false);
            g.onPause();
            g.onResume();
            g.onWindowFocusChanged(true);
            hidden(g.hud());
            expect(true,g.screen().paused);
            g.onDestroy();
        });
        test("release with repeat count and canceled menu key", () -> {
            Game g = new Game().play(true);
            g.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,96,0));
            g.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,96,2));
            g.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,96,2));
            expect(List.of("+2","=2","-2"),g.input);
            KeyEvent back = new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK,0);
            back.canceled = true;
            g.dispatchKeyEvent(back);
            expect(null,g.field("menu"));
            g.onDestroy();
        });
        test("exit callback stops sampling before Android pauses", () -> {
            Game g = new Game().play(true);
            g.done = true;
            g.draw(true);
            drain();
            expect(true,g.isFinishing());
            hidden(g.hud());
            expect(true,g.pauses.get(g.pauses.size()-1));
            g.onPause();
            g.onDestroy();
            expect(1,g.stops);
        });
        test("late ready cannot replace the newer session", () -> {
            Game old = new Game().prepare();
            Game current = new Game().play(true);
            old.sessionStarted("late");
            expect(1,old.stops);
            expect(null,old.field("fpsHud"));
            old.onDestroy();
            current.draw(true);
            tick(current.hud(),1000,"1 FPS");
            current.onDestroy();
            expect(1,current.stops);
        });
        test("switch and destroy do not revive the old HUD", () -> {
            Game old = new Game().play(true);
            Game current = new Game().play(false);
            old.onWindowFocusChanged(true);
            old.onDestroy();
            hidden(old.hud());
            hidden(current.hud());
            expect(1,old.stops);
            current.onDestroy();
        });
    }
    private static void hud() {
        test("shared HUD rebases after another window takes focus", () -> {
            Game owner = new Game();
            owner.onWindowFocusChanged(true);
            long[] source = {1};
            FpsCounter hud = new FpsCounter(new FrameLayout(owner), () -> source[0]);
            hud.active(true,true);
            source[0] += 37;
            tick(hud,1000,"37 source FPS");
            owner.onWindowFocusChanged(false);
            hud.onWindowFocusChanged(false);
            hidden(hud);
            source[0] += 1000;
            owner.onWindowFocusChanged(true);
            hud.onWindowFocusChanged(true);
            source[0] += 12;
            tick(hud,1000,"12 source FPS");
            source[0] = 0;
            tick(hud,1000,"… source FPS");
            hud.active(false);
        });
        test("detached or canceled callback cannot rearm the timer", () -> {
            Game g = new Game().play(true);
            FpsCounter hud = g.hud();
            Runnable old = hud.timers.get(0);
            hud.detach();
            old.run();
            expect(0,hud.timers.size());
            hud.attach();
            tick(hud,1000,"0 FPS");
            hud.active(false);
            old.run();
            hidden(hud);
            g.onDestroy();
        });
        test("source and movie labels update without adding callbacks", () -> {
            Game g = new Game().play(true);
            g.draw(true);
            tick(g.hud(),1000,"1 FPS");
            g.hud().active(true,true);
            expect("1 source FPS",g.hud().getText());
            g.setMovieRate("24");
            expect("1 display FPS · SWF 24",g.hud().getText());
            tick(g.hud(),1000,"0 display FPS · SWF 24");
            g.onDestroy();
        });
    }

    private static final class Events implements NativeHandheldProcess.Listener {
        int exits;
        public void ready(int w,int h) {}
        public void finished() { exits++; }
        public void legacy() { throw new AssertionError(); }
        public void failed(String error) { throw new AssertionError(error); }
        public void saved(String error) { throw new AssertionError(); }
    }

    private static void packets(NativeHandheldProcess machine,String script) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        for (char type : script.toCharArray()) {
            out.writeByte(type);
            int[] data;
            switch (type) {
                case 'R': data = new int[]{1,1}; break;
                case 'F': data = new int[]{42}; break;
                case 'A': data = new int[]{7,8}; break;
                case 'P': case 'X': data = new int[0]; break;
                default: throw new AssertionError(type);
            }
            out.writeInt(Integer.reverseBytes(data.length * 4));
            for (int value : data) out.writeInt(Integer.reverseBytes(value));
        }
        Method read = NativeHandheldProcess.class.getDeclaredMethod("receive",DataInputStream.class);
        read.setAccessible(true);
        try {
            read.invoke(machine,new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        } catch (InvocationTargetException e) { throw new AssertionError(e.getCause()); }
    }

    private static void nativeChannel() {
        test("screen announcement never fabricates a frame", () -> {
            try (NativeHandheldProcess m = new NativeHandheldProcess(new Events())) {
                packets(m,"RFRX");
                expect(false,m.frame(new int[1]));
            }
        });
        test("frame size mismatch does not consume a buffer", () -> {
            try (NativeHandheldProcess m = new NativeHandheldProcess(new Events())) {
                packets(m,"RFX");
                expect(false,m.frame(new int[0]));
                expect(false,m.frame(new int[2]));
                int[] pixel = new int[1];
                expect(true,m.frame(pixel));
                expect(42,pixel[0]);
                expect(false,m.frame(pixel));
            }
        });
        test("close drops queued pixels and listener work", () -> {
            Events events = new Events();
            NativeHandheldProcess m = new NativeHandheldProcess(events);
            packets(m,"RFX");
            m.close();
            drain();
            expect(0,events.exits);
            expect(false,m.frame(new int[1]));
        });
        for (boolean realtime : new boolean[]{false,true}) {
            test("drain PCM while waiting for pause acknowledgement, realtime=" + realtime, () -> {
                AudioTrack.fail = 0;
                AudioTrack.samples.clear();
                try (NativeHandheldProcess m = new NativeHandheldProcess(new Events(),realtime)) {
                    // In-memory command sink. The reader gets A before the P acknowledgement.
                    Field process = NativeHandheldProcess.class.getDeclaredField("process");
                    process.setAccessible(true);
                    process.set(m,new Process() {
                        public OutputStream getOutputStream() { return OutputStream.nullOutputStream(); }
                        public InputStream getInputStream() { return InputStream.nullInputStream(); }
                        public InputStream getErrorStream() { return InputStream.nullInputStream(); }
                        public int waitFor() { return 0; }
                        public int exitValue() { return 0; }
                        public void destroy() {}
                    });
                    m.command('P',1,0);
                    packets(m,"RAFPX");
                    expect(true,m.frame(new int[1]));
                    expect(List.of(),AudioTrack.samples);
                }
            });
        }
        for (int failure=0; failure<=5; failure++) {
            int mode = failure;
            test("PCM, pause, frame and exit with audio fault " + mode, () -> {
                AudioTrack.fail = mode;
                AudioTrack.releases = AudioTrack.flushes = AudioTrack.writes = 0;
                AudioTrack.samples.clear();
                Events events = new Events();
                try (NativeHandheldProcess m = new NativeHandheldProcess(events,true)) {
                    packets(m,"RAPAFX");
                    drain();
                    expect(1,events.exits);
                    expect(true,m.frame(new int[1]));
                    expect(1,AudioTrack.releases);
                    if (mode==0) {
                        expect(1,AudioTrack.flushes);
                        expect(List.of(7,7),AudioTrack.samples);
                    }
                }
            });
        }
    }

    public static void main(String[] args) {
        gameplay();
        hud();
        nativeChannel();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed != 0) throw new AssertionError("Lifecycle checks failed");
    }
}
