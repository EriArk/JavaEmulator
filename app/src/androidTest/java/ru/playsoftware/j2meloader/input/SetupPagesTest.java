// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import java.io.File;
import android.content.res.Configuration;
import ru.playsoftware.j2meloader.config.GameSettingsPages;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import java.util.Locale;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.ui.ModernPopup;
import static org.junit.Assert.*;

public class SetupPagesTest {
    private static View find(View root, String name) {
        if (name.equals(root.getContentDescription()) ||
                (root instanceof TextView && name.contentEquals(((TextView) root).getText()))) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), name);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static void key(Dialog dialog, int code) {
        dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private static View content(Dialog dialog, int w, int h) {
        View root = dialog.findViewById(android.R.id.content);
        float dp = root.getResources().getDisplayMetrics().density;
        int width = Math.round(w*dp), height = Math.round(h*dp);
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        return root;
    }

    @Test public void recommendedDisplayCanBeCancelledOrLaunched() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                        .getTargetContext().getCacheDir().toPath(),"recover-ui").toFile();
        java.io.File app = new java.io.File(dir,"converted/game");
        assertTrue(app.mkdirs());
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            for (String tag : new String[]{"en","ru","de","fr","es","pt-BR","ja","zh-CN"}) {
                page.onActivity(host -> {
                    if (ModernPopup.forContext(host) == null) return;
                    Configuration cfg = new Configuration(host.getResources().getConfiguration());
                    cfg.setLocale(Locale.forLanguageTag(tag));
                    cfg.fontScale = 1.25f;
                    ContextThemeWrapper ctx = new ContextThemeWrapper(host,R.style.AppTheme_NoActionBar);
                    ctx.applyOverrideConfiguration(cfg);
                    ProfileModel saved = new ProfileModel(new java.io.File(dir,"configs/game"));
                    saved.detectedScreenWidth = 176;
                    saved.detectedScreenHeight = 208;
                    saved.screenRotation = 90;
                    GameMenuDialog menu = new GameMenuDialog(ctx, "Sample");
                    menu.useEdgePanel();
                    menu.show();
                    int[] previews = {0};
                    GameSettingsPages pages = new GameSettingsPages(menu, saved, false, new GameSettingsPages.Host() {
                        public void preview(ProfileModel trial) {
                            assertEquals(176,trial.screenWidth);
                            assertEquals(0,trial.screenRotation);
                            previews[0]++;
                        }
                        public void mapping(ProfileModel draft, Runnable back) { fail(); }
                        public void advanced() { fail(); }
                        public void back() { fail(); }
                    });
                    try {
                        for (int[] size : new int[][]{{320,480},{440,440},{560,300}}) {
                            pages.display();
                            View root = content(menu,size[0],size[1]);
                            String action = ctx.getString(R.string.recovery_try);
                            assertTrue(find(root,action).performClick());
                            content(menu,size[0],size[1]);
                            assertNotNull(tag,find(root,ctx.getString(R.string.recovery_explain)));
                            if ("ru".equals(tag) || "de".equals(tag))
                                LocalizedMenuTest.capture(root,"recovery-"+tag+"-"+size[0]);
                            key(menu,KeyEvent.KEYCODE_BUTTON_B);
                            content(menu,size[0],size[1]);
                            assertTrue(find(root,action).performClick());
                            assertTrue(find(root,ctx.getString(R.string.game_try_in_game)).performClick());
                        }
                        assertEquals(3, previews[0]);
                        assertEquals(90, saved.screenRotation);
                        assertEquals(90, pages.draft().screenRotation);
                        int[] calls = {0};
                        ru.playsoftware.j2meloader.info.HelpDialogFragment.topics(menu,
                                text -> { assertFalse(text.isEmpty()); calls[0]++; }, () -> fail());
                        for (int[] size : new int[][]{{320,480},{440,440},{560,300}}) {
                            View root = content(menu,size[0],size[1]);
                            String title = ctx.getString(R.string.product_help_recovery).split("\n")[0];
                            assertTrue(find(root,title).performClick());
                            content(menu,size[0],size[1]);
                            assertNotNull(find(root,ctx.getString(R.string.menu_back)));
                            if ("ru".equals(tag) || "de".equals(tag))
                                LocalizedMenuTest.capture(root,"help-"+tag+"-"+size[0]);
                            menu.onBackPressed();
                            assertTrue(find(root,ctx.getString(R.string.product_help_library).split("\n")[0]).performClick());
                            menu.onBackPressed();
                        }
                        assertEquals(3,calls[0]);
                    } finally { menu.dismiss(); }
                });
            }
        } finally {
            try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.walk(dir.toPath())) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    @Test public void controlsKeepDraftAcrossPages() {
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            for (String tag : new String[]{"en","ru","de","fr","es","pt-BR","ja","zh-CN"}) {
                page.onActivity(host -> {
                    if (ModernPopup.forContext(host) == null) return;
                    Configuration cfg = new Configuration(host.getResources().getConfiguration());
                    cfg.setLocale(Locale.forLanguageTag(tag));
                    cfg.fontScale = 1.25f;
                    ContextThemeWrapper ctx = new ContextThemeWrapper(host,R.style.AppTheme_NoActionBar);
                    ctx.applyOverrideConfiguration(cfg);
                    ProfileModel draft = new ProfileModel();
                    draft.touchLayout = TouchDeck.GAMEPAD;
                    GameMenuDialog menu = new GameMenuDialog(ctx, "Test");
                    menu.useEdgePanel();
                    menu.show();
                    int[] previews = {0};
                    GameSettingsPages pages = new GameSettingsPages(menu, draft, false, new GameSettingsPages.Host() {
                        public void preview(ProfileModel trial) { assertNotSame(trial, draft); previews[0]++; }
                        public void mapping(ProfileModel trial, Runnable back) { back.run(); }
                        public void advanced() { fail(); }
                        public void back() { fail(); }
                    });
                    try {
                        for (int[] size : new int[][]{{320,480},{440,440},{560,300}}) {
                            pages.controls();
                            View root = content(menu,size[0],size[1]);
                            View layout = find(root,ctx.getString(R.string.setup_buttons));
                            assertNotNull(tag,layout);
                            assertNotNull(tag,find(root,ctx.getString(R.string.game_controller_mapping)));
                            if ("ru".equals(tag) || "de".equals(tag))
                                LocalizedMenuTest.capture(root,"settings-"+tag+"-"+size[0]);
                            assertTrue(layout.performClick());
                            content(menu,size[0],size[1]);
                            assertNotNull(tag,find(root,ctx.getString(R.string.game_button_size)));
                            assertTrue(find(root,ctx.getString(R.string.layout_preview_only)).performClick());
                            menu.onBackPressed();
                            content(menu,size[0],size[1]);
                            assertNotNull(tag,find(root,ctx.getString(R.string.game_controller_mapping)));
                        }
                        assertEquals(3, previews[0]);
                    } finally { menu.dismiss(); }
                });
            }
        }
    }

    @Test public void oneSaveFromCardPauseAndDockPersistsGeometryWithoutLaunching() throws Exception {
        android.app.Instrumentation instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
        File dir = java.nio.file.Files.createTempDirectory(instrumentation.getTargetContext().getCacheDir().toPath(),
                "save-ui-").toFile();
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            for (int route = 0; route < 3; route++) {
                boolean live = route != 0, quick = route == 2;
                GameMenuDialog[] menus = new GameMenuDialog[1];
                activity.onActivity(host -> {
                    ProfileModel model = new ProfileModel(dir);
                    model.touchLayout = TouchDeck.PHONE;
                    model.platformControls = PlatformControls.forEngine("playdate");
                    assertTrue(ProfilesManager.saveConfig(model));
                    GameMenuDialog menu = menus[0] = new GameMenuDialog(host, "Pocket Watch");
                    menu.useEdgePanel();
                    menu.show();
                    GameSettingsPages pages = new GameSettingsPages(menu, model, live, false, new GameSettingsPages.Host() {
                        public void preview(ProfileModel trial) { fail("Unexpected trial"); }
                        public void mapping(ProfileModel trial, Runnable back) { fail(); }
                        public void advanced() { fail(); }
                        public void back() { fail("Unexpected parent exit"); }
                    });
                    if (quick) pages.quickLayout();
                    else {
                        pages.controls();
                        assertTrue(find(menu.getWindow().getDecorView(),host.getString(R.string.game_touch_editor)).performClick());
                    }
                });
                instrumentation.waitForIdleSync();
                android.os.SystemClock.sleep(200);
                activity.onActivity(host -> {
                    View root = menus[0].activeEditor().getWindow().getDecorView();
                    assertFalse(find(root,host.getString(R.string.save)).isEnabled());
                    assertTrue(find(root,host.getString(R.string.controls_move_right)).performClick());
                    assertNull(ProfilesManager.loadConfig(dir).buttonGeometry);
                });
                instrumentation.waitForIdleSync();
                android.os.SystemClock.sleep(240);
                activity.onActivity(host -> {
                    Dialog editor = menus[0].activeEditor();
                    View root = editor.getWindow().getDecorView();
                    LocalizedMenuTest.capture(root, "save-editor");
                    View save = find(root,host.getString(R.string.save));
                    assertTrue(save.isEnabled());
                    if (live) {
                        assertTrue(save.requestFocusFromTouch());
                        key(editor, KeyEvent.KEYCODE_DPAD_CENTER);
                    } else assertTrue(save.performClick());
                    assertFalse(editor.isShowing());
                    assertEquals(!quick, menus[0].isShowing());
                    ProfileModel reopened = ProfilesManager.loadConfig(dir);
                    assertNotNull(reopened.buttonGeometry);
                    assertTrue(reopened.buttonGeometry.values().iterator().next().x > 0);
                    menus[0].dismiss();
                });
            }
        } finally {
            for (File f : dir.listFiles()) assertTrue(f.delete());
            assertTrue(dir.delete());
        }
    }

    @Test public void quickMappingAndZonesSaveIndependently() throws Exception {
        android.app.Instrumentation instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
        File dir = java.nio.file.Files.createTempDirectory(instrumentation.getTargetContext().getCacheDir().toPath(),
                "mapping-save-ui-").toFile();
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            for (boolean zones : new boolean[]{false, true}) {
                GameMenuDialog[] menus = new GameMenuDialog[1];
                activity.onActivity(host -> {
                    ProfileModel model = zones ? ProfilesManager.loadConfig(dir) : new ProfileModel(dir);
                    assertTrue(ProfilesManager.saveConfig(model));
                    GameMenuDialog menu = menus[0] = new GameMenuDialog(host, "Pocket Watch");
                    menu.useEdgePanel();
                    menu.show();
                    GameSettingsPages pages = new GameSettingsPages(menu, model, true, new GameSettingsPages.Host() {
                        public void preview(ProfileModel trial) { fail("Unexpected trial"); }
                        public void mapping(ProfileModel trial, Runnable back) { fail(); }
                        public void advanced() { fail(); }
                        public void back() { fail(); }
                        public boolean touchZonesAvailable() { return true; }
                        public android.graphics.Bitmap touchZoneFrame() {
                            return android.graphics.Bitmap.createBitmap(240,320, android.graphics.Bitmap.Config.RGB_565);
                        }
                    });
                    if (zones) pages.quickZones(); else pages.quickMapping();
                });
                instrumentation.waitForIdleSync();
                activity.onActivity(host -> {
                    Dialog editor = menus[0].activeEditor();
                    View root = editor.getWindow().getDecorView();
                    if (zones) {
                        find(root, host.getString(R.string.mapper_detect)).performClick();
                        key(editor, KeyEvent.KEYCODE_BUTTON_B);
                        assertTrue(editor.isShowing());
                        find(root, host.getString(R.string.pause_position)).performClick();
                        key(editor, KeyEvent.KEYCODE_DPAD_RIGHT);
                        key(editor, KeyEvent.KEYCODE_BUTTON_A);
                    } else find(root, host.getString(R.string.mapper_duplicate)).performClick();
                });
                instrumentation.waitForIdleSync();
                android.os.SystemClock.sleep(240);
                activity.onActivity(host -> {
                    Dialog editor = menus[0].activeEditor();
                    View root = editor.getWindow().getDecorView();
                    LocalizedMenuTest.capture(root, zones ? "save-zones" : "save-mapper");
                    View save = find(root,host.getString(R.string.save));
                    assertTrue(save.isEnabled());
                    save.performClick();
                    assertFalse(editor.isShowing());
                    assertFalse(menus[0].isShowing());
                    ProfileModel reopened = ProfilesManager.loadConfig(dir);
                    assertTrue(reopened.activeKeyMappingProfile > 0);
                    if (zones) assertTrue(reopened.controllerTouchZones.containsKey(KeyEvent.KEYCODE_BUTTON_B));
                });
            }
        } finally {
            for (File f : dir.listFiles()) assertTrue(f.delete());
            assertTrue(dir.delete());
        }
    }
}
