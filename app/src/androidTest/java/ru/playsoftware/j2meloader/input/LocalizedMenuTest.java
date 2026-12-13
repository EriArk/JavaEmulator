package ru.playsoftware.j2meloader.input;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.util.Locale;

import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;

import static org.junit.Assert.*;

public class LocalizedMenuTest {
    @Test public void editorTabsFitAndSelectionFollowsScrolling() {
        Instrumentation i = InstrumentationRegistry.getInstrumentation();
        MainActivity host = (MainActivity) i.startActivitySync(new Intent(i.getTargetContext(),
                MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            for (String tag : new String[]{"en", "ru", "de", "fr", "es", "pt-BR", "ja", "zh-CN"}) {
                for (int[] size : new int[][]{{320, 480}, {440, 440}, {560, 300}}) {
                    checkEditor(i, host, tag, size[0], size[1]);
                }
            }
        } finally {
            i.runOnMainSync(host::finish);
        }
    }

    private static void checkEditor(Instrumentation i, MainActivity host, String tag, int w, int h) {
        TouchLayoutEditor[] editor = new TouchLayoutEditor[1];
        String id = tag + "-" + w;
        try {
            i.runOnMainSync(() -> {
                Configuration cfg = new Configuration(host.getResources().getConfiguration());
                cfg.setLocale(Locale.forLanguageTag(tag));
                cfg.screenWidthDp = w;
                cfg.screenHeightDp = h;
                cfg.orientation = w > h ? Configuration.ORIENTATION_LANDSCAPE : Configuration.ORIENTATION_PORTRAIT;
                cfg.fontScale = w == 320 ? 1.25f : 1f;
                ContextThemeWrapper ctx = new ContextThemeWrapper(host, R.style.AppTheme_NoActionBar);
                ctx.applyOverrideConfiguration(cfg);
                float dp = ctx.getResources().getDisplayMetrics().density;
                ProfileModel draft = new ProfileModel();
                draft.touchLayout = TouchDeck.GAMEPAD;
                editor[0] = new TouchLayoutEditor(ctx, draft, () -> fail("Draft was saved"));
                editor[0].show();
                editor[0].getWindow().setLayout(Math.round(w * dp), Math.round(h * dp));
            });
            waitForFrame(i, editor[0].getWindow().getDecorView());
            i.runOnMainSync(() -> {
                View root = editor[0].getWindow().getDecorView();
                if (ru.playsoftware.j2meloader.ui.ModernPopup.forContext(root.getContext()) != null) {
                    assertNotNull(id, described(root, R.string.pause_size));
                    capture(root, "quick-" + id);
                    openTools(editor[0]);
                }
            });
            waitForFrame(i, editor[0].getWindow().getDecorView());
            i.runOnMainSync(() -> {
                ViewGroup tabs = tabs(editor[0].getWindow().getDecorView());
                assertNotNull(id, tabs);
                assertEquals(id, 5, tabs.getChildCount());
                for (int n = 0; n < tabs.getChildCount(); n++) {
                    TextView tab = (TextView) tabs.getChildAt(n);
                    assertTrue(id + " " + tab.getText(), tab.getLayout().getLineWidth(0)
                            <= tab.getWidth() - tab.getCompoundPaddingLeft() - tab.getCompoundPaddingRight() + 1);
                }
                assertTrue(tabs.getChildAt(4).performClick());
            });
            waitForFrame(i, editor[0].getWindow().getDecorView());
            i.runOnMainSync(() -> {
                ViewGroup tabs = tabs(editor[0].getWindow().getDecorView());
                TextView extra = (TextView) tabs.getChildAt(4);
                assertTrue(id, extra.isSelected());
                Rect shown = new Rect();
                assertTrue(id, extra.getLocalVisibleRect(shown));
                assertEquals(id, extra.getWidth(), shown.width());
                capture(editor[0].getWindow().getDecorView(), id);
            });
        } finally {
            if (editor[0] != null) i.runOnMainSync(editor[0]::dismiss);
        }
    }

    @Test public void localizedPauseTilesFitAndReflow() {
        try (androidx.test.core.app.ActivityScenario<MainActivity> page =
                     androidx.test.core.app.ActivityScenario.launch(MainActivity.class)) {
            page.onActivity(host -> {
                for (String tag : new String[]{"en", "ru", "de", "fr", "es", "pt-BR", "ja", "zh-CN"}) {
                    Configuration cfg = new Configuration(host.getResources().getConfiguration());
                    cfg.setLocale(Locale.forLanguageTag(tag));
                    cfg.fontScale = 1.25f;
                    ContextThemeWrapper ctx = new ContextThemeWrapper(host, R.style.AppTheme_NoActionBar);
                    ctx.applyOverrideConfiguration(cfg);
                    GameMenuDialog menu = new GameMenuDialog(ctx, "Retro Snake");
                    if (!menu.modern()) return;
                    menu.show();
                    try {
                        menu.page(menu.text(R.string.game_menu_title));
                        menu.beginDock();
                        android.view.ViewGroup tiles = menu.dockTiles();
                        for (int id : new int[]{R.string.game_display, R.string.game_controls,
                                R.string.pause_audio, R.string.pause_speed}) {
                            menu.dockAction(tiles, id, R.drawable.ic_popup_display, () -> {});
                        }
                        for (int width : new int[]{480, 290, 350, 480}) {
                            int pixels = Math.round(width * ctx.getResources().getDisplayMetrics().density);
                            tiles.measure(View.MeasureSpec.makeMeasureSpec(pixels, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                            tiles.layout(0, 0, pixels, tiles.getMeasuredHeight());
                            for (int n = 0; n < tiles.getChildCount(); n++) {
                                TextView tile = (TextView) tiles.getChildAt(n);
                                assertTrue(tag + width, tile.getLeft() >= 0 && tile.getRight() <= pixels);
                                assertEquals(tag + width + tile.getText(), 1, tile.getLineCount());
                            }
                        }
                    } finally {
                        menu.dismiss();
                    }
                }
            });
        }
    }

    @Test public void quickLayoutEditsOnlyTheSelectedCrankUntilAccepted() {
        try (androidx.test.core.app.ActivityScenario<MainActivity> page =
                     androidx.test.core.app.ActivityScenario.launch(MainActivity.class)) {
            page.onActivity(host -> {
                if (ru.playsoftware.j2meloader.ui.ModernPopup.forContext(host) == null) return;
                ProfileModel target = new ProfileModel();
                target.touchLayout = TouchDeck.PHONE;
                target.platformControls = PlatformControls.forEngine("playdate");
                int[] applied = {0};
                for (boolean accept : new boolean[]{false, true}) {
                    TouchLayoutEditor editor = new TouchLayoutEditor(host, target, () -> applied[0]++);
                    editor.show();
                    View root = editor.getWindow().getDecorView();
                    assertTrue(described(root, R.string.controls_move_right).performClick());
                    assertNull(target.buttonGeometry);
                    if (accept) assertTrue(described(root, R.string.controls_use_layout).performClick());
                    else editor.cancel();
                }
                assertEquals(1, applied[0]);
                assertEquals(1, target.buttonGeometry.size());
                assertTrue(target.buttonGeometry.keySet().iterator().next().endsWith("dial"));
                assertTrue(target.buttonGeometry.values().iterator().next().x > 0);
            });
        }
    }

    static void openTools(TouchLayoutEditor editor) {
        View root = editor.getWindow().getDecorView();
        if (ru.playsoftware.j2meloader.ui.ModernPopup.forContext(root.getContext()) != null) {
            assertTrue(described(root, R.string.game_more).performClick());
        }
    }

    private static View described(View view, int resource) {
        if (view.getContext().getString(resource).equals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup children = (ViewGroup) view;
            for (int n = 0; n < children.getChildCount(); n++) {
                View found = described(children.getChildAt(n), resource);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ViewGroup tabs(View view) {
        if (view instanceof HorizontalScrollView)
            return (ViewGroup) ((HorizontalScrollView) view).getChildAt(0);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int n = 0; n < group.getChildCount(); n++) {
                ViewGroup match = tabs(group.getChildAt(n));
                if (match != null) return match;
            }
        }
        return null;
    }

    static void waitForFrame(Instrumentation i, View root) {
        java.util.concurrent.CountDownLatch drawn = new java.util.concurrent.CountDownLatch(1);
        i.runOnMainSync(() -> {
            androidx.core.view.OneShotPreDrawListener.add(root, drawn::countDown);
            root.invalidate();
        });
        try {
            assertTrue(drawn.await(5, java.util.concurrent.TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
        i.waitForIdleSync();
    }

    public static void capture(View view, String id) {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("captureEditor"))) return;
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(
                view.getWidth(), view.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(
                new java.io.File(view.getContext().getCacheDir(), "localmenus-" + id + ".png"))) {
            view.draw(new android.graphics.Canvas(bitmap));
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        } catch (java.io.IOException ex) {
            throw new AssertionError(ex);
        } finally {
            bitmap.recycle();
        }
    }
}
