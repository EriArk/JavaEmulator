// SPDX-License-Identifier: Apache-2.0
package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.widget.FrameLayout;
import java.io.File;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.config.TouchLayoutFile;
import ru.playsoftware.j2meloader.config.TouchTemplate;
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
                float w = a.getWindow().getDecorView().getWidth() / m.density, h = a.getWindow().getDecorView().getHeight() / m.density;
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
    @Test public void previewMatchesRuntimeSurfaceAndKeyLayers() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            for (int mode=0; mode<3; mode++) for (boolean overlay : new boolean[]{false,true}) {
                ProfileModel p = new ProfileModel();
                p.touchLayout = TouchDeck.GAMEPAD;
                p.touchLeftStick = true;
                p.touchGamepadOverlay = overlay;
                p.compactGameBar = mode != 0;
                p.dockGameBar = mode == 2;
                p.buttonGeometry = new java.util.HashMap<>();
                for (String axis : new String[]{"wide:", "tall:"}) {
                    ButtonGeometry b = new ButtonGeometry();
                    b.width = b.height = 1.25f;
                    b.x = -.04f;
                    p.buttonGeometry.put(axis+"1:action_right",b);
                }
                ExtraTouchButton extra = new ExtraTouchButton();
                extra.label = "Jump";
                extra.code = '7';
                extra.portrait.y = extra.landscape.y = .15f;
                p.extraTouchButtons = new java.util.ArrayList<>(java.util.Collections.singletonList(extra));
                TouchLayoutEditor[] editor = new TouchLayoutEditor[1];
                scenario.onActivity(a -> {
                    editor[0] = new TouchLayoutEditor(a,p,()->{});
                    editor[0].show();
                });
                waitForPreview();
                scenario.onActivity(a -> {
                    TouchLayoutEditor.Preview preview = (TouchLayoutEditor.Preview)control(editor[0], R.string.controls_touch_preview);
                    View window = a.getWindow().getDecorView();
                    float density = a.getResources().getDisplayMetrics().density;
                    int w = window.getWidth(), h = window.getHeight();
                    if (p.dockGameBar) {
                        android.view.DisplayCutout cutout = window.getRootWindowInsets().getDisplayCutout();
                        h -= Math.round(48*density) + (cutout == null ? 0 : cutout.getSafeInsetTop());
                    }
                    java.util.List<Integer> events = new java.util.ArrayList<>();
                    TouchDeck live = new TouchDeck(p,density,new TouchDeck.Sink() {
                        public void press(int code) { events.add(code); }
                        public void release(int code) { events.add(-code); }
                        public void repeat(int code) {}
                        public void feedback() {}
                        public void invalidate() {}
                    });
                    live.attachCompactBar();
                    for (boolean numbers : new boolean[]{false,true}) {
                        preview.deck.previewLayer(numbers);
                        preview.rebuild();
                        live.previewLayer(numbers);
                        live.layout(w,h);
                        assertEquals(live.getKeys().size(),preview.deck.getKeys().size());
                        for (int i=0;i<live.getKeys().size();i++) {
                            TouchDeck.Key key = live.getKeys().get(i);
                            TouchDeck.Key shown = preview.deck.getKeys().get(i);
                            assertEquals(key.id,shown.id);
                            RectF b = shown.bounds;
                            assertEquals(key.id,key.bounds.left,b.left,.51f);
                            assertEquals(key.id,key.bounds.right,b.right,.51f);
                            assertEquals(key.id,key.bounds.top,b.top,.51f);
                            assertEquals(key.id,key.bounds.bottom,b.bottom,.51f);
                            assertSame(key.id,key,live.at(b.centerX(),b.centerY()));
                            if (key.isExtra() || "action_right".equals(key.id)) {
                                events.clear();
                                assertTrue(live.down(1,b.centerX(),b.centerY()));
                                assertTrue(live.up(1));
                                int code=key.isExtra() ? '7' : '5';
                                assertEquals(java.util.Arrays.asList(code,-code),events);
                            }
                        }
                    }
                    live.cancel();
                    editor[0].dismiss();
                });
            }
        }
    }

    @Test public void javaSurfaceSurvivesKeepReopenAndFileRoundTrip() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir = java.nio.file.Files.createTempDirectory(c.getCacheDir().toPath(),"preview-").toFile();
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            ProfileModel initial = new ProfileModel(dir);
            initial.touchLayout = TouchDeck.GAMEPAD;
            initial.touchLeftStick = true;
            initial.compactGameBar = initial.dockGameBar = true;
            initial.buttonGeometry = new java.util.HashMap<>();
            ButtonGeometry five = new ButtonGeometry();
            five.width = five.height = 1.25f;
            five.x = -.04f;
            initial.buttonGeometry.put("tall:1:action_right",five);
            ExtraTouchButton extra = new ExtraTouchButton();
            extra.code = '7';
            extra.portrait.y = extra.landscape.y = .15f;
            initial.extraTouchButtons = new java.util.ArrayList<>(java.util.Collections.singletonList(extra));
            assertTrue(ProfilesManager.saveConfig(initial));
            java.util.Map<String,RectF> first = new java.util.HashMap<>();
            for (int pass = 0; pass < 3; pass++) {
                ProfileModel p = ProfilesManager.loadConfig(dir);
                assertNotNull(p);
                ProfilesManager.beginPreview(p);
                if (pass == 2) {
                    byte[] file = TouchLayoutFile.encode(new TouchTemplate("ActionProfile", p));
                    TouchTemplate.apply(TouchLayoutFile.decode(new java.io.ByteArrayInputStream(file)).draft(p),p);
                }
                FrameLayout[] surface = new FrameLayout[1];
                VirtualKeyboard[] keyboard = new VirtualKeyboard[1];
                TouchLayoutEditor[] open = new TouchLayoutEditor[1];
                scenario.onActivity(a -> {
                    FrameLayout root = new FrameLayout(a);
                    surface[0] = new FrameLayout(a);
                    surface[0].setId(R.id.displayable_container);
                    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1,-1);
                    params.topMargin = 37;
                    params.rightMargin = 19;
                    root.addView(surface[0],params);
                    for (int id : new int[]{R.id.game_display_button,R.id.game_screenshot_button,R.id.game_menu_button}) {
                        android.widget.ImageButton b = new android.widget.ImageButton(a);
                        b.setId(id);
                        root.addView(b);
                    }
                    a.setContentView(GameChrome.wrapSession(root));
                    GameChrome chrome = new GameChrome(root,p);
                    keyboard[0] = new VirtualKeyboard(p);
                    keyboard[0].setView(surface[0]);
                    assertTrue(keyboard[0].hasTouchDeck());
                    chrome.bindKeypad(keyboard[0].getTouchDeck(),()->{});
                    chrome.update(true,true,true);
                });
                waitForPreview();
                scenario.onActivity(a -> {
                    open[0] = new TouchLayoutEditor(a,p,()->{});
                    open[0].show();
                });
                waitForPreview();
                scenario.onActivity(a -> {
                    TouchLayoutEditor.Preview preview = (TouchLayoutEditor.Preview)control(open[0],R.string.controls_touch_preview);
                    java.util.Map<String,RectF> shown = new java.util.HashMap<>();
                    for (TouchDeck.Key key : preview.deck.getKeys()) shown.put(key.id,new RectF(key.bounds));
                    assertTrue(shown.containsKey("action_right"));
                    assertTrue(control(open[0],R.string.controls_use_layout).performClick());
                    int w = surface[0].getWidth(), h = surface[0].getHeight();
                    keyboard[0].resize(new RectF(0,0,w,h),0,0,w,h/2f);
                    TouchDeck live = keyboard[0].getTouchDeck();
                    assertEquals(shown.size(),live.getKeys().size());
                    for (TouchDeck.Key key : live.getKeys()) {
                        assertEquals(key.id,shown.get(key.id),key.bounds);
                        if (!first.isEmpty()) assertEquals(key.id,first.get(key.id),key.bounds);
                        assertSame(key,live.at(key.bounds.centerX(),key.bounds.centerY()));
                    }
                    first.putAll(shown);
                    keyboard[0].cancel();
                    keyboard[0].setView(null);
                });
                assertTrue(ProfilesManager.keepPreview(p));
            }
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File file : files) file.delete();
            dir.delete();
        }
    }
}
