package ru.playsoftware.j2meloader.input;

import ru.playsoftware.j2meloader.ui.AppPalette;
import android.graphics.RectF;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.content.Context;
import android.content.res.Configuration;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.Arrays;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.R;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TouchDeckTest {
    @Test public void overlayKeepsFullGameAreaAndIndependentPlacementInBothOrientations() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int[] size : new int[][]{{360,640},{640,360},{480,320},{540,620}}) {
                ProfileModel p = new ProfileModel(); p.touchLayout = TouchDeck.PHONE;
                ArrayList<String> events = new ArrayList<>(); TouchDeck deck = create(p,events);
                deck.layout(size[0],size[1]); String separate = deck.placementId(0);
                deck.placement(0).x = .25f;
                p.touchKeypadOverlay = true; deck.layout(size[0],size[1]);
                assertEquals(new RectF(0,0,size[0],size[1]),deck.gameArea(size[0],size[1]));
                assertNotEquals(separate,deck.placementId(0));
                deck.moveGroup(0,0,-40);
                for (TouchDeck.Key key : deck.getKeys()) {
                    assertTrue(key.bounds.left >= 0 && key.bounds.top >= 0);
                    assertTrue(key.bounds.right <= size[0]+.01f && key.bounds.bottom <= size[1]+.01f);
                }
                TouchDeck.Key five = key(deck,"5"), left = key(deck,"\u2190");
                assertTrue(deck.down(1,five.bounds.centerX(),five.bounds.centerY()));
                assertTrue(deck.down(2,left.bounds.centerX(),left.bounds.centerY()));
                deck.cancel(); assertTrue(events.contains("+53")); assertTrue(events.contains("-53"));
                assertTrue(events.contains("+-3")); assertTrue(events.contains("--3"));
                Bitmap b = Bitmap.createBitmap(size[0],size[1],Bitmap.Config.ARGB_8888);
                deck.draw(new Canvas(b)); assertEquals(0,b.getPixel(size[0]/2,20)); b.recycle();
                p.touchKeypadOverlay = false; deck.layout(size[0],size[1]);
                assertEquals(separate,deck.placementId(0)); assertEquals(.25f,deck.placement(0).x,0);
            }
        });
    }
    @Test public void overlaySettingRoundTripsWithoutChangingGamepadOrLegacyDefaults() {
        Gson gson = new Gson(); assertFalse(gson.fromJson("{}",ProfileModel.class).touchKeypadOverlay);
        ProfileModel p = new ProfileModel(); p.touchKeypadOverlay = true;
        assertTrue(gson.fromJson(gson.toJson(p),ProfileModel.class).touchKeypadOverlay);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            p.touchLayout = TouchDeck.GAMEPAD; TouchDeck deck = create(p,new ArrayList<>());
            deck.layout(360,640); assertTrue(deck.gameArea(360,640).bottom < 640);
        });
    }
    @Test public void shortcutsSharePaletteWithoutChangingHostOrActions() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context original = InstrumentationRegistry.getInstrumentation().getTargetContext();
            Configuration config = new Configuration(original.getResources().getConfiguration());
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
            Context light = original.createConfigurationContext(config);
            android.widget.FrameLayout root = new android.widget.FrameLayout(light);
            int[] clicks = {0};
            for (int id : new int[]{R.id.game_display_button, R.id.game_screenshot_button, R.id.game_menu_button}) {
                android.widget.ImageButton button = new android.widget.ImageButton(light);
                button.setId(id); button.setOnClickListener(view -> clicks[0]++);
                root.addView(button);
            }
            ProfileModel profile = new ProfileModel();
            for (int theme : new int[]{TouchDeck.THEME_DARK, TouchDeck.THEME_LIGHT, TouchDeck.THEME_APP}) {
                profile.touchTheme = theme;
                TouchAppearance.shortcuts(root, profile);
                if (ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE) continue;
                Context palette = TouchAppearance.palette(light, profile);
                for (int i = 0; i < root.getChildCount(); i++) {
                    android.widget.ImageButton button = (android.widget.ImageButton) root.getChildAt(i);
                    assertEquals(AppPalette.color(palette, R.color.text_primary),
                            androidx.core.widget.ImageViewCompat.getImageTintList(button).getDefaultColor());
                    for (boolean pressed : new boolean[]{false, true}) {
                        button.setPressed(pressed);
                        android.graphics.drawable.Drawable background = button.getBackground();
                        background.setBounds(0, 0, 96, 96);
                        Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                        background.draw(new Canvas(bitmap));
                        assertEquals(AppPalette.color(palette, pressed ? R.color.touch_surface : R.color.touch_button), bitmap.getPixel(48, 48));
                        bitmap.recycle();
                    }
                    button.performClick();
                }
            }
            assertEquals(ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE ? 0 : 9, clicks[0]);
            assertEquals(Configuration.UI_MODE_NIGHT_NO, light.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
        });
    }
    private TouchDeck create(ProfileModel p, ArrayList<String> events) {
        return new TouchDeck(p,1,new TouchDeck.Sink() {
            public void press(int code) { events.add("+"+code); }
            public void release(int code) { events.add("-"+code); }
            public void repeat(int code) { events.add("r"+code); }
            public void feedback() { }
            public void invalidate() { }
        });
    }
    @Test public void hiddenLegacyKeysLeaveTheWholeGestureWithTheGame() {
        android.app.Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        ArrayList<String> events = new ArrayList<>();
        TouchDeck[] active = new TouchDeck[1];
        android.graphics.Point key = new android.graphics.Point(-1, -1);
        runner.runOnMainSync(() -> {
            ProfileModel profile = new ProfileModel();
            LegacyKeypadEditor.select(profile);
            profile.legacyKeypad.hideDelay = 50;
            TouchDeck deck = active[0] = create(profile, events);
            deck.attachKeypadHost(new android.view.View(runner.getTargetContext()), () -> {});
            deck.layout(640, 360);
            for (int y = 4; key.x < 0 && y < 360; y += 8) {
                for (int x = 4; x < 640; x += 8) {
                    if (deck.containsKey(x, y)) { key.set(x, y); break; }
                }
            }
            assertTrue("Expected a visible legacy key", key.x >= 0);
            deck.up(0);
        });
        android.os.SystemClock.sleep(120);
        runner.runOnMainSync(() -> {
            TouchDeck deck = active[0];
            try {
                assertFalse(deck.containsKey(key.x, key.y));
                assertFalse(deck.down(1, key.x, key.y));
                assertTrue("Tap reveals the keypad", deck.containsKey(key.x, key.y));
                assertFalse(deck.move(1, key.x, key.y));
                assertFalse(deck.up(1));
                assertTrue(events.isEmpty());
                assertTrue(deck.down(2, key.x, key.y));
                assertTrue(deck.up(2));
            } finally { deck.cancel(); }
        });
    }

    @Test public void splitKeypadKeepsAllKeysAndIndependentTouchHolds() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel profile = new ProfileModel();
            profile.touchLayout = TouchDeck.SPLIT;
            ArrayList<String> events = new ArrayList<>();
            TouchDeck deck = create(profile, events);
            for (int[] dimensions : new int[][]{{360, 800}, {620, 540}, {800, 360}}) {
                int w = dimensions[0], h = dimensions[1];
                deck.layout(w, h);
                RectF game = deck.gameArea(w, h);
                assertEquals(23, deck.getKeys().size());
                for (TouchDeck.Key key : deck.getKeys()) {
                    assertTrue(new RectF(0, 0, w, h).contains(key.bounds));
                    assertFalse(RectF.intersects(game, key.bounds));
                }
                TouchDeck.Key left = key(deck, "1"), soft = key(deck, "L"), right = key(deck, "R");
                assertEquals(left.bounds.top, soft.bounds.top, .01f);
                assertTrue(left.bounds.right <= soft.bounds.left);
                assertFalse(deck.containsKey((soft.bounds.right + right.bounds.left) / 2, soft.bounds.centerY()));
                for (char digit : "123456789*0#".toCharArray())
                    assertArrayEquals(new int[]{digit}, key(deck, String.valueOf(digit)).codes);
                TouchDeck.Key diagonal = key(deck, "↗"), fire = key(deck, "F");
                events.clear();
                deck.down(0, diagonal.bounds.centerX(), diagonal.bounds.centerY());
                deck.down(1, fire.bounds.centerX(), fire.bounds.centerY());
                deck.up(0);
                assertTrue(events.contains("+-1") && events.contains("+-4") && events.contains("+-5"));
                assertFalse(events.contains("--5"));
                deck.up(1);
                assertEquals("--5", events.get(events.size() - 1));
                profile.splitDpadLeft = true;
                deck.layout(w, h);
                assertTrue(key(deck, "R").bounds.right <= key(deck, "1").bounds.left);
                assertTrue(key(deck, "1").bounds.right <= key(deck, "2").bounds.left + .01f);
                assertArrayEquals(new int[]{-1, -4}, key(deck, "↗").codes);
                assertEquals(game, deck.gameArea(w, h));
                profile.splitDpadLeft = false;
            }
            profile.touchKeypadOverlay = true;
            deck.attachCompactBar();
            profile.compactGameBar = true;
            deck.setCompactKeypad(true);
            assertEquals(23, deck.getKeys().size());
            assertEquals(new RectF(0, 0, 800, 360), deck.gameArea(800, 360));
            deck.setCompactKeypad(false);
            assertTrue(deck.getKeys().stream().noneMatch(k -> k.label.equals("F")));
        });
    }
    @Test public void layoutsReserveGameAreaAndDoNotOverlap() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int style=0;style<2;style++) for (int size=0;size<3;size++) {
                ProfileModel p = new ProfileModel(); p.touchLayout=style; p.touchSize=size;
                TouchDeck deck=create(p,new ArrayList<>());
                for (int[] dimensions : new int[][]{{360,640},{640,360},{620,540},{320,568},{800,360},{412,915}}) {
                    int w=dimensions[0], h=dimensions[1];
                    deck.layout(w,h);
                    RectF area=deck.gameArea(w,h);
                    assertEquals("No reserved shortcut row", 8, area.top, .01f);
                    assertTrue(area.width()>0 && area.height()>0);
                    ArrayList<TouchDeck.Key> keys=deck.getKeys();
                    for (int i=0;i<keys.size();i++) {
                        RectF key=keys.get(i).bounds;
                        assertTrue(keys.get(i).label,key.left>=0 && key.top>=0 && key.right<=w+.01f && key.bottom<=h+.01f);
                        assertTrue("Touch target",key.width()>=47.9f && key.height()>=47.9f);
                        assertFalse("Game overlap",RectF.intersects(area,key));
                        for (int j=i+1;j<keys.size();j++) {
                            RectF inset = new RectF(key); inset.inset(.1f,.1f);
                            assertFalse("Overlapping keys",RectF.intersects(inset,keys.get(j).bounds));
                        }
                    }
                }
                deck.cancel();
            }
        });
    }
    @Test public void multiTouchAndSlidingKeepSharedKeysPressed() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel p=new ProfileModel(); p.touchLayout=1;
            ArrayList<String> events=new ArrayList<>();
            TouchDeck deck=create(p,events); deck.layout(800,360);
            TouchDeck.Key up=key(deck,"\u2191"), diagonal=key(deck,"\u2196");
            deck.down(0,up.bounds.centerX(),up.bounds.centerY());
            deck.down(1,up.bounds.centerX(),up.bounds.centerY());
            deck.up(0); assertEquals(Arrays.asList("+-1"),events);
            deck.move(1,diagonal.bounds.centerX(),diagonal.bounds.centerY());
            assertEquals(Arrays.asList("+-1","+-3"),events);
            deck.cancel();
            assertTrue(events.contains("--1")); assertTrue(events.contains("--3"));
            assertFalse(deck.up(1));
            events.clear();
            assertFalse(deck.down(31,400,100));
            assertFalse(deck.move(31,up.bounds.centerX(),up.bounds.centerY()));
            assertTrue(events.isEmpty());
        });
    }
    @Test public void rotateReleasesInputsAndSettingsRoundTrip() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel p=new ProfileModel(); p.touchLayout=0;
            p.touchPortraitReach=1; p.touchLandscapeReach=0;
            ArrayList<String> events=new ArrayList<>();
            TouchDeck deck=create(p,events); deck.layout(360,640);
            TouchDeck.Key five=key(deck,"5");
            deck.down(0,five.bounds.centerX(),five.bounds.centerY());
            deck.layout(640,360);
            assertEquals(Arrays.asList("+53","-53"),events);
            ProfileModel copy=new Gson().fromJson(new Gson().toJson(p),ProfileModel.class);
            assertEquals(0,copy.touchLayout.intValue());
            assertEquals(1,copy.touchPortraitReach,0);
            assertEquals(0,copy.touchLandscapeReach,0);
            assertEquals(100,copy.touchOpacity);
        });
    }
    private TouchDeck.Key key(TouchDeck deck,String label) {
        for (TouchDeck.Key key:deck.getKeys()) if (label.equals(key.label)) return key;
        throw new AssertionError(label);
    }

    @Test public void portraitGamepadCanHoldDirectionAndActionAndSwitchToNumbers() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel p=new ProfileModel(); p.touchLayout=1;
            ArrayList<String> events=new ArrayList<>();
            TouchDeck deck=create(p,events); deck.layout(360,640);
            TouchDeck.Key left=key(deck,"\u2190"), action=key(deck,"5");
            assertTrue(deck.down(0,left.bounds.centerX(),left.bounds.centerY()));
            assertTrue(deck.down(1,action.bounds.centerX(),action.bounds.centerY()));
            assertEquals(Arrays.asList("+-3","+53"),events);
            TouchDeck.Key numbers=key(deck,"123");
            deck.down(2,numbers.bounds.centerX(),numbers.bounds.centerY());
            assertTrue(events.contains("--3")); assertTrue(events.contains("-53"));
            for(String label:new String[]{"1","2","3","4","5","6","7","8","9","*","0","#"})
                assertNotNull(key(deck,label));
            deck.cancel();
        });
    }

    @Test public void buttonThemeCanOverrideAppAndChangeLiveWithoutChangingInputs() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int night : new int[]{Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES}) {
                Context context = themed(night);
                for (int style : new int[]{TouchDeck.PHONE, TouchDeck.GAMEPAD}) {
                    ProfileModel profile = new ProfileModel(); profile.touchLayout = style;
                    ArrayList<String> events = new ArrayList<>();
                    TouchDeck deck = create(profile, events); deck.setTheme(context); deck.layout(360, 640);
                    TouchDeck.Key five = key(deck, "5");
                    RectF original = new RectF(five.bounds);
                    deck.down(0, five.bounds.centerX(), five.bounds.centerY());
                    for (int theme : new int[]{TouchDeck.THEME_DARK, TouchDeck.THEME_LIGHT, TouchDeck.THEME_APP, 99}) {
                        profile.touchTheme = theme;
                        Bitmap bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888);
                        try {
                            deck.draw(new Canvas(bitmap));
                            assertEquals(AppPalette.color(TouchAppearance.palette(context, profile), R.color.touch_surface), bitmap.getPixel(0, 639));
                            assertEquals("App palette must not change", context.getColor(R.color.touch_surface),
                                    themed(night).getColor(R.color.touch_surface));
                            assertEquals(original, key(deck, "5").bounds);
                            assertEquals(Arrays.asList("+53"), events);
                        } finally { bitmap.recycle(); }
                    }
                    deck.up(0); assertEquals(Arrays.asList("+53", "-53"), events);
                    deck.cancel();
                }
            }
        });
    }

    @Test public void oldProfilesFollowAppAndNewThemeSurvivesSerialization() {
        Gson gson = new Gson();
        assertEquals(TouchDeck.THEME_APP, gson.fromJson("{}", ProfileModel.class).touchTheme);
        ProfileModel profile = new ProfileModel(); profile.touchTheme = TouchDeck.THEME_DARK;
        assertEquals(TouchDeck.THEME_DARK, gson.fromJson(gson.toJson(profile), ProfileModel.class).touchTheme);
    }

    @Test public void themeAndPressedKeyRenderingHasContrastInBothOrientations() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int[] dimensions : new int[][]{{320, 568}, {360, 640}, {640, 360}}) {
                for (int style : new int[]{TouchDeck.PHONE, TouchDeck.GAMEPAD}) {
                    for (int theme : new int[]{TouchDeck.THEME_DARK, TouchDeck.THEME_LIGHT}) {
                        ProfileModel profile = new ProfileModel(); profile.touchLayout = style; profile.touchTheme = theme;
                        TouchDeck deck = create(profile, new ArrayList<>()); deck.setTheme(themed(Configuration.UI_MODE_NIGHT_NO));
                        deck.layout(dimensions[0], dimensions[1]);
                        TouchDeck.Key five = key(deck, "5");
                        Bitmap up = Bitmap.createBitmap(dimensions[0], dimensions[1], Bitmap.Config.ARGB_8888);
                        Bitmap down = Bitmap.createBitmap(dimensions[0], dimensions[1], Bitmap.Config.ARGB_8888);
                        try {
                            deck.draw(new Canvas(up));
                            deck.down(0, five.bounds.centerX(), five.bounds.centerY()); deck.draw(new Canvas(down));
                            int differences = 0, foreground = 0;
                            int expectedText = AppPalette.color(TouchAppearance.palette(themed(Configuration.UI_MODE_NIGHT_NO), profile), R.color.text_primary);
                            for (int y = (int) five.bounds.top; y < five.bounds.bottom; y++) {
                                for (int x = (int) five.bounds.left; x < five.bounds.right; x++) {
                                    if (up.getPixel(x, y) != down.getPixel(x, y)) differences++;
                                    if (up.getPixel(x, y) == expectedText) foreground++;
                                }
                            }
                            assertTrue("Pressed face must visibly change", differences > 200);
                            assertTrue("Digit must retain the palette foreground", foreground > 10);
                        } finally { deck.cancel(); up.recycle(); down.recycle(); }
                    }
                }
            }
        });
    }

    @Test public void minimalOnlyPaintsLegendsAndKeepsHitTargetsAndSimultaneousActions() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int style : new int[]{TouchDeck.PHONE, TouchDeck.SPLIT, TouchDeck.GAMEPAD}) {
                for (int theme : new int[]{TouchDeck.THEME_LIGHT, TouchDeck.THEME_DARK}) {
                    ProfileModel p = new ProfileModel(); p.touchLayout = style; p.touchTheme = theme;
                    ArrayList<String> events = new ArrayList<>();
                    TouchDeck deck = create(p, events);
                    Context context = themed(Configuration.UI_MODE_NIGHT_NO);
                    deck.setTheme(context); deck.layout(360, 640);
                    TouchDeck.Key five = key(deck, "5");
                    RectF bounds = new RectF(five.bounds), stage = deck.gameArea(360, 640);
                    Bitmap frame = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888);
                    Canvas canvas = new Canvas(frame);
                    try {
                        p.minimalTouchStyle = true;
                        deck.draw(canvas);
                        assertEquals(bounds, key(deck, "5").bounds);
                        assertEquals(stage, deck.gameArea(360, 640));
                        int surface = AppPalette.color(TouchAppearance.palette(context, p), R.color.touch_surface);
                        int ink = AppPalette.color(TouchAppearance.palette(context, p), R.color.text_primary);
                        int letters = 0;
                        for (int x = (int)Math.ceil(bounds.left); x < (int)bounds.right; x++) {
                            for (int y = (int)Math.ceil(bounds.top); y < (int)bounds.bottom; y++) {
                                int pixel = frame.getPixel(x, y);
                                // Idle corners and edges must be the common surface, including on Gamepad.
                                if (Math.abs(x - bounds.centerX()) > bounds.width() * .36f
                                        || Math.abs(y - bounds.centerY()) > bounds.height() * .4f)
                                    assertEquals(surface, pixel);
                                if (pixel == ink) letters++;
                            }
                        }
                        assertTrue("Visible key legend", letters > 3);
                        assertTrue(deck.down(0, bounds.left + 4, bounds.top + 4));
                        deck.draw(canvas);
                        assertNotEquals(surface, frame.getPixel((int)bounds.centerX(), (int)bounds.top + 5));
                        TouchDeck.Key other = key(deck, "L");
                        assertTrue(deck.down(1, other.bounds.centerX(), other.bounds.centerY()));
                        deck.up(0); deck.up(1);
                        assertEquals(Arrays.asList("+53", "+-6", "-53", "--6"), events);
                    } finally { deck.cancel(); frame.recycle(); }
                }
            }
        });
    }

    @Test public void minimalPreservesNativeCrankAndAdditionalButtonInLandscape() throws Exception {
        ProfileModel p = new ProfileModel();
        p.platformControls = PlatformControls.forEngine("playdate");
        p.minimalTouchStyle = true;
        ExtraTouchButton extra = new ExtraTouchButton();
        extra.label = "Jump"; extra.code = -5;
        p.extraTouchButtons = new ArrayList<>(); p.extraTouchButtons.add(extra);
        TouchDeck deck = create(p, new ArrayList<>());
        deck.setTheme(themed(Configuration.UI_MODE_NIGHT_YES)); deck.layout(640, 360);
        Bitmap frame = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888);
        try {
            TouchDeck.Key crank = key(deck, "Crank"), jump = key(deck, "Jump");
            deck.draw(new Canvas(frame));
            assertTrue(deck.down(0, crank.bounds.centerX(), crank.bounds.centerY()));
            assertTrue(deck.isDialPointer(0));
            assertTrue(deck.down(1, jump.bounds.centerX(), jump.bounds.centerY()));
            java.io.File image = new java.io.File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(),
                    "minimal-playdate.png");
            try (java.io.OutputStream out = new java.io.FileOutputStream(image)) {
                assertTrue(frame.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally { deck.cancel(); frame.recycle(); }
    }

    private Context themed(int night) {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        return context.createConfigurationContext(config);
    }
}
