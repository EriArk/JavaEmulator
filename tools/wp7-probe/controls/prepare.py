# SPDX-License-Identifier: GPL-3.0-only
"""Stage the WP7 callback probe against an existing profile JVM lab, without an SDK."""
from pathlib import Path
import re
import sys


out, lab = map(Path, sys.argv[1:3])
host = Path(sys.argv[3]) if len(sys.argv) > 3 else Path("engines/winphone/host/Wp7Controls.java")
java = Path("app/src/main/java")
app = "ru.playsoftware.j2meloader"
project = java / app.replace(".", "/")
inputs = project / "input"
classes = out / "classes"
classes.mkdir(parents=True)
cp = ":".join(map(str, [classes, lab / "classes", "build/touch-check/gson.jar"]))
sources = [host, Path(__file__).with_name("ControlsProbe.java"), project / "handheld/GuestTouchEvents.java"]
# The saved profile lab predates SharedProfiles' automatic slot handling.
sources += [project / "config" / (name + ".java") for name in ("ProfileModel", "SharedProfiles", "TouchTemplate")]
sources += [inputs / (name + ".java") for name in
            ("PlatformControls", "ControllerInput", "ControllerZones", "ControllerMotion", "RightStickAxes")]


def source(name, body):
    path = out / "src" / (name.replace(".", "/") + ".java")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("package " + name.rpartition(".")[0] + ";\n" + body + "\n")
    sources.append(path)


# Extract the production resolver and all preset builders. Never use the lab's key map.
mapper = (java / "javax/microedition/lcdui/keyboard/KeyMapper.java").read_text()
constants = re.findall(r"public static final int (?:INPUT_STICK_\w+|KEY_OPTIONS_MENU) = -?\d+;", mapper)
resolve = mapper[mapper.index("public static SparseIntArray resolveMappings("):
                 mapper.index("public static int convertKeyCode(")]
presets = mapper[mapper.index("public static SparseIntArray getDefaultKeyMap()"):]
source("javax.microedition.lcdui.keyboard.KeyMapper", """
import android.util.SparseIntArray;
import android.view.KeyEvent;
import java.util.ArrayList;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.ControllerInput;
import static javax.microedition.lcdui.Canvas.*;
public class KeyMapper {
""" + "\n".join(constants) + "\n" + resolve + presets)

# Android IDs for exercised inputs. Keep unused constants distinct from the D-pad.
codes = dict(BACK=4, MENU=82, BUTTON_A=96, BUTTON_B=97, BUTTON_X=99, BUTTON_Y=100,
             DPAD_UP=19, DPAD_DOWN=20, DPAD_LEFT=21, DPAD_RIGHT=22, DPAD_CENTER=23)
for name in sorted(set(re.findall(r"KeyEvent.KEYCODE_(\w+)", presets + (inputs / "PlatformControls.java").read_text()))):
    codes.setdefault(name, 500 + len(codes))
source("android.view.KeyEvent", "public class KeyEvent {\n" +
       "".join(f"public static final int KEYCODE_{k}={v};\n" for k, v in codes.items()) + """
    public static final int ACTION_DOWN=0, ACTION_UP=1, ACTION_MULTIPLE=2;
    private final int action, key, repeat;
    public KeyEvent(int action,int key,int repeat){this.action=action;this.key=key;this.repeat=repeat;}
    public int getKeyCode(){return key;} public int getAction(){return action;}
    public int getDeviceId(){return 1;} public int getRepeatCount(){return repeat;}
    public boolean isCanceled(){return false;}
}""")
source("android.app.Application", """public class Application {
    public interface ActivityLifecycleCallbacks {
        void onActivityCreated(Activity a,android.os.Bundle state);
        void onActivityPaused(Activity a); void onActivityResumed(Activity a);
        void onActivityStarted(Activity a); void onActivityStopped(Activity a);
        void onActivityDestroyed(Activity a); void onActivitySaveInstanceState(Activity a,android.os.Bundle b);
    }
}""")
source("android.content.Context", """public class Context {
    public boolean applied;
    public int theme=-1;
    public Context getResources(){return this;}
    public String[] getStringArray(int id){return null;}
    public String getString(int id){return "res-"+id;}
    public String getDrawable(int id){return theme+"/"+id;}
}""")
source("android.app.Activity", """import android.view.*;
public class Activity extends android.content.Context {
    public boolean finished;
    public ru.playsoftware.j2meloader.input.GameMenuDialog popup;
    public final Window window=new Window();
    public final android.widget.FrameLayout root=new android.widget.FrameLayout();
    public Window getWindow(){return window;} public Activity getIntent(){return this;}
    public String getStringExtra(String key){return "installed".equals(key) ? "a".repeat(64) : null;}
    public boolean isDestroyed(){return false;} public boolean isFinishing(){return finished;}
    public void finish(){finished=true;}
    public android.widget.FrameLayout findViewById(int id){return root;}
    public Activity getResources(){return this;} public Activity getDisplayMetrics(){return this;}
    public float density=1;
}""")
source("io.github.eriark.abyssme.wp7.runtime.Player", "public class Player extends android.app.Activity {}")
source("android.view.Window", """public class Window {
    public interface Callback {
        default boolean dispatchKeyEvent(KeyEvent e){return false;}
        default boolean dispatchGenericMotionEvent(MotionEvent e){return false;}
    }
    public int forwardedMotion;
    private Callback callback=new Callback(){
        public boolean dispatchGenericMotionEvent(MotionEvent e){forwardedMotion++;return false;}
    };
    public Callback getCallback(){return callback;} public void setCallback(Callback c){callback=c;}
    public View getDecorView(){return new View();}
}""")
source("androidx.appcompat.view.WindowCallbackWrapper", """import android.view.*;
public class WindowCallbackWrapper implements Window.Callback {
    private final Window.Callback original;
    public WindowCallbackWrapper(Window.Callback original){this.original=original;}
    public boolean dispatchGenericMotionEvent(MotionEvent e){return original.dispatchGenericMotionEvent(e);}
}""")
source("android.view.View", """public class View {
    public void post(Runnable r){r.run();}
    public boolean dispatchTouchEvent(MotionEvent e){return false;}
}""")
source("android.view.ViewGroup", """public class ViewGroup extends View {
    public final SurfaceView surface=new SurfaceView();
    public int getChildCount(){return 1;} public View getChildAt(int i){return surface;}
}""")
source("android.view.SurfaceView", """public class SurfaceView extends View {
    public int getWidth(){return 800;} public int getHeight(){return 480;}
    public SurfaceView getHolder(){return this;} public SurfaceView getSurface(){return this;}
    public boolean isValid(){return true;}
    public final java.util.List<String> events=new java.util.ArrayList<>();
    public boolean dispatchTouchEvent(MotionEvent e){events.add(e.description);return true;}
}""")
source("android.util.SparseArray", """public class SparseArray<T> extends java.util.TreeMap<Integer,T> {
    public T valueAt(int i){return new java.util.ArrayList<>(values()).get(i);}
    public int indexOfKey(int k){return headMap(k).size();}
}""")
source("android.view.InputDevice", """public class InputDevice {
    public static final int SOURCE_TOUCHSCREEN=0x1002,SOURCE_JOYSTICK=0x01000010;
    public MotionRange getMotionRange(int axis,int source){return null;}
    public abstract static class MotionRange {
        public abstract float getMin(); public abstract float getMax(); public abstract float getFlat();
    }
}""")
source("android.view.MotionEvent", """public class MotionEvent {
    public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6,
        TOOL_TYPE_FINGER=1,ACTION_POINTER_INDEX_SHIFT=8;
    public static final int AXIS_X=0,AXIS_Y=1,AXIS_HAT_X=15,AXIS_HAT_Y=16,
        AXIS_LTRIGGER=17,AXIS_RTRIGGER=18,AXIS_GAS=22,AXIS_BRAKE=23;
    private int source,action,axis;
    private float value;
    public static MotionEvent axisEvent(int source,int action,int axis,float value){
        MotionEvent e=new MotionEvent();
        e.source=source; e.action=action; e.axis=axis; e.value=value;
        return e;
    }
    public int getSource(){return source;} public boolean isFromSource(int s){return (source&s)==s;}
    public int getActionMasked(){return action&255;} public int getDeviceId(){return 1;}
    public InputDevice getDevice(){return null;} public int getHistorySize(){return 0;}
    public float getHistoricalAxisValue(int a,int i){throw new AssertionError("no history");}
    public float getAxisValue(int a){return a==axis?value:0;}
    public static class PointerProperties {public int id,toolType;}
    public static class PointerCoords {public float x,y,size,pressure;}
    public String description;
    public static MotionEvent obtain(long start,long now,int action,int count,PointerProperties[] ids,
            PointerCoords[] xy,int... rest){
        MotionEvent e=new MotionEvent();
        e.source=InputDevice.SOURCE_TOUCHSCREEN; e.action=action;
        int i=action>>8;
        e.description=(action&255)+"/"+count+"/"+ids[i].id+"@"+(int)xy[i].x+","+(int)xy[i].y;
        return e;
    }
    public void recycle(){}
}""")
source(app + ".input.GameMenuDialog", """import ru.playsoftware.j2meloader.config.ProfileModel;
import android.app.Activity;
import android.graphics.Bitmap;
import java.util.function.Consumer;
public class GameMenuDialog {
    private final Activity owner;
    private final java.util.Map<String,Runnable> items=new java.util.HashMap<>();
    private Consumer<GameMenuDialog> onDismiss;
    private boolean showing;
    public boolean edge;
    public String page;
    public ProfileModel mapping,zones;
    public Bitmap frame;
    public Runnable save;
    public GameMenuDialog(Activity a,String title){owner=a;}
    public String text(int id){return owner.getString(id);}
    public void useEdgePanel(){edge=true;}
    public void page(String title){page=title;}
    public void setOnDismissListener(Consumer<GameMenuDialog> listener){onDismiss=listener;}
    public void show(){owner.popup=this; showing=true;}
    public boolean isShowing(){return showing;}
    public void dismiss(){
        if(!showing)return;
        showing=false;
        if(onDismiss!=null)onDismiss.accept(this);
    }
    public void toggle(String label,boolean checked,Consumer<Boolean> change){
        items.put(label,()->change.accept(!checked));
    }
    public void action(String label,int icon,Runnable action){items.put(label,action);}
    public void select(int id){
        Runnable item=items.get(text(id));
        if(!showing||item==null)throw new AssertionError("unavailable menu item "+id);
        item.run();
    }
    public void editPhysicalMapping(ProfileModel p,Runnable done){mapping=p; save=done;}
    public void editZones(ProfileModel p,Bitmap image,Runnable done){zones=p; frame=image; save=done;}
}""")
source("javax.microedition.lcdui.overlay.FpsCounter", """public class FpsCounter {
    public static boolean enabled;
    public FpsCounter(Object root,java.util.function.LongSupplier frames){}
    public void active(boolean value){enabled=value;}
}""")

# Tag resource lookups with the selected theme. No Android resources are loaded.
source(app + ".ui.AppPalette", """import android.content.Context;
public class AppPalette {
    public static void apply(Context c){c.applied=true;}
    public static int color(Context c,int id){return 100*c.theme+id;}
}""")
source(app + ".input.TouchAppearance", """import android.content.Context;
import ru.playsoftware.j2meloader.config.ProfileModel;
public class TouchAppearance {
    public static Context palette(Context c,ProfileModel p){
        Context palette=new Context(); palette.theme=p.touchTheme; return palette;
    }
    public static int opacity(Context c,int value){return value;}
}""")
source("android.content.res.ColorStateList", """public class ColorStateList {
    public int color;
    public static ColorStateList valueOf(int value){
        ColorStateList result=new ColorStateList(); result.color=value; return result;
    }
}""")
source("android.widget.ImageButton", """import android.content.res.ColorStateList;
public class ImageButton {
    public int id,icon;
    public float alpha;
    public String description,tooltip,background;
    public ColorStateList tint;
    private java.util.function.Consumer<ImageButton> click;
    public ImageButton(android.content.Context c){}
    public void setId(int value){id=value;} public void setImageResource(int value){icon=value;}
    public void setContentDescription(String s){description=s;} public String getContentDescription(){return description;}
    public void setTooltipText(String s){tooltip=s;} public void setAlpha(float value){alpha=value;}
    public void setBackgroundTintList(ColorStateList value){}
    public void setBackground(String value){background=value;}
    public void setImageTintList(ColorStateList value){tint=value;}
    public void setOnClickListener(java.util.function.Consumer<ImageButton> l){click=l;}
    public void performClick(){click.accept(this);}
}""")

for name, body in {
    "android.R": """public static class id {public static int content;}
        public static class drawable {public static int ic_menu_close_clear_cancel=1;}""",
    app + ".R": """public static class array {public static int game_native_touch_layouts;}
        public static class id {public static int game_menu_button=1;}
        public static class color {public static int text_primary=2;}
        public static class string {public static int game_menu_title=3,controller_touch_zones=4,
            library_settings_load_failed=5,game_controls_save_failed=6,PREF_SHOW_FPS=7,
            game_controller_mapping=8,system_back_library=9,edit_platform_buttons=13;}
        public static class drawable {public static int ic_baseline_tune_24=10,bg_touch_shortcut=11,ic_action_keyboard=12;}""",
    "android.os.Bundle": "",
    "android.os.Handler": "public Handler(Looper l){}",
    "android.os.Looper": "public static Looper getMainLooper(){return null;}",
    "android.os.Process": "public static int myPid(){return 1;} public static void killProcess(int pid){}",
    "android.os.SystemClock": "public static long uptimeMillis(){return 100;}",
    "android.view.Gravity": "public static int TOP,END;",
    "android.widget.FrameLayout extends android.view.ViewGroup":
        """public static class LayoutParams {public LayoutParams(int... args){}}
        public ImageButton menu;
        public void addView(ImageButton button,LayoutParams params){menu=button;}""",
    "android.widget.Toast": """public static int LENGTH_LONG,LENGTH_SHORT;
        public static Toast makeText(Object... a){return new Toast();} public void show(){}""",
    "android.graphics.Bitmap": """public static class Config {public static int ARGB_8888;}
        public static Bitmap createBitmap(int... args){return new Bitmap();}""",
    "android.view.PixelCopy": """public static final int SUCCESS=0;
        private static java.util.function.IntConsumer pending;
        public static void request(SurfaceView surface,android.graphics.Bitmap image,java.util.function.IntConsumer done,
                android.os.Handler handler){pending=done;}
        public static void complete(int result){
            if(pending==null)throw new AssertionError("no pending capture");
            java.util.function.IntConsumer done=pending; pending=null; done.accept(result);
        }""",
}.items():
    short = name.split()[0]
    source(short, "public class " + name[len(short.rpartition(".")[0]) + 1:] + " {" + body + "}")

(out / "sources").write_text("\n".join(map(str, sources)) + "\n")
(out / "classpath").write_text(cp)
