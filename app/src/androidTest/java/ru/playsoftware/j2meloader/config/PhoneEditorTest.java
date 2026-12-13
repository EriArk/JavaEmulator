// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.res.Configuration;
import android.view.*;
import android.view.inspector.WindowInspector;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import java.util.Locale;
import android.content.Intent;
import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.nio.file.Files;
import androidx.test.core.app.ApplicationProvider;
import ru.playsoftware.j2meloader.util.Constants;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.LocalizedMenuTest;
import ru.playsoftware.j2meloader.ui.ColorChooser;
import static org.junit.Assert.*;

public class PhoneEditorTest {
    private static View find(View v, Object key) {
        if (key instanceof Class ? ((Class<?>)key).isInstance(v) : key.equals(v.getContentDescription())
                || (v instanceof TextView && key.equals(((TextView)v).getText().toString()))) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup)v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = find(g.getChildAt(i),key);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View prompt() {
        java.util.List<View> windows = WindowInspector.getGlobalWindowViews();
        return windows.get(windows.size()-1).findViewById(android.R.id.content);
    }

    private static void render(View root, String name, int w, int h) {
        float dp = root.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(w*dp),View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(Math.round(h*dp),View.MeasureSpec.AT_MOST));
        root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());
        root.getViewTreeObserver().dispatchOnPreDraw();
        assertTrue(root.findViewById(android.R.id.button1).getHeight() > 0);
        LocalizedMenuTest.capture(root, name + "-" + w);
    }

    private static void remove(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File child : children) remove(child);
        assertTrue(f.delete());
    }

    @Test public void classicColorButtonsSaveOnlyConfirmedColors() throws Exception {
        Context c = ApplicationProvider.getApplicationContext();
        File root = Files.createTempDirectory(c.getCacheDir().toPath(),"legacy-colors-").toFile();
        File app = new File(root, "converted/Palette");
        File dir = new File(root, "configs/Palette");
        assertTrue(app.mkdirs());
        assertTrue(dir.mkdirs());
        assertTrue(ProfilesManager.saveConfig(new ProfileModel(dir)));
        Intent intent = new Intent(Constants.ACTION_EDIT, Uri.parse(app.getPath()), c, ConfigActivity.class)
                .putExtra(Constants.KEY_MIDLET_NAME, "Palette").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int[] ids = {R.id.select_screen_background_color, R.id.update_keyboard_not_pressed_button_background_color,
                R.id.update_keyboard_not_pressed_button_label_color, R.id.update_keyboard_pressed_button_background_color,
                R.id.update_keyboard_pressed_button_label_color, R.id.update_keyboard_outline_color};
        int[] values = {0x329b92, 0x558bd0, 0xd49a55, 0xa478da, 0xd07387, 0xffffff};
        try {
            try (ActivityScenario<ConfigActivity> scene = ActivityScenario.launch(intent)) {
                for (int i = 0; i < ids.length; i++) {
                    int id = ids[i];
                    String code = String.format(Locale.ROOT,"#%06X",values[i]);
                    scene.onActivity(host -> assertTrue(host.findViewById(id).performClick()));
                    scene.onActivity(host -> {
                        View window = prompt();
                        assertTrue(find(window,code).performClick());
                        window.findViewById(android.R.id.button1).performClick();
                    });
                }
                scene.onActivity(host -> host.findViewById(ids[0]).performClick());
                scene.onActivity(host -> {
                    View window = prompt();
                    find(window,"#000000").performClick();
                    window.findViewById(android.R.id.button2).performClick();
                });
            }
            ProfileModel model = ProfilesManager.loadConfig(dir);
            assertArrayEquals(values, new int[]{model.screenBackgroundColor, model.vkBgColor,
                    model.vkFgColor, model.vkBgColorSelected, model.vkFgColorSelected, model.vkOutlineColor});
        } finally { remove(root); }
    }

    @Test public void dimensionsColorsAndCancel() {
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            page.onActivity(host -> {
                for (String lang : new String[]{"ru","de","en","fr","es","pt-BR","ja","zh-CN"}) {
                    Configuration cfg = new Configuration(host.getResources().getConfiguration());
                    cfg.setLocale(Locale.forLanguageTag(lang));
                    cfg.fontScale = 1.15f;
                    ContextThemeWrapper ctx = new ContextThemeWrapper(host,R.style.AppTheme_NoActionBar);
                    ctx.applyOverrideConfiguration(cfg);
                    int[] size = {0,0};
                    JavaScreen.pick(ctx,null,0,0,(w,h) -> {size[0]=w;size[1]=h;return true;});
                    View screen = prompt();
                    for (int[] bounds : new int[][]{{320,480},{440,440},{560,300}})
                        render(screen,"size-"+lang,bounds[0],bounds[1]);
                    EditText width = (EditText)find(screen,ctx.getString(R.string.PREF_WIDTH));
                    EditText height = (EditText)find(screen,ctx.getString(R.string.PREF_HEIGHT));
                    width.setText("0");
                    screen.findViewById(android.R.id.button1).performClick();
                    assertNotNull(width.getError());
                    width.setText("220");
                    height.setText("176");
                    find(screen,ctx.getString(R.string.phone_swap)).performClick();
                    screen.findViewById(android.R.id.button1).performClick();
                    assertArrayEquals(new int[]{176,220},size);

                    int[] color = {-1};
                    ColorChooser.show(ctx,ctx.getString(R.string.editor_color),0x734191,0x101218,v -> color[0]=v);
                    View picker = prompt();
                    for (int[] bounds : new int[][]{{320,480},{440,440},{560,300}})
                        render(picker,"color-"+lang,bounds[0],bounds[1]);
                    find(picker,"#329B92").performClick();
                    EditText hex = (EditText)find(picker,EditText.class);
                    assertEquals("#329B92",hex.getText().toString());
                    View wheel = find(picker,ctx.getString(R.string.phone_hue)+" 175°");
                    assertNotNull(wheel);
                    wheel.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));
                    assertNotEquals("#329B92",hex.getText().toString());
                    long now = android.os.SystemClock.uptimeMillis();
                    for (int action : new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}) {
                        MotionEvent touch = MotionEvent.obtain(now,now,action,wheel.getWidth() / 2f,
                                wheel.getHeight() / 2f,0);
                        assertTrue(wheel.dispatchTouchEvent(touch));
                        touch.recycle();
                    }
                    assertEquals("#9B9B9B",hex.getText().toString());
                    find(picker,ctx.getString(R.string.appearance_reset)).performClick();
                    assertEquals("#101218",hex.getText().toString());
                    picker.findViewById(android.R.id.button2).performClick();
                    assertEquals(-1,color[0]);

                    ColorChooser.show(ctx,ctx.getString(R.string.appearance_accent),0x111111,0,v -> color[0]=v);
                    View second = prompt();
                    ((EditText)find(second,EditText.class)).setText("abcdef");
                    second.findViewById(android.R.id.button1).performClick();
                    assertEquals(0xabcdef,color[0]);
                }
            });
        }
    }
}
