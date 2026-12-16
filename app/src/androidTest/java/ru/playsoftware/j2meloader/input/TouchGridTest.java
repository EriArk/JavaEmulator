// SPDX-License-Identifier: Apache-2.0
package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.ui.InterfaceLayout;

import static org.junit.Assert.*;

public class TouchGridTest {
    private static View find(View v, String description) {
        if (description.contentEquals(String.valueOf(v.getContentDescription()))) return v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = find(group.getChildAt(i), description);
                if (child != null) return child;
            }
        }
        return null;
    }

    private static View control(TouchLayoutEditor editor, int id) {
        View view = find(editor.getWindow().getDecorView(), editor.getContext().getString(id));
        assertNotNull(editor.getContext().getString(id), view);
        return view;
    }

    private static void touch(View v, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, x, y, 0);
        try { assertTrue(v.dispatchTouchEvent(e)); } finally { e.recycle(); }
    }

    private static TouchDeck deck(ProfileModel profile, float width, float height) {
        TouchDeck d = new TouchDeck(profile, 1, new TouchDeck.Sink() {
            public void press(int key) {}
            public void release(int key) {}
            public void repeat(int key) {}
            public void invalidate() {}
            public void feedback() {}
        });
        d.layout(width, height);
        return d;
    }

    @Test public void movingBackFromScreenEdgeImmediatelyMovesVisibleButton() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel profile = new ProfileModel();
            profile.touchLayout = TouchDeck.GAMEPAD;
            TouchDeck d = deck(profile, 360, 640);
            String key = d.getKeys().get(0).id;
            d.moveButton(key, -999, -999);
            d.moveButton(key, 8, 16);
            RectF b = d.getKeys().get(0).bounds;
            assertEquals(8, b.left, .01);
            assertEquals(16, b.top, .01);
            d.cancel();
        });
    }

    @Test public void snapByCenterAndRememberToolWithoutChangingOtherKeys() {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = c.getSharedPreferences("touch_editor", Context.MODE_PRIVATE);
        SharedPreferences theme = PreferenceManager.getDefaultSharedPreferences(c);
        String oldTheme = theme.getString(InterfaceLayout.KEY, null);
        boolean had = prefs.contains("snap_to_grid"), old = prefs.getBoolean("snap_to_grid", false);
        prefs.edit().remove("snap_to_grid").apply();
        theme.edit().putString(InterfaceLayout.KEY, "modern").apply();
        ProfileModel profile = new ProfileModel();
        profile.touchLayout = TouchDeck.GAMEPAD;
        TouchLayoutEditor[] open = new TouchLayoutEditor[1];
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(a -> {
                open[0] = new TouchLayoutEditor(a, profile, () -> {});
                open[0].show();
            });
            waitForPreview();
            scenario.onActivity(a -> {
                TouchLayoutEditor editor = open[0];
                View grid = control(editor, R.string.edit_snap_grid);
                assertFalse(grid.isSelected());
                assertTrue(grid.requestFocusFromTouch());
                for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
                    assertTrue(editor.dispatchKeyEvent(new KeyEvent(action, KeyEvent.KEYCODE_BUTTON_A)));
                assertTrue(grid.isSelected());
            });
            waitForPreview();
            scenario.onActivity(a -> {
                TouchLayoutEditor editor = open[0];
                View preview = control(editor, R.string.controls_touch_preview);
                android.util.DisplayMetrics m = preview.getResources().getDisplayMetrics();
                float w = m.widthPixels / m.density, h = m.heightPixels / m.density;
                float pad = Math.round(16 * m.density);
                float zoom = Math.min((preview.getWidth()-pad)/w, (preview.getHeight()-pad)/h);
                float left = (preview.getWidth()-w*zoom)/2, top = (preview.getHeight()-h*zoom)/2;
                TouchDeck d = deck(profile, w, h);
                RectF initial = d.getKeys().get(0).bounds;
                float x = left + (initial.centerX()+5)*zoom, y = top + (initial.centerY()-4)*zoom;
                float targetX = Math.round(w / 32)*16, targetY = Math.round(h / 32)*16;
                // Six dp from a grid line distinguishes the 16 dp grid from the old 8 dp grid.
                float endX = left + (targetX+11)*zoom, endY = top + (targetY-10)*zoom;
                touch(preview, MotionEvent.ACTION_DOWN, x, y);
                for (int i = 1; i <= 200; i++)
                    touch(preview, MotionEvent.ACTION_MOVE, x+(endX-x)*i/200, y+(endY-y)*i/200);
                touch(preview, MotionEvent.ACTION_UP, endX, endY);
                // A tap on another button must not snap it or create a geometry record.
                RectF second = d.getKeys().get(1).bounds;
                float sx = left + second.centerX() * zoom, sy = top + second.centerY() * zoom;
                touch(preview, MotionEvent.ACTION_DOWN, sx, sy);
                touch(preview, MotionEvent.ACTION_UP, sx + 1, sy + 1);
                assertNull(profile.buttonGeometry);
                control(editor, R.string.controls_use_layout).performClick();
                assertEquals(1, profile.buttonGeometry.size());
                d.layout(w, h);
                RectF result = d.getKeys().get(0).bounds;
                assertEquals(targetX, result.centerX(), .01);
                assertEquals(targetY, result.centerY(), .01);
                d.cancel();
                TouchLayoutEditor again = new TouchLayoutEditor(a, profile, () -> fail("cancel"));
                again.show();
                View grid = control(again, R.string.edit_snap_grid);
                assertTrue(grid.isSelected());
                grid.performClick();
                assertFalse(grid.isSelected());
                again.cancel();
            });
        } finally {
            if (had) prefs.edit().putBoolean("snap_to_grid", old).apply();
            else prefs.edit().remove("snap_to_grid").apply();
            theme.edit().putString(InterfaceLayout.KEY, oldTheme).apply();
        }
    }

    private static void waitForPreview() {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(InstrumentationRegistry.getArguments().containsKey("inspectGrid") ? 4000 : 250);
    }
}
