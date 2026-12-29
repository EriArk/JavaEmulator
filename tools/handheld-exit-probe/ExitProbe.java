// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.graphics.Canvas;
import android.os.Handler;
import android.widget.Toast;
import io.github.eriark.abyssme.didj.DidjActivity;
import io.github.eriark.abyssme.gp2x.PlayerHost;
import io.github.eriark.abyssme.gp2x.TestCore;
import io.github.eriark.abyssme.palm.ZodiacActivity;
import io.github.eriark.abyssme.zaurus.ZaurusActivity;
import io.github.eriark.abyssme.zodiac.bridge.BuildConfig;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.UTF_8;
import static ru.playsoftware.j2meloader.ui.NativeMenuAlertBuilder.errors;

/** Feed real runner listeners through an in-memory pipe and exercise the shared draw loop. */
public final class ExitProbe {
    private static HandheldActivity host;
    private static NativeHandheldProcess machine;
    private static NativeHandheldProcess.Listener listener;
    private static ProcessBuilder.Child child;
    private static int passed, total;

    interface Check { void run() throws Exception; }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void test(String name, Check check) throws Exception {
        total++;
        try {
            check.run();
            passed++;
            System.out.println("PASS " + name);
        } catch (Exception | AssertionError e) {
            System.out.println("FAIL " + name + " " + e);
        } finally {
            if (host != null && !host.isDestroyed()) host.onDestroy();
            if (machine != null) machine.close();
            if (child != null) {
                child.destroy();
                child.join();
            }
            check(ProcessBuilder.starts.isEmpty(), "Unclaimed process");
            host = null;
            machine = null;
            listener = null;
            child = null;
            Handler.queue.clear();
            errors.clear();
            Toast.messages = 0;
        }
    }

    private static Object field(Class<?> type, Object owner, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
    private static HandheldScreen screen() throws Exception {
        return (HandheldScreen)field(HandheldActivity.class, host, "screen");
    }
    private static NativeHandheldProcess process() throws Exception {
        return (NativeHandheldProcess)field(host.getClass(), host, "machine");
    }
    private static Runnable callback() throws InterruptedException {
        Runnable r = Handler.queue.poll(2, TimeUnit.SECONDS);
        check(r != null, "Missing UI event");
        return r;
    }
    private enum Player { Didj, Zodiac, Zaurus }
    private static Runnable prepare(Player player, boolean portable) throws Exception {
        BuildConfig.PORTABLE = portable;
        host = player == Player.Didj ? new DidjActivity() :
                player == Player.Zodiac ? new ZodiacActivity() : new ZaurusActivity();
        host.onCreate(null);
        host.onResume();
        host.onWindowFocusChanged(true);
        return callback();
    }
    private static void start(Runnable action) throws Exception {
        action.run();
        machine = process();
        if (machine != null) {
            child = ProcessBuilder.starts.poll(2, TimeUnit.SECONDS);
            check(child != null, "No child");
            listener = (NativeHandheldProcess.Listener)field(NativeHandheldProcess.class, machine, "listener");
        }
    }
    private static void launch(Player player, boolean portable, boolean destroyFirst) throws Exception {
        Runnable action = prepare(player, portable);
        if (destroyFirst) host.onDestroy();
        start(action);
        check((machine == null) == destroyFirst && screen() == null && errors.isEmpty(),
                "Unexpected launch state " + errors);
    }
    private static void switchGame(Player player, boolean beforeLaunch) throws Exception {
        Runnable action = prepare(player, true);
        if (!beforeLaunch) {
            start(action);
            child.ready(host instanceof ZaurusActivity ? 640 : 320, host instanceof ZaurusActivity ? 480 : 240);
            action = callback();
        }
        PlayerHost current = new PlayerHost("gp2x");
        try {
            if (beforeLaunch) start(action);
            else action.run();
            check(!current.isFinishing() && TestCore.stops == 0 && host.isFinishing(), "New game displaced");
            check(process() == null && (child == null || !child.isAlive()) && screen() == null
                    && errors.isEmpty(), "Superseded launch still active");
            checkFiles();
        } finally {
            current.onDestroy();
        }
    }
    private static void checkFiles() {
        if (host instanceof DidjActivity) {
            check(!Files.exists(host.getCacheDir().toPath().resolve("didj-session")), "Session tree retained");
            check(Files.isDirectory(host.getCacheDir().toPath().resolve("userdata/Didj/Data/MDL")), "Removed user data");
        }
    }
    private static void ready() throws Exception {
        child.ready(host instanceof ZaurusActivity ? 640 : 320, host instanceof ZaurusActivity ? 480 : 240);
        callback().run();
        check(screen() != null && !screen().paused, "Screen did not start");
    }
    private static void replay() {
        listener.ready(17, 19);
        listener.failed("late failure");
        listener.finished();
        listener.saved(null);
        listener.legacy();
    }
    private static void pending(Player player, boolean finish) throws Exception {
        launch(player, true, false);
        child.ready(host instanceof ZaurusActivity ? 640 : 320, host instanceof ZaurusActivity ? 480 : 240);
        Runnable stale = callback();
        if (finish) host.finish();
        else host.onDestroy();
        check(!child.isAlive() && process() == null, "Pending runner retained");
        stale.run();
        replay();
        host.onDestroy();
        check(screen() == null && errors.isEmpty() && host.finishes == (finish ? 1 : 0), "Late listener action");
        checkFiles();
    }
    private static void terminal(Player player, boolean started, boolean failure) throws Exception {
        launch(player, true, false);
        if (started) ready();
        child.packet(failure ? 'E' : 'X', failure ? "runner error".getBytes(UTF_8) : new byte[0]);
        callback().run();
        child.join();
        if (failure) {
            check(process() == null && !host.isFinishing(), "Failed runner retained or activity finished");
            checkFiles();
        }
        replay();
        check(errors.equals(failure ? List.of("runner error") : List.of())
                && host.finishes == (failure ? 0 : 1), "Repeated terminal event " + errors);
        check(started ? screen().paused : screen() == null, "Unexpected screen state");
        host.onDestroy();
        check(process() == null, "Destroyed runner retained");
        checkFiles();
    }
    private static void zaurusSave(boolean quitting) throws Exception {
        launch(Player.Zaurus, true, false);
        ready();
        child.frame(640 * 480, 18);
        callback().run();
        screen().onDraw(new Canvas());
        screen().onDraw(new Canvas());
        check(screen().presentationSerial() == 1, "Zaurus repeated a frame");
        if (quitting) {
            host.onDestroy();
            while (true) {
                Integer command = child.commands.poll(2, TimeUnit.SECONDS);
                check(command != null, "Missing final Q");
                if (command == 'Q') break;
            }
            check(child.isAlive() && process() == null, "Destroyed runner before flushing");
        } else {
            listener.saved("unsolicited");
            check(Toast.messages == 0, "Spurious notification");
            host.saveAndExit();
            host.saveAndExit();
            check(!host.canSaveOnExit() && Integer.valueOf(1).equals(child.saveModes.poll(2, TimeUnit.SECONDS)),
                    "Exit did not wait for save");
            child.packet('s', "no space".getBytes(UTF_8));
            callback().run();
            check(Toast.messages == 1 && !host.isFinishing() && host.canSaveOnExit(), "Cannot retry");
            host.saveAndExit();
            check(Integer.valueOf(1).equals(child.saveModes.poll(2, TimeUnit.SECONDS)), "Missing save retry");
        }
        child.packet('X', new byte[0]);
        callback().run();
        child.join();
        replay();
        if (!quitting) host.onDestroy();
        check(host.finishes == (quitting ? 0 : 1) && process() == null && errors.isEmpty()
                && child.saveModes.isEmpty() && !child.commands.contains((int)'Q'), "Double save or exit");
    }

    private static void resize() throws Exception {
        launch(Player.Zodiac, false, false);
        ready();
        HandheldScreen view = screen();
        child.frame(320 * 240, 7);
        callback().run();
        view.onDraw(new Canvas());
        check(view.presentationSerial() == 1, "Missing first frame");
        child.ready(480, 320);
        callback().run();
        view.onDraw(new Canvas());
        check(screen() == view && view.frameWidth() == 480 && view.frameHeight() == 320, "Stale geometry");
        int[] pixels = new int[480 * 320];
        long[] stamp = new long[2];
        check(view.presentationSerial() == 1 && !view.copyPresented(pixels, stamp, 0)
                && view.zoneFrame() == null && view.recentFrame() == null, "Blank buffer exposed as a frame");
        child.frame(pixels.length, 42);
        callback().run();
        view.onDraw(new Canvas());
        view.onDraw(new Canvas());
        check(view.copyPresented(pixels, stamp, 1) && stamp[0] == 2 && pixels[0] == 42
                && !view.copyPresented(pixels, stamp, 2), "Wrong resized frame or serial");
        host.onDestroy();
        replay();
        check(host.width() == 480 && host.height() == 320 && errors.isEmpty() && host.finishes == 0,
                "Late resize or exit");
    }
    private static void legacy() throws Exception {
        launch(Player.Zodiac, false, false);
        child.packet('W', new byte[0]);
        callback().run();
        replay();
        check(errors.equals(List.of("This package needs a Palm OS device")) && !host.isFinishing()
                && process() == null && screen() == null, "Legacy package handling");
    }
    private static void save(boolean portable) throws Exception {
        launch(Player.Zodiac, portable, false);
        ready();
        listener.saved(null);
        check(!host.isFinishing() && host.canSaveOnExit(), "Unsolicited save accepted");
        host.saveAndExit();
        host.saveAndExit();
        check(!host.canSaveOnExit(), "Duplicate save accepted");
        // A later pause command is a barrier on the same serial command queue.
        machine.command('P', 1, 0);
        int saves = 0;
        for (;;) {
            Integer type = child.commands.poll(2, TimeUnit.SECONDS);
            check(type != null, "Command timeout");
            if (type == 'S') saves++;
            if (type == 'P' && saves > 0) break;
        }
        check(saves == 1, "Duplicate save command");
        child.packet('s', "write failed".getBytes(UTF_8));
        callback().run();
        if (!portable) {
            check(errors.equals(List.of("write failed")) && !host.isFinishing() && !host.canSaveOnExit()
                    && !child.isAlive(), "Private failure handling");
            return;
        }
        listener.saved(null);
        check(Toast.messages == 1 && errors.isEmpty() && !host.isFinishing() && host.canSaveOnExit(),
                "Portable retry unavailable");
        host.saveAndExit();
        child.packet('s', new byte[0]);
        callback().run();
        replay();
        check(host.finishes == 1 && errors.isEmpty() && !host.canSaveOnExit(), "Retry exit");
    }
    private static void player(String engine, String reason, boolean known) throws Exception {
        TestCore.done = true;
        TestCore.reason = known ? null : reason;
        PlayerHost player = new PlayerHost(engine);
        host = player;
        if (known) player.knownFailure(reason);
        HandheldScreen view = screen();
        view.onDraw(new Canvas());
        check(TestCore.polls == (known ? 0 : 1) && view.paused, "Terminal poll");
        player.knownFailure("later state");
        callback().run();
        check(errors.equals(reason == null ? List.of() : List.of(reason))
                && host.finishes == (reason == null ? 1 : 0), "Wrong result " + errors + ", finishes " + host.finishes);
        host.onDestroy();
        host.onDestroy();
        check(TestCore.stops == 1, "Duplicate stop");
    }
    private static void posted(String action) throws Exception {
        TestCore.done = true;
        TestCore.reason = null;
        host = new PlayerHost("gp2x");
        HandheldScreen view = screen();
        view.onDraw(new Canvas());
        switch (action) {
            case "focus":
                host.onWindowFocusChanged(false);
                host.onWindowFocusChanged(true);
                view.onDraw(new Canvas());
                break;
            case "destroy": host.onDestroy(); break;
            case "finish": host.finish(); break;
            case "detach": view.detach(); break;
            case "rotation": host.onConfigurationChanged(new android.content.res.Configuration()); break;
            case "recreation": host.recreate(); host.onPause(); host.onDestroy(); break;
            default: throw new AssertionError(action);
        }
        callback().run();
        int expected = List.of("focus", "finish", "rotation").contains(action) ? 1 : 0;
        check(Handler.queue.isEmpty() && TestCore.polls == 1 && host.finishes == expected && errors.isEmpty(),
                "Stale or duplicate exit");
    }
    public static void main(String[] args) throws Exception {
        for (Player player : Player.values()) {
            String name = player + " ";
            test(name + "destroy before launch", () -> { launch(player, true, true); checkFiles(); });
            test(name + "switch before launch", () -> switchGame(player, true));
            test(name + "switch before ready", () -> switchGame(player, false));
            test(name + "finish before ready", () -> pending(player, true));
            test(name + "destroy before ready", () -> pending(player, false));
            for (boolean started : new boolean[]{false, true}) {
                String stage = name + (started ? "running" : "pending");
                test(stage + " E", () -> terminal(player, started, true));
                test(stage + " X", () -> terminal(player, started, false));
            }
        }
        test("Zaurus save retry and exit", () -> zaurusSave(false));
        test("Zaurus shutdown drain", () -> zaurusSave(true));
        test("Zodiac runtime resize", ExitProbe::resize);
        test("Zodiac legacy result", ExitProbe::legacy);
        test("Zodiac portable retry", () -> save(true));
        test("Zodiac private failure", () -> save(false));
        for (String engine : List.of("gp2x", "maemo", "meego", "motoezx", "motomagx")) {
            test(engine + " terminal error", () -> player(engine, engine + " error", false));
            test(engine + " clean exit", () -> player(engine, null, false));
        }
        test("pre-existing error", () -> player("maemo", "checkpoint failed", true));
        for (String action : List.of("focus", "destroy", "finish", "detach", "rotation", "recreation"))
            test("exit during " + action, () -> posted(action));
        System.out.println(passed + "/" + total + " passed");
        if (passed != total) System.exit(1);
    }
}
