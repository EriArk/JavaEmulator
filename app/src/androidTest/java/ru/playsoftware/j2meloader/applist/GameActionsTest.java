/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.applist;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.lang.reflect.*;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import static org.junit.Assert.*;

public class GameActionsTest {
    private final android.content.SharedPreferences cards = InstrumentationRegistry.getInstrumentation()
            .getTargetContext().getSharedPreferences("game-archive-v1",0);
    private final boolean wasOnline = cards.getBoolean("online",false);
    private final boolean configured = cards.contains("online");
    @org.junit.Before public void keepFixturesOffline() { cards.edit().putBoolean("online",false).commit(); }
    @org.junit.After public void restoreOnlinePreference() {
        if (configured) cards.edit().putBoolean("online",wasOnline).commit();
        else cards.edit().remove("online").commit();
    }
    @Test public void externalGameKeepsEngineOwnedActionsWithoutJavaSettings() throws Exception {
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item item =
                new ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item("symbian:fixture", "Native fixture", "Symbian", "Fixture") {
                    public void launch(android.app.Activity activity, boolean settings) { fail("Navigation must not launch"); }
                    public void favorite() { }
                    public void rename(String title) { }
                    public boolean supportsUninstallReview() { return true; }
                };
        try (LibraryPreferencesSnapshot prefs = new LibraryPreferencesSnapshot(context);
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                try {
                    AppsListFragment fragment = (AppsListFragment) activity.getSupportFragmentManager().findFragmentById(R.id.container);
                    Method show = AppsListFragment.class.getDeclaredMethod("showActions", View.class, AppItem.class);
                    show.setAccessible(true); show.invoke(fragment, activity.findViewById(R.id.library_menu), item);
                    Field field = AppsListFragment.class.getDeclaredField("contextMenu"); field.setAccessible(true);
                    GameMenuDialog menu = (GameMenuDialog) field.get(fragment);
                    View view = menu.getWindow().getDecorView();
                    try {
                        assertNotNull(find(view,activity.getString(R.string.genre_edit)));
                        assertNotNull(find(view,activity.getString(R.string.library_play))); assertNull(find(view,activity.getString(R.string.game_display))); assertNull(find(view,activity.getString(R.string.game_controls)));
                        find(view,activity.getString(R.string.game_more)).performClick();
                        assertNotNull(find(view,activity.getString(R.string.settings_system_files))); assertNotNull(find(view,activity.getString(R.string.library_launch_export)));
                        assertNotNull(find(view,activity.getString(R.string.library_uninstall_phone))); assertNull(find(view,activity.getString(R.string.settings_title)));
                        find(view,activity.getString(R.string.library_edit_card)).performClick();
                        assertNotNull(find(view,activity.getString(R.string.library_card_title))); assertNull(find(view,activity.getString(R.string.library_artwork)));
                        back(view); back(view); assertNotNull(find(view,activity.getString(R.string.library_play)));
                    } finally { menu.dismiss(); }
                } catch (Exception e) { throw new AssertionError(e); }
            });
        }
    }

    @Test public void gameActionsKeepInformationSettingsAndLegacyMoreInOnePanel() throws Exception {
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File root=new File(context.getCacheDir(),"actions-"+java.util.UUID.randomUUID());
        File app=new File(root,"converted/fixture"), config=new File(root,"configs/fixture");
        assertTrue(app.mkdirs()); assertTrue(config.mkdirs());
        assertTrue(new File(app,Config.MIDLET_RES_FILE).createNewFile());
        ProfileModel saved=new ProfileModel(config); assertTrue(ProfilesManager.saveConfig(saved));
        AppItem item=new AppItem("actions-fixture","Fixture game","Fixture vendor","1") {
            @Override public String getPathExt(){return app.getAbsolutePath();}
        };
        try (LibraryPreferencesSnapshot prefs=new LibraryPreferencesSnapshot(context);
             ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity->{
                try {
                    AppsListFragment fragment=(AppsListFragment)activity.getSupportFragmentManager().findFragmentById(R.id.container);
                    Method show=AppsListFragment.class.getDeclaredMethod("showActions",View.class,AppItem.class); show.setAccessible(true);
                    show.invoke(fragment,activity.findViewById(R.id.library_menu),item);
                    Field field=AppsListFragment.class.getDeclaredField("contextMenu"); field.setAccessible(true);
                    GameMenuDialog menu=(GameMenuDialog)field.get(fragment);
                    View view=menu.getWindow().getDecorView();
                    try {
                        assertNotNull(find(view,activity.getString(R.string.genre_edit)));
                        assertNotNull(find(view,activity.getString(R.string.library_play))); assertNotNull(find(view,activity.getString(R.string.game_display))); assertNotNull(find(view,activity.getString(R.string.game_controls)));
                        assertNull(find(view,activity.getString(R.string.action_context_delete)));
                        find(view,activity.getString(R.string.library_information)).performClick();
                        assertTrue(menu.isShowing()); assertNotNull(find(view,activity.getString(R.string.genre_edit))); back(view);
                        find(view,activity.getString(R.string.game_display)).performClick(); assertNotNull(find(view,activity.getString(R.string.game_picture_size))); back(view);
                        assertNotNull(find(view,activity.getString(R.string.library_actions)));
                        find(view,activity.getString(R.string.game_controls)).performClick(); assertNotNull(find(view,activity.getString(R.string.game_controller_mapping))); back(view);
                        find(view,activity.getString(R.string.game_more)).performClick();
                        assertNotNull(find(view,activity.getString(R.string.settings_title))); assertNotNull(find(view,activity.getString(R.string.library_edit_card)));
                        assertTrue("Reinstall retained", buttons(view).stream().anyMatch(s->s.contains(activity.getString(R.string.action_reinstall))));
                        assertTrue("Delete retained", buttons(view).stream().anyMatch(s->s.contains(activity.getString(R.string.action_context_delete))));
                        find(view,activity.getString(R.string.library_edit_card)).performClick(); assertNotNull(find(view,activity.getString(R.string.library_artwork))); back(view);
                        assertNotNull(find(view,activity.getString(R.string.settings_title)));
                    } finally { menu.dismiss(); }
                } catch(Exception e) {throw new AssertionError(e);}
            });
            assertEquals(saved.screenScaleType,ProfilesManager.loadConfig(config).screenScaleType);
        } finally { remove(root); }
    }
    private static void remove(File f){File[] children=f.listFiles();if(children!=null)for(File child:children)remove(child);assertTrue(f.delete());}
    private static void back(View v){View b=description(v,v.getContext().getString(R.string.menu_back));assertNotNull(b);b.performClick();}
    private static View description(View v,String s){if(s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View r=description(((ViewGroup)v).getChildAt(i),s);if(r!=null)return r;}return null;}
    private static View find(View v,String s){if(v instanceof android.widget.TextView&&s.contentEquals(((android.widget.TextView)v).getText()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View r=find(((ViewGroup)v).getChildAt(i),s);if(r!=null)return r;}return null;}
    private static java.util.List<String> buttons(View v){java.util.List<String> result=new java.util.ArrayList<>();
        if(v instanceof Button)result.add(((Button)v).getText().toString());
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)result.addAll(buttons(((ViewGroup)v).getChildAt(i)));return result;}
}
