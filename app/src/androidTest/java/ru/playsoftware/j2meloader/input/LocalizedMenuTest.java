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

    static void capture(View view, String id) {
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
