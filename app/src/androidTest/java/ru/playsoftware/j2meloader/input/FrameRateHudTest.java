// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ActivityScenario;
import java.util.concurrent.atomic.AtomicLong;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.config.DisplayPreview;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import static org.junit.Assert.*;

public class FrameRateHudTest {
    @Test public void keepsThePictureAndCustomControlsClearWhenThereIsRoom() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(CounterMargins::check);
        }
    }

    @Test public void displayToggleCanBeKeptAndUndone() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                        .getTargetContext().getCacheDir().toPath(), "fps-profile").toFile();
        ProfileModel current = new ProfileModel(dir);
        DisplayPreview preview = new DisplayPreview(current, () -> {});
        ProfileModel draft = preview.draft();
        assertFalse(draft.showFps);
        draft.showFps = true;
        preview.apply(draft);
        preview.undo();
        assertFalse(current.showFps);
        preview.apply(draft);
        assertTrue(preview.keep());
        assertTrue(ProfilesManager.loadConfig(dir).showFps);
        draft.showFps = false;
        preview.apply(draft);
        assertTrue(preview.keep());
        assertFalse(ProfilesManager.loadConfig(dir).showFps);
        new java.io.File(dir, "config.json").delete();
        dir.delete();
    }

    @Test public void measuresProducerCadenceAndDiscardsPausedFrames() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            FpsCounter[] hud = new FpsCounter[1];
            AtomicLong offset = new AtomicLong();
            scenario.onActivity(activity -> {
                FrameLayout root = activity.findViewById(android.R.id.content);
                hud[0] = new FpsCounter(root, () -> offset.get() + SystemClock.elapsedRealtime() / 50);
                assertEquals(View.GONE, hud[0].getVisibility());
                assertFalse(hud[0].isClickable());
                assertFalse(hud[0].isFocusable());
                hud[0].active(true);
            });
            for (int window = 0; window < 2; window++) {
                SystemClock.sleep(1250);
                scenario.onActivity(activity -> {
                    String label = hud[0].getText().toString();
                    int rate = Integer.parseInt(label.substring(0, label.indexOf(' ')));
                    assertTrue(label, rate >= 19 && rate <= 21);
                    hud[0].active(false);
                    assertEquals(View.GONE, hud[0].getVisibility());
                });
                if (window == 0) {
                    offset.addAndGet(1000);
                    scenario.onActivity(activity -> hud[0].active(true));
                }
            }
        }
    }
}
