// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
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

    @Test public void controlsKeepDraftAcrossPages() {
        try (ActivityScenario<MainActivity> page = ActivityScenario.launch(MainActivity.class)) {
            page.onActivity(host -> {
                if (ModernPopup.forContext(host) == null) return;
                for (String tag : new String[]{"en","ru","de","fr","es","pt-BR","ja","zh-CN"}) {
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
                            assertTrue(find(root,ctx.getString(R.string.game_try_in_game)).performClick());
                            menu.onBackPressed();
                            content(menu,size[0],size[1]);
                            assertNotNull(tag,find(root,ctx.getString(R.string.game_controller_mapping)));
                        }
                        assertEquals(3, previews[0]);
                    } finally { menu.dismiss(); }
                }
            });
        }
    }
}
