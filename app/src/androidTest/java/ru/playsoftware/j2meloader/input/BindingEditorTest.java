// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Bitmap;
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

public class BindingEditorTest {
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

    @Test public void zonesCapturePlaceUndoAndCancel() {
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            page.onActivity(host -> {
                if (ModernPopup.forContext(host) == null) return;
                ProfileModel draft = new ProfileModel();
                int[] applied = {0};
                Bitmap image = Bitmap.createBitmap(240,320, Bitmap.Config.RGB_565);
                for (boolean accept : new boolean[]{false,true}) {
                    Dialog dialog = TouchZoneEditor.open(host, draft, image, () -> applied[0]++);
                    try {
                        View root = content(dialog,440,440);
                        for (int button : new int[]{96,97}) {
                            find(root,host.getString(R.string.mapper_detect)).performClick();
                            key(dialog,button);
                            assertTrue(dialog.isShowing());
                            find(root,host.getString(R.string.pause_position)).performClick();
                            content(dialog,560,300);
                            key(dialog,KeyEvent.KEYCODE_DPAD_RIGHT);
                            key(dialog,KeyEvent.KEYCODE_BUTTON_A);
                            assertNull(draft.controllerTouchZones);
                            if (button == 96) find(root,host.getString(R.string.mapper_undo)).performClick();
                        }
                        if (accept) dialog.findViewById(android.R.id.button1).performClick();
                        else dialog.cancel();
                    } finally { dialog.dismiss(); }
                }
                assertEquals(1, applied[0]);
                assertEquals(1,draft.controllerTouchZones.size());
                assertEquals(.508f,draft.controllerTouchZones.get(97)[0],.001f);
                assertEquals(.5f,draft.controllerTouchZones.get(97)[1],.001f);
            });
        }
    }

    @Test public void quickMappingPreservesZoneAndPreset() {
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            page.onActivity(host -> {
                if (ModernPopup.forContext(host) == null) return;
                ProfileModel draft = new ProfileModel();
                draft.ensureKeyMappingProfiles();
                int builtin = draft.activeKeyMappingProfile;
                float[] point = {.3f,.5f,.2f};
                draft.controllerTouchZones = new java.util.HashMap<>();
                draft.controllerTouchZones.put(96,point);
                for (boolean accept : new boolean[]{false,true}) {
                    MapperDialog dialog = new MapperDialog(host,"Retro Snake",draft,()->{});
                    dialog.show();
                    try {
                        View root = content(dialog,440,440);
                        View warning = find(root,host.getString(R.string.pause_zone_priority));
                        assertEquals(View.VISIBLE,warning.getVisibility());
                        key(dialog,KeyEvent.KEYCODE_BUTTON_R1);
                        assertEquals(View.GONE,warning.getVisibility());
                        key(dialog,KeyEvent.KEYCODE_BUTTON_L1);
                        find(root,host.getString(R.string.controls_phone_key,"5")).performClick();
                        assertEquals(builtin,draft.activeKeyMappingProfile);
                        if (accept) find(root,host.getString(R.string.pause_done)).performClick();
                        else dialog.cancel();
                    } finally { dialog.dismiss(); }
                }
                assertNotEquals(builtin,draft.activeKeyMappingProfile);
                assertEquals(53,draft.getActiveKeyMappings().get(96));
                assertSame(point,draft.controllerTouchZones.get(96));
            });
        }
    }

    @Test public void mappingAndZonesFitLocalizedLayouts() {
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            for (String tag : new String[]{"en","ru","de","fr","es","pt-BR","ja","zh-CN"}) {
                page.onActivity(host -> {
                    if (ModernPopup.forContext(host) == null) return;
                    Bitmap game = Bitmap.createBitmap(240,320, Bitmap.Config.RGB_565);
                    Configuration cfg = new Configuration(host.getResources().getConfiguration());
                    cfg.setLocale(Locale.forLanguageTag(tag));
                    cfg.fontScale = 1.25f;
                    ContextThemeWrapper ctx = new ContextThemeWrapper(host,R.style.AppTheme_NoActionBar);
                    ctx.applyOverrideConfiguration(cfg);
                    ProfileModel draft = new ProfileModel();
                    MapperDialog mapper = new MapperDialog(ctx,"Retro Snake",draft,()->{});
                    mapper.show();
                    Dialog zones = TouchZoneEditor.open(ctx,draft,game,()->fail("Unexpected save"));
                    try {
                        for (int[] size : new int[][]{{320,480},{440,440},{560,300}}) {
                            for (Dialog dialog : new Dialog[]{mapper,zones}) {
                                View root = content(dialog,size[0],size[1]);
                                View detect = find(root,ctx.getString(R.string.mapper_detect));
                                assertNotNull(tag,detect);
                                assertTrue(tag,detect.getWidth() > 0 && detect.getHeight() > 0);
                                assertTrue(tag,find(root,ctx.getString(R.string.pause_done)).getWidth()>0);
                                if ("ru".equals(tag) || "de".equals(tag))
                                    LocalizedMenuTest.capture(root,(dialog == mapper ? "pad-" : "zone-")+tag+"-"+size[0]);
                            }
                        }
                    } finally { zones.dismiss(); mapper.dismiss(); }
                });
            }
        }
    }
}
