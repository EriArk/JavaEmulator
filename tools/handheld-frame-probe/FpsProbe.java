// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.os.SystemClock;
import android.view.View;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.ControllerInput;

/** A 20 Hz producer with a delayed serial read on the lifecycle probe's virtual clock. */
public final class FpsProbe extends HandheldActivity {
    private int readDelay;

    @Override protected long presentedFrames() {
        // Simulate waiting for the producer lock before reading the latest count.
        SystemClock.now += readDelay;
        return SystemClock.elapsedRealtime() / 50;
    }

    @Override protected void configureProfile(ProfileModel profile) { profile.showFps = true; }
    @Override protected int width() { return 1; }
    @Override protected int height() { return 1; }
    @Override protected boolean frame(int[] pixels) { return false; }
    @Override protected boolean exited() { return false; }
    @Override protected void pauseCore(boolean paused) {}
    @Override protected void stopCore() {}
    @Override protected void setSpeed(int speed) {}
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int code) {}
            public void repeat(int code) {}
            public void release(int code) {}
        };
    }

    private String tick(FpsCounter hud, int delay) {
        if (hud.timers.size() != 1) throw new AssertionError("Expected one scheduled sample");
        SystemClock.now += 1000;
        readDelay = delay;
        hud.timers.remove(0).run();
        return hud.getText().toString();
    }

    private void check() throws Exception {
        prepareSession(new File("probe-fps"));
        sessionStarted("FPS probe");
        onResume();
        onWindowFocusChanged(true);
        Field field = HandheldActivity.class.getDeclaredField("fpsHud");
        field.setAccessible(true);
        FpsCounter hud = (FpsCounter) field.get(this);
        String cold = tick(hud, 0);
        onPause();
        if (hud.getVisibility() != View.GONE || !hud.timers.isEmpty()) throw new AssertionError("Paused HUD");
        SystemClock.now += 12000;
        readDelay = 100;
        onResume();
        List<String> labels = List.of(cold, hud.getText().toString(), tick(hud, 50), tick(hud, 0));
        onDestroy();
        if (!hud.timers.isEmpty()) throw new AssertionError("Timer after destroy");
        System.out.println("Cold, resumed, delayed read, next read = " + labels);
        if (!labels.equals(List.of("20 FPS", "… FPS", "20 FPS", "20 FPS")))
            throw new AssertionError("Expected a steady 20 FPS");
    }

    public static void main(String[] args) throws Exception {
        new FpsProbe().check();
    }
}
