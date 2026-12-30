/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import ru.playsoftware.j2meloader.R;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;

public class SharedProfileUiTest {
    private GameMenuDialog menu;
    private void main(Runnable r){InstrumentationRegistry.getInstrumentation().runOnMainSync(r);}
    private View find(View v,String text){
        if(v instanceof TextView && text.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View found=find(((ViewGroup)v).getChildAt(i),text);if(found!=null)return found;}
        return null;
    }
    private View described(View view,String label){
        if(label.contentEquals(view.getContentDescription()==null?"":view.getContentDescription()))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){View v=described(((ViewGroup)view).getChildAt(i),label);if(v!=null)return v;}
        return null;
    }
    private void press(String text){waitFor(text);main(()->{View v=find(menu.getWindow().getDecorView(),text);assertNotNull(text,v);v.performClick();});}
    private void waitFor(String text){
        for(int i=0;i<100;i++){boolean[] found={false};main(()->found[0]=find(menu.getWindow().getDecorView(),text)!=null);if(found[0])return;android.os.SystemClock.sleep(50);}fail(text);
    }
    // A landscape launcher can trigger a second activity instance while the first
    // window is rotating into the configured settings orientation.
    private void waitForHost(ActivityScenario<SettingsActivity> scenario) {
        SettingsActivity[] focused = {null};
        for (int i = 0; i < 100; i++) {
            SettingsActivity previous = focused[0];
            scenario.onActivity(host -> focused[0] = host.hasWindowFocus() ? host : null);
            if (previous != null && previous == focused[0]) return;
            android.os.SystemClock.sleep(80);
        }
        fail("Settings did not receive focus");
    }

    private void chooseBase(String name) {
        String action = menu.text(R.string.editor_base) + " · " + menu.text(R.string.shared_profiles_default);
        press(action);
        press(name);
    }

    private void confirm() {
        android.app.UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        android.accessibilityservice.AccessibilityServiceInfo info = ui.getServiceInfo();
        int previous = info.flags;
        try {
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            ui.setServiceInfo(info);
            for (int i = 0; i < 60; i++) {
                android.view.accessibility.AccessibilityNodeInfo window = ui.getRootInActiveWindow();
                if (window != null) {
                    for (android.view.accessibility.AccessibilityNodeInfo button :
                            window.findAccessibilityNodeInfosByViewId("android:id/button1")) {
                        if (button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return;
                    }
                }
                android.os.SystemClock.sleep(50);
            }
            fail("Confirmation button did not appear");
        } finally {
            info.flags = previous;
            ui.setServiceInfo(info);
        }
    }

    private void capture(String name)throws Exception{
        android.os.SystemClock.sleep(250);android.graphics.Bitmap bitmap=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();assertNotNull(bitmap);
        Context c=ApplicationProvider.getApplicationContext();File folder=new File(c.getFilesDir(),"profile-ui-captures");folder.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(folder,name+".png"))){assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));}bitmap.recycle();
    }
    private void remove(File f)throws Exception{File[] children=f.listFiles();if(children!=null)for(File c:children)remove(c);assertTrue(f.delete());}
    private View prompt() {
        java.util.List<View> windows = android.view.inspector.WindowInspector.getGlobalWindowViews();
        return windows.get(windows.size()-1);
    }

    @Test public void newTouchProfileIsADraftUntilSavedAndCanBecomeTheDefault() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File root = Files.createTempDirectory(context.getCacheDir().toPath(), "touch-draft-").toFile();
        File dir = new File(root, "configs/Example");
        assertTrue(dir.mkdirs());
        ProfileModel game = new ProfileModel(dir);
        assertTrue(ProfilesManager.saveConfig(game));
        SharedProfiles.Store store = SharedProfiles.CONTROLS;
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            waitForHost(scenario);
            scenario.onActivity(host -> menu = SharedProfileDialog.show(host, game, null));
            press(menu.text(R.string.settings_profiles));
            press(menu.text(R.string.add_profile_description));
            main(() -> {
                View window = prompt();
                ((android.widget.EditText) nameInput(window)).setText("FreshPad");
                TextView edit = window.findViewById(android.R.id.button1);
                assertEquals(menu.text(R.string.edit), edit.getText().toString());
                assertTrue(edit.performClick());
            });
            waitFor(menu.text(R.string.save_profile));
            assertTrue(store.read(root).profiles.isEmpty());
            press(menu.text(R.string.save_profile));
            waitFor(menu.text(R.string.layout_default_use));
            SharedProfiles.Catalog saved = store.read(root);
            assertEquals(1, saved.profiles.size());
            assertEquals("FreshPad", saved.profiles.get(0).name);
            assertNull(store.touchDefault(saved));
            press(menu.text(R.string.layout_default_use));
            confirm();
            waitFor(menu.text(R.string.layout_default) + " · FreshPad");
            assertEquals(saved.profiles.get(0).id, store.touchDefault(store.read(root)).id);
        } finally {
            main(() -> { if (menu != null) menu.dismiss(); });
            remove(root);
        }
    }

    @Test public void chooseGlobalDimensionsAndReuseGameProfiles() throws Exception {
        Context c = ApplicationProvider.getApplicationContext();
        File root = Files.createTempDirectory(c.getCacheDir().toPath(),"profile-edit-").toFile();
        File dir = new File(root,"configs/Game");
        assertTrue(dir.mkdirs());
        ProfileModel game = new ProfileModel(dir);
        assertTrue(ProfilesManager.saveConfig(game));
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            waitForHost(scenario);
            for (SharedProfiles.Store store : new SharedProfiles.Store[]{SharedProfiles.GRAPHICS, SharedProfiles.CONTROLS}) {
                String label = store.graphics ? "Night" : "Arcade";
                if (store.graphics) game.screenBackgroundColor = 0x124689;
                else game.touchTheme = 2;
                boolean[] edit = {false};
                scenario.onActivity(host -> menu = SharedProfileDialog.show(host,game,null,store,() -> edit[0] = true));
                waitFor(menu.text(R.string.phone_edit));
                capture("phone-" + label);
                press(menu.text(R.string.editor_from_game));
                main(() -> {
                    View window = prompt();
                    ((android.widget.EditText)nameInput(window)).setText(label);
                    window.findViewById(android.R.id.button1).performClick();
                });
                assertEquals(1,store.read(root).profiles.size());
                press(menu.text(R.string.editor_reset));
                main(() -> prompt().findViewById(android.R.id.button1).performClick());
                assertEquals(0,store.overrides(game).size());
                chooseBase(label);
                if (store.graphics) {
                    assertEquals(0x124689,game.screenBackgroundColor);
                    press(menu.text(R.string.settings_profiles));
                    press(menu.text(R.string.phone_screen) + " · " + menu.text(R.string.pref_orientation_auto));
                    main(() -> {
                        View window = prompt();
                        ((android.widget.EditText)described(window,menu.text(R.string.PREF_WIDTH))).setText("176");
                        ((android.widget.EditText)described(window,menu.text(R.string.PREF_HEIGHT))).setText("220");
                        window.findViewById(android.R.id.button1).performClick();
                    });
                    assertEquals(176,store.read(root).javaMeWidth);
                    assertEquals(240,game.screenWidth);
                    main(() -> menu.onBackPressed());
                } else assertEquals(2,game.touchTheme);
                assertTrue(ProfilesManager.saveConfig(game));
                assertEquals(store.profileId(game),store.profileId(ProfilesManager.loadConfig(dir)));
                press(menu.text(R.string.phone_edit));
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                assertTrue(edit[0]);
            }
        } finally {
            main(() -> { if (menu != null) menu.dismiss(); });
            remove(root);
        }
    }

    private View nameInput(View v) {
        if (v instanceof android.widget.EditText) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)v).getChildCount(); i++) {
            View match = nameInput(((ViewGroup)v).getChildAt(i));
            if (match != null) return match;
        }
        return null;
    }

    @Test public void choosesNamedBaseClearsOverridesAndBulkAssignsTwoGames()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();File root=Files.createTempDirectory(c.getCacheDir().toPath(),"shared-ui-").toFile();
        SharedProfiles.Catalog catalog=new SharedProfiles.Catalog();
        SharedProfiles.Entry pad=SharedProfiles.create(catalog,"Standard Gamepad",new com.google.gson.JsonObject());pad.values.addProperty("touchLayout",1);pad.values.addProperty("touchTheme",2);
        SharedProfiles.create(catalog,"Full Keypad",new com.google.gson.JsonObject()).values.addProperty("touchLayout",0);SharedProfiles.write(root,catalog);
        File one=new File(root,"configs/First game"),two=new File(root,"configs/Second game");assertTrue(one.mkdirs());assertTrue(two.mkdirs());
        ProfileModel game=new ProfileModel(one);game.touchTheme=0;assertTrue(ProfilesManager.saveConfig(game));assertTrue(ProfilesManager.saveConfig(new ProfileModel(two)));
        try(ActivityScenario<SettingsActivity> scenario=ActivityScenario.launch(SettingsActivity.class)){
            waitForHost(scenario);
            scenario.onActivity(activity->menu=SharedProfileDialog.show(activity,game,null));
            chooseBase("Standard Gamepad");
            assertEquals(pad.id,game.sharedProfileId);assertEquals(2,game.touchTheme);capture("game-profile");
            press(menu.text(R.string.settings_profiles));capture("profile-manager");press(menu.text(R.string.shared_profiles_assign));
            press("First game");press("Second game");press(menu.text(R.string.manage_choose));press("Standard Gamepad");
            press(menu.text(R.string.manage_reset, menu.text(R.string.profile_touch)));press(menu.text(R.string.manage_apply));android.os.SystemClock.sleep(250);
            capture("bulk-confirmation");
            confirm();
            waitFor(menu.text(R.string.add_profile_description));
            assertEquals(pad.id,ProfilesManager.loadConfig(one).sharedProfileId);assertEquals(pad.id,ProfilesManager.loadConfig(two).sharedProfileId);
            assertEquals(Integer.valueOf(1),ProfilesManager.loadConfig(two).touchLayout);
            press("Standard Gamepad");press(menu.text(R.string.manage_edit));capture("shared-editor");
        }finally{main(()->{if(menu!=null)menu.dismiss();});remove(root);}
    }
    private android.widget.Spinner spinner(View view) {
        if(view instanceof android.widget.Spinner)return (android.widget.Spinner)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            android.widget.Spinner found=spinner(((ViewGroup)view).getChildAt(i));if(found!=null)return found;
        }
        return null;
    }
    @Test public void graphicsEditorSelectsShaderWithoutChangingControlProfile()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();File root=Files.createTempDirectory(c.getCacheDir().toPath(),"graphics-ui-").toFile();
        SharedProfiles.Catalog catalog=new SharedProfiles.Catalog();
        SharedProfiles.Entry image=SharedProfiles.GRAPHICS.create(catalog,"My image",new com.google.gson.JsonObject());image.values.addProperty("RetroShader",2);SharedProfiles.GRAPHICS.write(root,catalog);
        File dir=new File(root,"configs/Game");assertTrue(dir.mkdirs());ProfileModel game=new ProfileModel(dir);game.sharedProfileId="independent-pad";game.touchSize=2;assertTrue(ProfilesManager.saveConfig(game));
        try(ActivityScenario<SettingsActivity> scenario=ActivityScenario.launch(SettingsActivity.class)){
            waitForHost(scenario);
            scenario.onActivity(activity->menu=SharedProfileDialog.show(activity,game,null,SharedProfiles.GRAPHICS));
            chooseBase("My image");assertEquals(image.id,game.graphicsProfileId);assertEquals(2,game.retroShader);assertEquals("independent-pad",game.sharedProfileId);assertEquals(2,game.touchSize);
            press(menu.text(R.string.settings_profiles));press("My image");press(menu.text(R.string.manage_edit));
            main(()->{
                View rootView=menu.getWindow().getDecorView();assertNotNull(find(rootView,menu.text(R.string.game_image_preset)));assertNull(find(rootView,menu.text(R.string.game_touch_layout)));
                View label=find(rootView,menu.text(R.string.game_image_preset));android.widget.Spinner choice=spinner((View)label.getParent());assertNotNull(choice);choice.setSelection(3);
            });
            android.os.SystemClock.sleep(250);capture("graphics-editor");press(menu.text(R.string.edit_save));android.os.SystemClock.sleep(250);
            confirm();waitFor(menu.text(R.string.add_profile_description));assertEquals(1,SharedProfiles.GRAPHICS.read(root).profiles.get(0).values.get("RetroShader").getAsInt());
            assertEquals("independent-pad",game.sharedProfileId);assertEquals(2,game.touchSize);
        }finally{main(()->{if(menu!=null)menu.dismiss();});remove(root);}
    }

    @Test public void physicalEditorSavesSharedBindingsWithoutChangingOtherCategories()throws Exception{
        Context c=ApplicationProvider.getApplicationContext();File root=Files.createTempDirectory(c.getCacheDir().toPath(),"physical-ui-").toFile();
        SharedProfiles.Catalog catalog=new SharedProfiles.Catalog();
        SharedProfiles.Entry entry=SharedProfiles.PHYSICAL.create(catalog,"My controller",new com.google.gson.JsonObject());SharedProfiles.PHYSICAL.write(root,catalog);
        File dir=new File(root,"configs/Game");assertTrue(dir.mkdirs());ProfileModel game=new ProfileModel(dir);game.sharedProfileId="touch-profile";game.graphicsProfileId="image-profile";assertTrue(ProfilesManager.saveConfig(game));
        try(ActivityScenario<SettingsActivity> scenario=ActivityScenario.launch(SettingsActivity.class)){
            waitForHost(scenario);
            scenario.onActivity(activity->menu=SharedProfileDialog.show(activity,game,null,SharedProfiles.PHYSICAL));
            chooseBase("My controller");assertEquals(entry.id,game.physicalProfileId);
            press(menu.text(R.string.settings_profiles));press("My controller");press(menu.text(R.string.manage_edit));capture("physical-profile-editor");
            press(menu.text(R.string.game_controller_mapping));
            java.lang.reflect.Field editor=GameMenuDialog.class.getDeclaredField("editor");editor.setAccessible(true);
            android.app.Dialog dialog=(android.app.Dialog)editor.get(menu);assertNotNull(dialog);
            main(()->{
                View rootView=dialog.getWindow().getDecorView();
                if (menu.modern()) {
                    View list=described(rootView,menu.text(R.string.game_controller_mapping));
                    assertNotNull(list);
                    list.performClick();
                }
                View sticks=find(rootView,menu.text(R.string.controls_sticks));assertNotNull(sticks);sticks.performClick();
                View up=described(rootView,menu.text(R.string.controls_right_stick_direction, menu.labels(R.array.controls_directions)[0]));assertNotNull(up);up.performClick();
                View five=described(rootView,menu.text(R.string.controls_phone_key, "5"));assertNotNull(five);five.performClick();
            });
            capture("physical-button-mapper");
            main(()->{View save=find(dialog.getWindow().getDecorView(),menu.text(menu.modern() ? R.string.pause_done : R.string.controls_use_mapping));assertNotNull(save);save.performClick();});
            press(menu.text(R.string.edit_save));android.os.SystemClock.sleep(250);
            confirm();waitFor(menu.text(R.string.add_profile_description));
            assertTrue(SharedProfiles.PHYSICAL.read(root).profiles.get(0).values.has("KeyMappingProfiles"));
            ProfileModel loaded=SharedProfiles.PHYSICAL.editor(SharedProfiles.PHYSICAL.read(root),entry.id);
            assertEquals(53,loaded.getActiveKeyMappings().get(-1021));
            assertEquals(-3,loaded.getActiveKeyMappings().get(-1003));
            assertEquals("touch-profile",game.sharedProfileId);assertEquals("image-profile",game.graphicsProfileId);
            capture("physical-profile-manager");
        }finally{main(()->{if(menu!=null)menu.dismiss();});remove(root);}
    }


    @Test public void onlyAmbiguousLayoutAsksAtActionTime() throws Exception {
        Context c=ApplicationProvider.getApplicationContext();
        File root=Files.createTempDirectory(c.getCacheDir().toPath(),"layout-source-").toFile();
        ProfileModel game=new ProfileModel(new File(root,"configs/Game"));
        game.platformControls=ru.playsoftware.j2meloader.input.PlatformControls.forEngine("playdate");
        SharedProfiles.Store store=SharedProfiles.CONTROLS;
        SharedProfiles.Catalog catalog=new SharedProfiles.Catalog();
        ProfileModel pad=new ProfileModel();
        pad.touchLayout=ru.playsoftware.j2meloader.input.TouchDeck.GAMEPAD;
        pad.touchLeftStick=true;
        store.create(catalog,"ActionProfile",store.values(pad)).controlSet="phone";
        pad.platformTouchMappings=new java.util.HashMap<>();
        pad.platformTouchMappings.put("platform:gp32:55",55);
        store.create(catalog,"Old GP32",store.values(pad));
        pad.platformTouchMappings.put("platform:zeebo:55",55);
        store.create(catalog,"Two systems",store.values(pad));
        store.write(root,catalog);
        try (ActivityScenario<SettingsActivity> scenario=ActivityScenario.launch(SettingsActivity.class)) {
            waitForHost(scenario);
            scenario.onActivity(host -> menu=SharedProfileDialog.show(host,game,null,store));
            press(menu.text(R.string.template_use));
            press("Two systems");
            waitFor(menu.text(R.string.template_source));
            waitFor("GP32");
            waitFor("Zeebo");
            capture("ambiguous-source");
            main(()->{
                assertNull(find(menu.getWindow().getDecorView(),"Playdate"));
                menu.onBackPressed();
            });
            waitFor("Two systems");
            assertNull(store.read(root).profiles.get(2).controlSet);
            press("Two systems");
            press("GP32");
            android.os.SystemClock.sleep(500);
            main(()->assertNotNull(described(prompt(),menu.text(R.string.controls_touch_preview))));
            capture("different-source");
            assertNull(store.read(root).profiles.get(2).controlSet);
            main(()->menu.dismiss());
        } finally {remove(root);}
    }

    @Test public void selectAndRestoreTouchDefaultWithoutAssigningTheOpenGame() throws Exception {
        Context c = ApplicationProvider.getApplicationContext();
        File root = Files.createTempDirectory(c.getCacheDir().toPath(),"layout-default-").toFile();
        ProfileModel game = new ProfileModel(new File(root,"configs/Game"));
        SharedProfiles.Store store = SharedProfiles.CONTROLS;
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        SharedProfiles.Entry entry = store.create(catalog,"ActionProfile",store.values(game));
        entry.controlSet = "phone";
        store.write(root,catalog);
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            waitForHost(scenario);
            scenario.onActivity(host -> menu=SharedProfileDialog.show(host,game,null,store));
            press(menu.text(R.string.settings_profiles));
            press(entry.name);
            press(menu.text(R.string.layout_default_use));
            confirm();
            press(menu.text(R.string.layout_default) + " · " + entry.name);
            assertEquals(entry.id,store.read(root).touchDefaultId);
            press(menu.text(R.string.layout_default_clear));
            confirm();
            waitFor(menu.text(R.string.layout_default) + " · " + menu.text(R.string.layout_default_off));
            assertNull(store.read(root).touchDefaultId);
            assertNull(game.sharedProfileId);
            assertEquals(0,game.sharedOverrides.size());
            main(()->menu.dismiss());
        } finally { remove(root); }
    }

    @Test public void knownLayoutsGoStraightToEditableCopy() throws Exception {
        Context c = ApplicationProvider.getApplicationContext();
        File root = Files.createTempDirectory(c.getCacheDir().toPath(),"layout-known-").toFile();
        ProfileModel game = new ProfileModel(new File(root,"configs/Game"));
        SharedProfiles.Store store = SharedProfiles.CONTROLS;
        SharedProfiles.Catalog catalog = new SharedProfiles.Catalog();
        ProfileModel layout = new ProfileModel();
        layout.touchLayout = ru.playsoftware.j2meloader.input.TouchDeck.GAMEPAD;
        layout.touchLeftStick = true;
        store.create(catalog,"ActionProfile",store.values(layout)).controlSet = "phone";
        layout.touchLayout = ru.playsoftware.j2meloader.input.TouchDeck.PHONE;
        store.create(catalog,"Native",store.values(layout)).controlSet = "zeebo";
        layout.platformTouchMappings = new java.util.HashMap<>();
        layout.platformTouchMappings.put("platform:gp32:55",55);
        store.create(catalog,"Older",store.values(layout));
        store.write(root,catalog);
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            waitForHost(scenario);
            for (String title : new String[]{"ActionProfile","Native","Older"}) {
                scenario.onActivity(host -> menu=SharedProfileDialog.show(host,game,null,store));
                press(menu.text(R.string.settings_profiles));
                press(title);
                press(menu.text(R.string.template_options));
                waitFor(menu.text(R.string.template_export));
                waitFor(menu.text(R.string.template_share));
                main(()->assertNull(find(menu.getWindow().getDecorView(),menu.text(R.string.template_source))));
                if ("ActionProfile".equals(title)) capture("template-actions");
                press(menu.text(R.string.template_copy));
                android.os.SystemClock.sleep(400);
                main(()->assertNotNull(described(prompt(),menu.text(R.string.controls_touch_preview))));
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                main(()->menu.dismiss());
            }
            assertNull(store.read(root).profiles.get(2).controlSet);
        } finally { remove(root); }
    }

    @Test public void searchReachesDefaultOpacityAndReturnsToTheSameResults() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            waitForHost(scenario);
            scenario.onActivity(host -> {
                View search = described(host.getWindow().getDecorView(), host.getString(R.string.find_setting));
                assertNotNull(search);
                search.performClick();
            });
            android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
            instrumentation.waitForIdleSync();
            android.widget.EditText[] field = new android.widget.EditText[1];
            scenario.onActivity(host -> {
                field[0] = (android.widget.EditText) prompt().findFocus();
                String suffix = " · " + host.getString(R.string.profile_touch);
                String defaults = suffix + " · " + host.getString(R.string.shared_profiles_default);
                field[0].setText("phone resolution");
                assertNotNull(find(prompt(),host.getString(R.string.game_phone_resolution) + " · " + host.getString(R.string.profile_video)));
                field[0].setText("import layout");
                assertNotNull(find(prompt(),host.getString(R.string.template_import) + suffix));
                field[0].setText("stick");
                assertNotNull(find(prompt(),host.getString(R.string.edit_stick) + defaults));
                field[0].setText("vibration");
                assertNotNull(find(prompt(),host.getString(R.string.game_feedback) + defaults));
                field[0].setText("button opacity");
                find(prompt(), host.getString(R.string.touch_button_opacity) + defaults).performClick();
            });
            boolean[] reached = {false};
            for (int attempt = 0; !reached[0] && attempt < 60; attempt++) {
                android.os.SystemClock.sleep(80);
                scenario.onActivity(host -> {
                    View slider = described(prompt(),host.getString(R.string.touch_button_opacity));
                    reached[0] = slider != null && slider.hasFocus() && slider.isShown();
                });
            }
            assertTrue("Opacity did not receive focus", reached[0]);
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            instrumentation.waitForIdleSync();
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            instrumentation.waitForIdleSync();
            main(() -> {
                assertTrue(field[0].isShown());
                assertEquals("button opacity", field[0].getText().toString());
            });
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        }
    }
}
