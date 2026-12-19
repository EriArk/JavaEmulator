package ru.playsoftware.j2meloader.config;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import static org.junit.Assert.*;

public class GamePresetsUiTest {
    private ActivityScenario<SettingsActivity> scenario;
    private GameMenuDialog menu;
    private GameSettingsPages pages;
    private ProfileModel source, applied;
    private int backs;

    @Before public void setup() {
        scenario = ActivityScenario.launch(SettingsActivity.class);
        scenario.onActivity(activity -> {
            source = new ProfileModel(activity.getCacheDir());
            source.systemProperties = "microedition.platform: My custom phone\nmy.option: keep\n";
            source.screenWidth = 176; source.screenHeight = 220;
            menu = new GameMenuDialog(activity, "Preset fixture"); menu.show();
            pages = new GameSettingsPages(menu, source, true, new GameSettingsPages.Host() {
                public void preview(ProfileModel draft) { applied = ProfilesManager.copy(draft); }
                public void mapping(ProfileModel draft, Runnable back) { }
                public void advanced() { }
                public void back() { backs++; }
            });
        });
    }
    @After public void close() { scenario.onActivity(activity -> menu.dismiss()); scenario.close(); }
    private View root() { return menu.getWindow().getDecorView(); }
    private void idle() { InstrumentationRegistry.getInstrumentation().waitForIdleSync(); }
    private void choose(int index) {
        scenario.onActivity(activity -> ((Spinner) find(root(), Spinner.class, null)).setSelection(index)); idle();
    }
    private void choose(String label, int index) {
        scenario.onActivity(activity -> ((Spinner)find((View)find(root(),TextView.class,label).getParent(),
                Spinner.class,null)).setSelection(index)); idle();
    }

    @Test public void nativePhoneDisplayOffersOnlySupportedOptionsAndStagesADraft() {
        scenario.onActivity(a -> {
            menu.dismiss(); menu = new GameMenuDialog(a, "Native phone fixture"); menu.useEdgePanel(); menu.show();
            pages = new GameSettingsPages(menu, source, false, false, new GameSettingsPages.Host() {
                public void preview(ProfileModel draft) { applied = ProfilesManager.copy(draft); }
                public void mapping(ProfileModel draft, Runnable back) { }
                public void advanced() { fail("Native phone must not open Java compatibility"); }
                public void back() { backs++; }
            });
            pages.nativePhoneDisplay();
            for (String absent : new String[]{"Enhancements", "Smoothing", "Advanced", "Phone resolution", "CPU budget"})
                assertNull(absent, find(root(), TextView.class, absent));
            View label = find(root(), TextView.class, "Picture size");
            assertTrue("Setting labels open their choices", label.isClickable());
            assertFalse("Controller navigation uses the selector, not a duplicate label stop", label.isFocusable());
            Spinner selector = (Spinner) find((View)label.getParent(), Spinner.class, null);
            assertNotNull(selector.getBackground());
            if (ru.playsoftware.j2meloader.ui.ModernPopup.forContext(a) == null)
                assertTrue(selector.getBackground() instanceof ru.playsoftware.j2meloader.ui.ConsoleSurface);
            else assertNotNull(selector.getPopupBackground());
            assertEquals(3, ((Spinner)find((View)label.getParent(), Spinner.class, null)).getCount());
        }); idle();
        choose("Picture size", 2); choose("Image rotation", 2); choose("Frame rate limit", 4);
        scenario.onActivity(a -> {
            assertEquals(1, source.screenScaleType); assertEquals(0, source.screenRotation); assertNull(applied);
            find(root(), TextView.class, "Try in game").performClick();
            assertEquals(2, applied.screenScaleType); assertEquals(180, applied.screenRotation);
            assertEquals(30, applied.getNativeFpsLimit()); assertEquals(source.fpsLimit, applied.fpsLimit);
            assertEquals(source.systemProperties, applied.systemProperties);
            pages.controls();
            assertNotNull(find(root(), TextView.class, "Controller mapping"));
            assertNull(find(root(), TextView.class, "Legacy layout editor"));
            pages.nativePhoneDisplay();
            assertEquals(180, pages.draft().screenRotation);
        });
    }

    @Test public void nativeScreenOrientationIsAnExplicitDraftNotImageRotation() throws Exception {
        scenario.onActivity(a -> pages.nativePhoneDisplay(7)); idle();
        choose("Emulated screen (experimental)", 1);
        scenario.onActivity(a -> {
            assertEquals(0, source.getSymbianScreenPreset()); assertNull(applied);
            assertEquals(0, pages.draft().screenRotation);
            assertEquals(1, pages.draft().getSymbianScreenPreset());
            assertEquals(3, ((Spinner)find((View)find(root(), TextView.class,
                    "Emulated screen (experimental)").getParent(), Spinner.class, null)).getCount());
        });
        if ("true".equals(InstrumentationRegistry.getArguments().getString("guestScreenUi"))) {
            android.graphics.Bitmap image=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            assertNotNull(image);
            java.io.File file=new java.io.File(InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir(null),"guest-screen-menu.png");
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)) {
                assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));
            } finally { image.recycle(); }
        }
        scenario.onActivity(a -> {
            find(root(),TextView.class,"Try changes").performClick();
            assertEquals(1,applied.getSymbianScreenPreset());
            assertEquals(0,applied.screenRotation);
            pages.nativePhoneDisplay(1);
            assertNull(find(root(),TextView.class,"Emulated screen (experimental)"));
            assertEquals(0,pages.draft().getSymbianScreenPreset());
        });
    }

    @Test public void nativeScreenChoicesUseStablePresetIdsWhenModesAreMissing() {
        scenario.onActivity(a -> pages.nativePhoneDisplay(5)); idle();
        scenario.onActivity(a -> {
            Spinner options = (Spinner)find((View)find(root(), TextView.class,
                    "Emulated screen (experimental)").getParent(), Spinner.class, null);
            assertEquals(2, options.getCount());
            assertTrue(options.getItemAtPosition(1).toString().startsWith("Landscape"));
        });
        choose("Emulated screen (experimental)", 1);
        scenario.onActivity(a -> {
            assertEquals(2, pages.draft().getSymbianScreenPreset());
            assertEquals(0, source.getSymbianScreenPreset());
            pages.nativePhoneDisplay(3);
            assertEquals(0, pages.draft().getSymbianScreenPreset());
        }); idle();
        choose("Emulated screen (experimental)", 1);
        scenario.onActivity(a -> {
            assertEquals(1, pages.draft().getSymbianScreenPreset());
            pages.nativePhoneDisplay(-1);
            assertEquals(0, pages.draft().getSymbianScreenPreset());
            assertNull(find(root(), TextView.class, "Emulated screen (experimental)"));
            assertNotNull(find(root(), TextView.class, a.getString(ru.playsoftware.j2meloader.R.string.symbian_screen_pending)));
        });
    }

    @Test public void standaloneRetroPresetsHideConflictingControlsAndRequireTry() {
        scenario.onActivity(a -> {
            pages.draft().screenEffect=2; pages.draft().fsrUpscaling=true;
            pages.draft().frameInterpolation=true; pages.draft().screenFilter=true;
            pages.enhancements();
        }); idle();
        for(int mode : new int[]{ImagePresets.XBRZ,ImagePresets.CRT_EASY}) {
            choose("Image preset",mode);
            scenario.onActivity(a -> {
                assertNull(find(root(),TextView.class,"Frame interpolation"));
                assertNull(find(root(),TextView.class,"Fine tuning"));
                assertEquals(0,source.getRetroShader());
                pages.display();
                assertNull(find(root(),TextView.class,"Smoothing"));
                assertNull(find(root(),TextView.class,"Screen effect"));
                pages.enhancements();
                find(root(),TextView.class,"Try changes").performClick();
                assertEquals(mode,ImagePresets.selected(applied,true));
                assertFalse(applied.frameInterpolation); assertFalse(applied.fsrUpscaling);
                assertEquals(0,applied.screenEffect);
            }); idle();
        }
        choose("Image preset",ImagePresets.CUSTOM);
        scenario.onActivity(a -> {
            assertEquals(0,pages.draft().getRetroShader());
            assertNotNull(find(root(),TextView.class,"FSR 1.0 upscaling"));
        });
    }

    @Test public void enhancementsRequireTryAndNeverChangeGuestSpeed() {
        scenario.onActivity(activity -> {
            pages.enhancements();
            find(root(), TextView.class, "Frame interpolation").performClick();
            assertFalse(source.fsrUpscaling); assertNull(applied);
        });
        choose("Image preset", ImagePresets.ENHANCED);
        scenario.onActivity(activity -> {
            find(root(), TextView.class, "Try changes").performClick();
            assertTrue(applied.fsrUpscaling); assertTrue(applied.frameInterpolation);
            assertEquals(source.emulationSpeed, applied.emulationSpeed);
            assertEquals(source.fpsLimit, applied.fpsLimit);
        });
    }

    @Test public void integerPictureSizeRequiresTryAndPreservesIndependentSettings() {
        scenario.onActivity(a -> {
            pages.draft().screenFilter=true; pages.draft().fsrUpscaling=true;
            pages.draft().screenEffect=2; pages.draft().screenScaleRatio=75;
            pages.display();
        }); idle(); choose("Picture size",3);
        scenario.onActivity(a -> {
            assertEquals(1,source.screenScaleType); assertNull(applied);
            find(root(),TextView.class,"Try changes").performClick();
            assertEquals(3,applied.screenScaleType); assertEquals(100,applied.screenScaleRatio);
            assertTrue(applied.screenFilter); assertTrue(applied.fsrUpscaling);
            assertEquals(2,applied.screenEffect);
            ProfilesManager.beginPreview(source); ProfilesManager.copyInto(applied,source);
            ProfilesManager.undoPreview(source); assertEquals(1,source.screenScaleType);
        });
    }

    @Test public void mophunBudgetIsSeparateAndRequiresTry() {
        scenario.onActivity(activity -> {
            pages = new GameSettingsPages(menu, source, true, false, new GameSettingsPages.Host() {
                public void preview(ProfileModel draft) { applied = ProfilesManager.copy(draft); }
                public void mapping(ProfileModel draft, Runnable back) { }
                public void advanced() { }
                public void back() { }
            });
            pages.enhancements();
            find(root(), TextView.class, "Frame interpolation").performClick();
            assertFalse(source.frameInterpolation); assertFalse(source.fsrUpscaling);
        });
        idle(); choose("Image preset", ImagePresets.ENHANCED);
        scenario.onActivity(activity -> {
            View budget = find(root(), TextView.class, "CPU budget");
            ((Spinner)find((View)budget.getParent(), Spinner.class, null)).setSelection(2);
            View capture = find(root(), TextView.class, "Capture image");
            ((Spinner)find((View)capture.getParent(), Spinner.class, null)).setSelection(1);
        }); idle();
        scenario.onActivity(activity -> {
            assertNull(applied); assertEquals(100, source.mophunCpuBudget);
            assertTrue(source.mophunCaptureEnhanced);
            find(root(), TextView.class, "Try changes").performClick();
            assertEquals(200, applied.mophunCpuBudget); assertEquals(100, applied.emulationSpeed);
            assertTrue(applied.frameInterpolation); assertTrue(applied.fsrUpscaling);
            assertFalse(applied.mophunCaptureEnhanced);
            assertEquals(source.getNativeFpsLimit(), applied.getNativeFpsLimit());
        });
    }

    @Test public void imagePresetFineTuningAndBackKeepDraftWithoutApplying() {
        scenario.onActivity(a -> pages.enhancements()); idle();
        choose("Image preset", ImagePresets.ENHANCED);
        scenario.onActivity(a -> find(root(),TextView.class,"Fine tuning").performClick());
        scenario.onActivity(a -> {
            find(root(),TextView.class,"Smoothing").performClick();
            pages.enhancements();
            assertEquals(ImagePresets.CUSTOM,ImagePresets.selected(pages.draft(),true));
            assertFalse(source.fsrUpscaling); assertNull(applied);
        }); idle();
        choose("Image preset",ImagePresets.PIXEL_SHARP);
        scenario.onActivity(a -> {
            assertFalse(pages.draft().fsrUpscaling); assertFalse(pages.draft().screenFilter);
            find(root(),TextView.class,"Try changes").performClick();
            assertFalse(applied.fsrUpscaling); assertFalse(applied.screenFilter);
        });
    }

    @Test public void unsupportedRendererOffersSharpAndSmoothWithoutDiscardingShader() {
        for (boolean shader : new boolean[]{false,true}) {
            scenario.onActivity(a -> {
                pages.draft().graphicsMode=shader?1:0;
                pages.draft().shader=shader?new ShaderInfo("Custom","Test"):null;
                pages.draft().fsrUpscaling=true;
                pages.enhancements();
                assertEquals(3,((Spinner)find(root(),Spinner.class,null)).getCount());
                assertNull(find(root(),TextView.class,"Frame interpolation"));
            }); idle();
            choose("Image preset",ImagePresets.PIXEL_SHARP);
            scenario.onActivity(a -> {
                assertFalse(pages.draft().fsrUpscaling); assertFalse(pages.draft().screenFilter);
                assertEquals(shader?1:0,pages.draft().graphicsMode);
                assertEquals(shader,pages.draft().shader!=null);
            });
        }
    }

    @Test public void standaloneTactileFeedbackPersistsWithoutTryForEveryTouchLayout() {
        org.junit.Assume.assumeFalse(ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE);
        scenario.onActivity(activity -> {
            for (boolean javaGame : new boolean[]{true, false}) for (int layout = 0; layout < (javaGame ? 3 : 2); layout++) {
                source.touchLayout = layout; source.vkFeedback = false; applied = null;
                GameSettingsPages editor = new GameSettingsPages(menu, source, false, javaGame, new GameSettingsPages.Host() {
                    public void preview(ProfileModel draft) { applied = ProfilesManager.copy(draft); }
                    public void mapping(ProfileModel draft, Runnable back) { }
                    public void advanced() { }
                    public void back() { }
                });
                editor.controls();
                find(root(), TextView.class, "Tactile feedback").performClick();
                assertTrue(source.vkFeedback);
                assertTrue(ProfilesManager.loadConfig(source.dir).vkFeedback);
                assertNull(applied);
                assertTrue(editor.draft().vkFeedback);
                assertTrue(find(root(), TextView.class, "Try in game").performClick());
                assertTrue(applied.vkFeedback); assertEquals(layout, applied.touchLayout.intValue());
            }
        });
    }

    @Test public void screenAutoFallbackIsReversibleAndRequiresTry() {
        scenario.onActivity(activity -> {
            pages.screenPresets(() -> backs++);
            String title = activity.getString(ru.playsoftware.j2meloader.R.string.game_phone_resolution);
            find(root(), TextView.class, title + " · " + JavaScreen.size(176, 220)).performClick();
        }); idle();
        scenario.onActivity(activity -> {
            java.util.List<View> windows = android.view.inspector.WindowInspector.getGlobalWindowViews();
            ((Spinner)find(windows.get(windows.size()-1), Spinner.class, null)).setSelection(0);
        }); idle();
        scenario.onActivity(activity -> {
            java.util.List<View> windows = android.view.inspector.WindowInspector.getGlobalWindowViews();
            windows.get(windows.size()-1).findViewById(android.R.id.button1).performClick();
        }); idle();
        scenario.onActivity(activity -> {
            assertEquals(176, source.screenWidth); assertNull(applied);
            assertEquals(240, pages.draft().screenWidth); assertEquals(320, pages.draft().screenHeight);
            assertTrue(find(root(), TextView.class, "Try changes").performClick());
            assertEquals(240, applied.screenWidth);
            assertEquals(source.systemProperties, applied.systemProperties);
        });
    }

    @Test public void frameRateRetainsCustomValuesAndRequiresTry() {
        scenario.onActivity(activity -> {
            pages.draft().fpsLimit = 37;
            pages.frameRate(() -> backs++);
        }); idle();
        scenario.onActivity(activity -> {
            Spinner selector = (Spinner) find(root(), Spinner.class, null);
            assertEquals("37 FPS", selector.getSelectedItem().toString());
        });
        choose(2); // 20 FPS; unchanged until Try.
        scenario.onActivity(activity -> {
            assertEquals(0, source.fpsLimit); assertNull(applied);
            assertTrue(find(root(), TextView.class, "Try changes").performClick());
            assertEquals(20, applied.fpsLimit);
        });
    }

    @Test public void speedIsSeparateFromFpsAndRequiresTry() {
        scenario.onActivity(activity -> { pages.draft().fpsLimit = 30; pages.speed(() -> backs++); }); idle();
        choose(0);
        scenario.onActivity(activity -> {
            assertEquals(100, source.getEmulationSpeed()); assertNull(applied);
            find(root(), TextView.class, "Try changes").performClick();
            assertEquals(50, applied.getEmulationSpeed()); assertEquals(30, applied.fpsLimit);
            assertEquals(100, new com.google.gson.Gson().fromJson("{}", ProfileModel.class).getEmulationSpeed());
        });
    }

    @Test public void phoneCurrentSelectionRestoresCustomPropertiesWithoutRestarting() {
        scenario.onActivity(activity -> pages.phonePresets(() -> backs++, draft -> applied = draft)); idle();
        choose(3); // Nokia, after Current / Auto / Generic.
        scenario.onActivity(activity -> assertTrue(pages.draft().systemProperties.contains("Nokia6233")));
        choose(0);
        scenario.onActivity(activity -> {
            assertEquals(source.systemProperties, pages.draft().systemProperties); assertNull(applied);
        });
    }

    @Test public void nativeFrameRateKeepsLegacyDefaultAndDoesNotChangeJavaLimit() {
        scenario.onActivity(activity -> {
            source.fpsLimit = 37;
            pages = new GameSettingsPages(menu, source, true, false, new GameSettingsPages.Host() {
                public void preview(ProfileModel draft) { applied = ProfilesManager.copy(draft); }
                public void mapping(ProfileModel draft, Runnable back) { }
                public void advanced() { }
                public void back() { }
            });
            pages.display();
        }); idle();
        scenario.onActivity(activity -> {
            View label = find(root(), TextView.class, "Frame rate limit");
            Spinner fps = (Spinner) find((View) label.getParent(), Spinner.class, null);
            assertEquals("60 FPS", fps.getSelectedItem().toString());
        });
        choose("Frame rate limit", 0);
        scenario.onActivity(activity -> {
            assertEquals(60, source.getNativeFpsLimit()); assertNull(applied);
            find(root(), TextView.class, "Try changes").performClick();
            assertEquals(0, applied.getNativeFpsLimit()); assertEquals(37, applied.fpsLimit);
            ProfilesManager.beginPreview(source); ProfilesManager.copyInto(applied, source);
            assertEquals(0, source.getNativeFpsLimit());
            ProfilesManager.undoPreview(source);
            assertEquals(60, source.getNativeFpsLimit()); assertEquals(37, source.fpsLimit);
            source.nativeFpsLimit = -20; assertEquals(0, source.getNativeFpsLimit());
            source.nativeFpsLimit = 1000; assertEquals(240, source.getNativeFpsLimit());
        });
    }

    @Test public void phonePresetOnlyReachesHostAfterExplicitRestartAction() {
        scenario.onActivity(activity -> pages.phonePresets(() -> backs++, draft -> applied = ProfilesManager.copy(draft))); idle();
        int sony = java.util.Arrays.asList(GamePresets.phoneNames()).indexOf("Sony Ericsson JP-8");
        assertTrue(sony >= 0);
        choose(sony + 2); // Current and automatic precede the named profiles.
        scenario.onActivity(activity -> {
            assertNull(applied); assertTrue(source.systemProperties.contains("My custom phone"));
            assertTrue(find(root(), TextView.class, "Restart & try").performClick());
            assertTrue(applied.systemProperties.contains("SonyEricssonK800i"));
            assertEquals(176, applied.screenWidth); assertEquals(220, applied.screenHeight);
        });
    }

    private static View find(View view, Class<?> type, String text) {
        if (type.isInstance(view) && (text == null || text.contentEquals(((TextView) view).getText()))) return view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            View child = find(((ViewGroup) view).getChildAt(i), type, text); if (child != null) return child;
        }
        return null;
    }
}
