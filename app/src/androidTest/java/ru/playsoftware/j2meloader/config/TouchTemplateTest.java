// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.*;
import android.widget.Spinner;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.ui.InterfaceLayout;
import static org.junit.Assert.*;

public class TouchTemplateTest {
    private static ProfileModel pad() {
        ProfileModel p = new ProfileModel();
        p.touchLayout = TouchDeck.GAMEPAD;
        p.touchLeftStick = true;
        p.touchOpacity = 88;
        p.buttonGeometry = new HashMap<>();
        for (String prefix : new String[]{"wide:1:", "tall:1:"}) {
            ButtonGeometry b = new ButtonGeometry();
            b.width = b.height = 1.25f;
            b.x = -.04f;
            p.buttonGeometry.put(prefix + "action_right",b);
        }
        ExtraTouchButton b=new ExtraTouchButton();
        b.label="Jump"; b.code='7';
        b.portrait.y=.15f;
        p.extraTouchButtons=new ArrayList<>(Collections.singletonList(b));
        return p;
    }
    private static TouchTemplate roundTrip(TouchTemplate t) throws IOException {
        return TouchLayoutFile.decode(new ByteArrayInputStream(TouchLayoutFile.encode(t)));
    }

    @Test public void isolatedCopyAndProfiles() throws Exception {
        ProfileModel p=pad();
        p.vkFeedback=true;
        SharedProfiles.Catalog c=new SharedProfiles.Catalog();
        SharedProfiles.Entry e=SharedProfiles.create(c,"Source",SharedProfiles.values(p));
        ProfileModel game=SharedProfiles.editor(c,e.id);
        SharedProfiles.assign(game,e.id,c);
        SharedProfiles.clear(game,null,c);
        game.touchOpacity=59;
        TouchTemplate received=roundTrip(new TouchTemplate("Arcade",game));
        assertEquals(59,received.source.touchOpacity);
        ProfileModel target=new ProfileModel();
        target.touchOpacity=71; target.vkFeedback=false;
        ProfileModel draft=received.draft(target);
        draft.extraTouchButtons.get(0).label="Run";
        assertEquals(71,target.touchOpacity);
        TouchTemplate.apply(draft,target);
        assertEquals(59,target.touchOpacity);
        assertFalse(target.vkFeedback);
        assertEquals("Jump",received.source.extraTouchButtons.get(0).label);
        assertEquals("Jump",SharedProfiles.editor(c,e.id).extraTouchButtons.get(0).label);
        assertEquals(88,SharedProfiles.editor(c,e.id).touchOpacity);
        assertEquals("Run",roundTrip(new TouchTemplate("Copy",target)).source.extraTouchButtons.get(0).label);
        String file=new String(TouchLayoutFile.encode(received),StandardCharsets.UTF_8);
        assertFalse(file.contains("VirtualKeyboardFeedback"));
        assertFalse(file.contains(e.id));
        for(String bad:new String[]{file.substring(0,file.length()-3),file.replace("\"version\":2","\"version\":7"),
                file.replace("\"version\":2","\"version\":2,\"version\":2"),file.replace("\"touchOpacity\":59","\"touchOpacity\":999"),
                file.replace("\"width\":1.25","\"width\":1e500"),file.replace("action_right","invented"),
                file.replace("\"touchOpacity\"","\"screenScaleRatio\""),file+"{}",new String(new char[140000])}) {
            try {TouchLayoutFile.decode(new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8)));fail("Accepted invalid file");}
            catch(IOException expected) {}
        }
    }

    @Test public void foreignKeysAreNeverReinterpreted() throws Exception {
        ProfileModel p=pad();
        p.platformControls=PlatformControls.forEngine("gp32");
        p.touchGamepadMappings=new HashMap<>();
        p.touchGamepadMappings.put("action_top",(int)'7');
        p.touchGamepadMappings.put("action_left",(int)'*');
        p.touchGamepadMappings.put("action_right",(int)'#');
        TouchTemplate src=roundTrip(new TouchTemplate("GP32",p));
        for(String engine:SharedProfileDialog.ENGINES) {
            ProfileModel target=new ProfileModel();
            target.platformControls=PlatformControls.forEngine(engine);
            ProfileModel copy=src.draft(target);
            if (!src.compatible(target)) {
                assertEquals(ControllerInput.UNBOUND,copy.extraTouchButtons.get(0).code);
                for (String key : new String[]{"action_top","action_left","action_right","literal:55"})
                    assertEquals(0 + ControllerInput.UNBOUND,(int)copy.touchGamepadMappings.get(key));
            }
            roundTrip(new TouchTemplate("New",copy));
        }
        assertEquals('7',src.source.extraTouchButtons.get(0).code);
    }

    private static TouchDeck.Key key(TouchDeck d,String id) {
        for(TouchDeck.Key key:d.getKeys()) if(key.id.startsWith(id)) return key;
        throw new AssertionError(id);
    }
    private static TouchDeck deck(ProfileModel p,List<Integer> events,float w,float h) {
        TouchDeck d=new TouchDeck(p,1,new TouchDeck.Sink(){
            public void press(int code){events.add(code);}
            public void release(int code){events.remove(Integer.valueOf(code));}
            public void repeat(int code){}
            public void invalidate(){}
            public void feedback(){}
        });
        d.layout(w,h);
        return d;
    }
    @Test public void automaticPadActionsReachBothBoardsAtDifferentAspectRatios() throws Exception {
        TouchTemplate source = roundTrip(new TouchTemplate("ActionProfile",pad()));
        for (String engine : new String[]{"espboy","thumby_color"}) {
            ProfileModel target = new ProfileModel();
            target.touchLayout = TouchDeck.PHONE;
            target.platformControls = PlatformControls.forEngine(engine);
            SharedProfiles.CONTROLS.applyValues(target,source.defaultsFor(target));
            for (int[] size : new int[][]{{360,780},{480,480},{800,400}}) {
                List<Integer> events = new ArrayList<>();
                TouchDeck d = deck(target,events,size[0],size[1]);
                TouchDeck.Key a = key(d,"action_bottom");
                assertArrayEquals(new int[]{-5},a.codes);
                assertArrayEquals(new int[]{-7},key(d,"action_right").codes);
                assertTrue(d.down(0,a.bounds.centerX(),a.bounds.centerY()));
                assertEquals(Collections.singletonList(-5),events);
                d.up(0);
                assertTrue(events.isEmpty());
            }
        }
    }

    @Test public void multiTouchAndSwitch() throws Exception {
        ProfileModel p=roundTrip(new TouchTemplate("Controls",pad())).source;
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(int[] dims:new int[][]{{360,800},{800,360},{460,460},{800,1024}}) {
                List<Integer> events=new ArrayList<>();
                TouchDeck d=deck(p,events,dims[0],dims[1]);
                RectF stick=key(d,"stick:left").bounds;
                d.down(0,stick.centerX(),stick.top+3);
                RectF five=key(d,"action_right").bounds;
                d.down(1,five.centerX(),five.centerY());
                RectF extra=key(d,"extra:").bounds;
                d.down(2,extra.centerX(),extra.centerY());
                assertTrue(events.toString(),events.containsAll(Arrays.asList(-1,53,55)));
                d.up(1); assertFalse(events.contains(53)); d.cancel(); assertTrue(events.isEmpty());
                for(int i=0;i<2;i++){
                    RectF toggle=key(d,"literal:10000").bounds;
                    d.down(0,toggle.centerX(),toggle.centerY());d.up(0);
                    assertNotNull(key(d,i==0 ? "literal:53":"action_right"));
                }
            }
        });
    }

    @Test public void missingOrientationAndNativeControls() throws Exception {
        ProfileModel from=pad(), to=pad();
        from.buttonGeometry.remove("wide:1:action_right");
        to.buttonGeometry.get("wide:1:action_right").height=2;
        ProfileModel merged=roundTrip(new TouchTemplate("Tall",from)).draft(to);
        assertEquals(2f,merged.buttonGeometry.get("wide:1:action_right").height,0);
        ProfileModel gp=new ProfileModel();
        gp.platformControls=PlatformControls.forEngine("gp32");
        gp.buttonGeometry=new HashMap<>();
        String prefix=gp.platformControls.slotPrefix();
        for (int code:new int[]{-5,'7','*','#'}) {
            ButtonGeometry b=new ButtonGeometry();
            b.width=1.5f;
            gp.buttonGeometry.put("tall:0:"+prefix+prefix+code,b);
        }
        TouchTemplate src=roundTrip(new TouchTemplate("GP32",gp));
        for (String engine:new String[]{"playdate","zeebo"}) {
            ProfileModel target=new ProfileModel();
            target.platformControls=PlatformControls.forEngine(engine);
            String id=target.platformControls.slotPrefix();
            target.buttonGeometry=new HashMap<>();
            target.buttonGeometry.put("wide:0:"+id+id+(int)'7',new ButtonGeometry());
            ProfileModel out=roundTrip(new TouchTemplate("Native",src.draft(target))).source;
            assertTrue(out.buttonGeometry.containsKey("wide:0:"+id+id+(int)'7'));
            for (int code:new int[]{'7','*','#'}) assertFalse(out.buttonGeometry.containsKey("tall:0:"+id+id+code));
            assertEquals(engine.equals("playdate"),out.buttonGeometry.containsKey("tall:0:"+id+id+"-5"));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                TouchDeck d=deck(out,new ArrayList<>(),400,860);
                assertArrayEquals(new int[]{'7'},key(d,id+(int)'7').codes);
                if (engine.equals("playdate")) {
                    RectF dial=key(d,"dial").bounds;
                    float[] angle={0};
                    d.setDial(new TouchDeck.Dial(){
                        public float angle(){return angle[0];}
                        public void turn(float degrees){angle[0]+=degrees;}
                    });
                    assertTrue(d.down(0,dial.right-3,dial.centerY()));
                    assertTrue(d.isDialPointer(0));
                    d.move(0,dial.centerX(),dial.bottom-3);
                    d.up(0);
                    assertEquals(90,angle[0],.01);
                    assertFalse(d.isDialPointer(0));
                } else for (int code:new int[]{'*','#'})
                    assertArrayEquals(new int[]{code},key(d,id+code).codes);
            });
        }
    }

    @Test public void legacyAndSplit() throws Exception {
        ProfileModel original=new ProfileModel();
        LegacyKeypadEditor.select(original);
        TouchTemplate t=roundTrip(new TouchTemplate("Legacy",original));
        ProfileModel dest=new ProfileModel();
        assertTrue(t.draft(dest).usesSharedKeypad());
        dest.platformControls=PlatformControls.forEngine("gp32");
        assertFalse(t.supports(dest));
        for(int style:new int[]{TouchDeck.SPLIT, TouchDeck.PHONE}) {
            ProfileModel p=new ProfileModel();
            p.touchLayout=style;
            p.splitDpadLeft=false;
            p.touchGamepadMappings=new HashMap<>();
            p.touchGamepadMappings.put("literal:53",ControllerInput.UNBOUND);
            ProfileModel copy=roundTrip(new TouchTemplate("Split",p)).draft(new ProfileModel());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for (int width:new int[]{558,562}) {
                    TouchDeck d=deck(copy,new ArrayList<>(),width,400);
                    assertEquals(0,key(d,"literal:53").codes.length);
                }
            });
        }
    }

    @Test public void previewUndoAndReopen() throws Exception {
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File root=java.nio.file.Files.createTempDirectory(ctx.getCacheDir().toPath(),"layout-copy").toFile();
        try {
            File dir=new File(root,"configs/Target");
            assertTrue(dir.mkdirs());
            SharedProfiles.Catalog c=new SharedProfiles.Catalog();
            TouchTemplate received=roundTrip(new TouchTemplate("Arcade",pad()));
            SharedProfiles.Entry saved=SharedProfiles.create(c,received.name,TouchTemplate.values(received.source));
            saved.controlSet=received.controlSet;
            SharedProfiles.write(root,c);
            ProfileModel target=new ProfileModel(dir);
            SharedProfiles.assign(target,saved.id,c);
            target.touchOpacity=71;
            SharedProfiles.capture(target);
            assertTrue(ProfilesManager.saveConfig(target));
            ProfileModel draft=received.draft(target);
            draft.extraTouchButtons.get(0).label="New";
            ProfilesManager.beginPreview(target);
            TouchTemplate.apply(draft,target);
            ProfilesManager.undoPreview(target);
            assertEquals(71,target.touchOpacity);
            assertEquals("Jump",target.extraTouchButtons.get(0).label);
            ProfilesManager.beginPreview(target);
            TouchTemplate.apply(draft,target);
            assertTrue(ProfilesManager.keepPreview(target));
            ProfileModel loaded=ProfilesManager.loadConfig(dir);
            assertEquals(saved.id,loaded.sharedProfileId);
            assertEquals("New",roundTrip(new TouchTemplate("Saved",loaded)).source.extraTouchButtons.get(0).label);
            SharedProfiles.Catalog original=SharedProfiles.read(root);
            assertEquals("Jump",SharedProfiles.editor(original,saved.id).extraTouchButtons.get(0).label);
            assertEquals("phone",original.profiles.get(0).controlSet);
            try { SharedProfiles.create(original,"ARCADE",saved.values); fail(); }
            catch (IllegalArgumentException expected) {}
            try { SharedProfiles.write(new File(root,"missing"),original); fail(); }
            catch (IOException expected) {}
            assertEquals(1,SharedProfiles.read(root).profiles.size());
        } finally { remove(root); }
    }

    private static void remove(File file) {
        File[] children=file.listFiles();
        if(children!=null) for(File child:children) remove(child);
        assertTrue(file.delete());
    }

    private static View find(View v,String desc) {
        if(desc.contentEquals(String.valueOf(v.getContentDescription())))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View child=find(((ViewGroup)v).getChildAt(i),desc);
            if(child!=null)return child;
        }
        return null;
    }

    private static View topWindow() {
        java.util.List<View> windows=android.view.inspector.WindowInspector.getGlobalWindowViews();
        return windows.get(windows.size()-1);
    }

    @Test public void assignmentEditor() {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=PreferenceManager.getDefaultSharedPreferences(c);
        String old=prefs.getString(InterfaceLayout.KEY,null);
        prefs.edit().putString(InterfaceLayout.KEY,"modern").apply();
        TouchLayoutEditor[] ref=new TouchLayoutEditor[1];
        ProfileModel dest=new ProfileModel();
        dest.platformControls=PlatformControls.forEngine("gp32");
        ProfileModel draft=new TouchTemplate("Controls",pad()).draft(dest);
        boolean[] done={false};
        try(ActivityScenario<SettingsActivity> scenario=ActivityScenario.launch(SettingsActivity.class)){
            scenario.onActivity(a->{
                ref[0]=new TouchLayoutEditor(a,draft,()->done[0]=true).assignButtons(true);
                ref[0].show();
            });
            SystemClock.sleep(1300);
            scenario.onActivity(a->{
                View root=ref[0].getWindow().getDecorView();
                View preview=find(root,c.getString(R.string.controls_touch_preview));
                assertTrue(preview.getWidth()>0);
                // Touch the actual extra key, independent of the panel position and device density.
                android.util.DisplayMetrics m=preview.getResources().getDisplayMetrics();
                float w=a.getWindow().getDecorView().getWidth()/m.density,h=a.getWindow().getDecorView().getHeight()/m.density;
                float zoom=Math.min((preview.getWidth()-2*Math.round(8*m.density))/w,
                        (preview.getHeight()-2*Math.round(8*m.density))/h);
                RectF b=key(deck(draft,new ArrayList<>(),w,h),"extra:").bounds;
                float x=(preview.getWidth()-w*zoom)/2+b.centerX()*zoom;
                float y=(preview.getHeight()-h*zoom)/2+b.centerY()*zoom;
                long now=SystemClock.uptimeMillis();
                for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}) {
                    MotionEvent tap=MotionEvent.obtain(now,now,action,x,y,0);
                    assertTrue(preview.dispatchTouchEvent(tap));
                    tap.recycle();
                }
            });
            SystemClock.sleep(450);
            scenario.onActivity(a->{
                View keys=topWindow();
                assertTrue(find(keys,"A").performClick());
                assertTrue(find(keys,"B").performClick());
            });
            SystemClock.sleep(1250);
            scenario.onActivity(a->assertTrue(topWindow().findViewById(android.R.id.button1).performClick()));
            SystemClock.sleep(500);
            scenario.onActivity(a->{
                View accept=find(ref[0].getWindow().getDecorView(),c.getString(R.string.controls_use_layout));
                assertTrue(accept.requestFocusFromTouch());
                for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})
                    assertTrue(ref[0].dispatchKeyEvent(new KeyEvent(action,KeyEvent.KEYCODE_BUTTON_A)));
                assertTrue(done[0]);
                assertEquals(-5,draft.extraTouchButtons.get(0).code);
                assertArrayEquals(new int[]{-5,-7},draft.touchChords.get("extra:"+draft.extraTouchButtons.get(0).id));
            });
        } finally {prefs.edit().putString(InterfaceLayout.KEY,old).apply();}
    }
    @Test public void chordLifetime() throws Exception {
        ProfileModel p=pad();
        ExtraTouchButton b=p.extraTouchButtons.get(0);
        b.shape="wide";
        String id="extra:"+b.id;
        p.touchChords=new HashMap<>();
        p.touchChords.put(id,new int[]{55,53});
        ProfileModel saved=roundTrip(new TouchTemplate("Two",p)).source;
        assertArrayEquals(new int[]{55,53},saved.touchChords.get(id));
        assertEquals("wide",saved.extraTouchButtons.get(0).shape);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for (boolean toggle:new boolean[]{false,true}) {
                saved.extraTouchButtons.get(0).toggle=toggle;
                List<Integer> events=new ArrayList<>();
                TouchDeck d=deck(saved,events,440,440);
                RectF combo=key(d,"extra:").bounds;
                RectF five=key(d,"action_right").bounds;
                d.down(1,combo.centerX(),combo.centerY());
                assertEquals(Arrays.asList(53,55),events);
                d.down(2,five.centerX(),five.centerY());
                d.up(1);
                if (toggle) {
                    assertEquals(Arrays.asList(53,55),events);
                    d.down(1,combo.centerX(),combo.centerY());
                    d.up(1);
                }
                assertEquals(Collections.singletonList(53),events);
                d.up(2);
                assertTrue(events.isEmpty());
                d.down(1,combo.centerX(),combo.centerY());
                d.cancel();
                assertTrue(events.isEmpty());
            }
        });
    }

    @Test public void addControl() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=PreferenceManager.getDefaultSharedPreferences(c);
        String old=prefs.getString(InterfaceLayout.KEY,null);
        prefs.edit().putString(InterfaceLayout.KEY,"modern").apply();
        TouchLayoutEditor[] ref=new TouchLayoutEditor[1];
        ProfileModel draft=new ProfileModel();
        draft.touchLayout=TouchDeck.PHONE;
        try(ActivityScenario<SettingsActivity> scenario=ActivityScenario.launch(SettingsActivity.class)){
            scenario.onActivity(a->{
                ref[0]=new TouchLayoutEditor(a,draft,()->{});
                ref[0].show();
            });
            SystemClock.sleep(600);
            scenario.onActivity(a->{
                View root=ref[0].getWindow().getDecorView();
                assertTrue(find(root,c.getString(R.string.template_add)).performClick());
            });
            SystemClock.sleep(250);
            scenario.onActivity(a->{
                View shape=topWindow();
                assertTrue(find(shape,c.getString(R.string.template_wide)).performClick());
                assertTrue(find(shape,c.getString(R.string.template_toggle)).performClick());
            });
            SystemClock.sleep(800);
            scenario.onActivity(a->assertTrue(topWindow().findViewById(android.R.id.button1).performClick()));
            SystemClock.sleep(300);
            scenario.onActivity(a->{
                View keys=topWindow();
                assertTrue(find(keys,"5").performClick());
                assertTrue(find(keys,"8").performClick());
            });
            SystemClock.sleep(1200);
            scenario.onActivity(a->assertTrue(topWindow().findViewById(android.R.id.button1).performClick()));
            SystemClock.sleep(700);
            scenario.onActivity(a->{
                assertTrue(draft.extraTouchButtons==null || draft.extraTouchButtons.isEmpty());
                assertTrue(find(ref[0].getWindow().getDecorView(),c.getString(R.string.controls_use_layout)).performClick());
            });
            ProfileModel saved=roundTrip(new TouchTemplate("Double",draft)).source;
            assertEquals(1,saved.extraTouchButtons.size());
            ExtraTouchButton b=saved.extraTouchButtons.get(0);
            assertTrue(b.wide() && b.toggle);
            assertArrayEquals(new int[]{53,56},saved.touchChords.get("extra:"+b.id));
        } finally {prefs.edit().putString(InterfaceLayout.KEY,old).apply();}
    }

    @Test public void nativeChordAndForeignLayout() throws Exception {
        ProfileModel gp=new ProfileModel();
        gp.touchLayout=TouchDeck.PHONE;
        gp.platformControls=PlatformControls.forEngine("gp32");
        String slot=gp.platformControls.slotPrefix()+"-5";
        gp.platformTouchMappings=new HashMap<>();
        gp.platformTouchMappings.put(slot,-5);
        gp.touchChords=new HashMap<>();
        gp.touchChords.put(slot,new int[]{-5,-7});
        TouchTemplate t=roundTrip(new TouchTemplate("AB",gp));
        ProfileModel saved=t.draft(gp);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            List<Integer> events=new ArrayList<>();
            TouchDeck d=deck(saved,events,480,320);
            TouchDeck.Key key=key(d,slot);
            assertEquals("A+B",key.displayLabel());
            d.down(1,key.bounds.centerX(),key.bounds.centerY());
            assertEquals(Arrays.asList(-7,-5),events);
            d.up(1);
            assertTrue(events.isEmpty());
        });
        ProfileModel other=new ProfileModel();
        other.platformControls=PlatformControls.forEngine("zeebo");
        ProfileModel adapted=t.draft(other);
        assertTrue(adapted.touchChords==null || adapted.touchChords.isEmpty());
    }

    @Test public void resolveSourceBeforeFilteringOrChoosingTheTarget() throws Exception {
        ProfileModel p=pad();
        assertEquals(Collections.singletonList("phone"),TouchTemplate.sources("phone",p));
        assertTrue(TouchTemplate.sources(null,p).size()>2); // Guest 7 and a stick are ambiguous.
        assertEquals("phone",roundTrip(new TouchTemplate("ActionProfile",p)).controlSet);
        String gp=PlatformControls.forEngine("gp32").slotPrefix();
        String zeebo=PlatformControls.forEngine("zeebo").slotPrefix();
        p.buttonGeometry.put("tall:0:"+gp+gp+"55",new ButtonGeometry());
        assertEquals(Collections.singletonList("gp32"),TouchTemplate.sources(null,p));
        assertEquals(Collections.singletonList("gp32"),TouchTemplate.sources("unknown",p));
        p.platformTouchMappings=new HashMap<>();
        p.platformTouchMappings.put(zeebo+"55",55);
        assertEquals(new HashSet<>(Arrays.asList("gp32","zeebo")),new HashSet<>(TouchTemplate.sources(null,p)));
        assertEquals(Collections.singletonList("phone"),TouchTemplate.sources("phone",p));
        assertEquals(Collections.singletonList("zeebo"),TouchTemplate.sources("zeebo",p));
        p.platformControls=PlatformControls.forEngine("gp32");
        TouchTemplate t=roundTrip(new TouchTemplate("Gamepad",p));
        assertEquals("gp32",t.controlSet);
        ProfileModel target=new ProfileModel();
        target.platformControls=PlatformControls.forEngine("zeebo");
        assertFalse(t.compatible(target));
        assertSame(target.platformControls,t.draft(target).platformControls);
        assertEquals("gp32",t.controlSet);
        assertEquals(TouchTemplate.knownSource("kaios"),TouchTemplate.knownSource("mre"));
        assertNull(TouchTemplate.knownSource("unknown"));
        p.buttonGeometry.clear();
        p.platformTouchMappings.clear();
        p.touchChords=new HashMap<>();
        p.touchChords.put(gp+"55", new int[]{-5,-7});
        assertEquals(Collections.singletonList("gp32"),TouchTemplate.sources(null,p));
    }
}
