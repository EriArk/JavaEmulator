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
sources = [host, Path(__file__).with_name("ControlsProbe.java"), project / "handheld/GuestTouchEvents.java",
           project / "config/ProfileModel.java", project / "config/SharedProfiles.java"]
sources += [inputs / (name + ".java") for name in ("PlatformControls", "ControllerInput", "ControllerZones")]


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
source("android.app.Activity", """import android.view.*;
public class Activity {
    public boolean finished;
    public final Window window=new Window();
    public final android.widget.FrameLayout root=new android.widget.FrameLayout();
    public Window getWindow(){return window;} public Activity getIntent(){return this;}
    public String getStringExtra(String key){return "installed".equals(key) ? "a".repeat(64) : null;}
    public boolean isDestroyed(){return false;} public boolean isFinishing(){return finished;}
    public void finish(){finished=true;} public String getString(int id){return "";}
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
    private Callback callback=new Callback(){};
    public Callback getCallback(){return callback;} public void setCallback(Callback c){callback=c;}
    public View getDecorView(){return new View();}
}""")
source("androidx.appcompat.view.WindowCallbackWrapper", """import android.view.*;
public class WindowCallbackWrapper implements Window.Callback {
    public WindowCallbackWrapper(Window.Callback original){}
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
    public final java.util.List<String> events=new java.util.ArrayList<>();
    public boolean dispatchTouchEvent(MotionEvent e){events.add(e.description);return true;}
}""")
source("android.util.SparseArray", """public class SparseArray<T> extends java.util.TreeMap<Integer,T> {
    public T valueAt(int i){return new java.util.ArrayList<>(values()).get(i);}
    public int indexOfKey(int k){return headMap(k).size();}
}""")
source("android.view.InputDevice", "public class InputDevice {public static int SOURCE_TOUCHSCREEN=1,SOURCE_JOYSTICK=2;}")
source("android.view.MotionEvent", """public class MotionEvent {
    public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6,
        TOOL_TYPE_FINGER=1,ACTION_POINTER_INDEX_SHIFT=8;
    public static class PointerProperties {public int id,toolType;}
    public static class PointerCoords {public float x,y,size,pressure;}
    public String description;
    public static MotionEvent obtain(long start,long now,int action,int count,PointerProperties[] ids,
            PointerCoords[] xy,int... rest){
        MotionEvent e=new MotionEvent();
        int i=action>>8;
        e.description=(action&255)+"/"+count+"/"+ids[i].id+"@"+(int)xy[i].x+","+(int)xy[i].y;
        return e;
    }
    public void recycle(){} public boolean isFromSource(int source){return false;}
}""")
source("android.app.AlertDialog", """public class AlertDialog {
    public static int choice;
    public static class Builder {
        public Builder(Activity a){} public Builder setTitle(int title){return this;}
        private java.util.function.BiConsumer<Object,Integer> listener;
        public Builder setItems(String[] items,java.util.function.BiConsumer<Object,Integer> l){listener=l;return this;}
        public void show(){listener.accept(null,choice);}
    }
}""")
source(app + ".input.GameMenuDialog", """import ru.playsoftware.j2meloader.config.ProfileModel;
public class GameMenuDialog {
    public static java.util.function.BiConsumer<ProfileModel,Runnable> edit;
    public GameMenuDialog(Object a,String title){}
    public void editPhysicalMapping(ProfileModel p,Runnable done){edit.accept(p,done);}
}""")
source("javax.microedition.lcdui.overlay.FpsCounter", """public class FpsCounter {
    public static boolean enabled;
    public FpsCounter(Object root,java.util.function.LongSupplier frames){}
    public void active(boolean value){enabled=value;}
}""")

# Unused UI, process and joystick endpoints.
for name, body in {
    "android.R": "static public class id {public static int content;}",
    app + ".R": """public static class array {public static int game_native_touch_layouts;}
        public static class string {public static int game_menu_title,controller_touch_zones,library_settings_load_failed,edit_platform_buttons;}
        public static class drawable {public static int ic_baseline_tune_24,bg_quick_setting_button;}""",
    "android.os.Bundle": "",
    "android.os.Handler": "public Handler(Looper l){}",
    "android.os.Looper": "public static Looper getMainLooper(){return null;}",
    "android.os.Process": "public static int myPid(){return 1;} public static void killProcess(int pid){}",
    "android.os.SystemClock": "public static long uptimeMillis(){return 100;}",
    "android.view.Gravity": "public static int TOP,END;",
    "android.widget.FrameLayout extends android.view.ViewGroup":
        "public static class LayoutParams {public LayoutParams(int... args){}} public void addView(Object v,Object p){}",
    "android.widget.ImageButton": """public ImageButton(Object a){} public void setContentDescription(String s){}
        public void setImageResource(int id){} public void setBackgroundResource(int id){}
        public void setOnClickListener(java.util.function.Consumer<Object> l){}""",
    "android.widget.Toast": """public static int LENGTH_LONG,LENGTH_SHORT;
        public static Toast makeText(Object... a){return new Toast();} public void show(){}""",
    "android.graphics.Bitmap": """public static class Config {public static int ARGB_8888;}
        public static Bitmap createBitmap(int... args){return null;}""",
    "android.view.PixelCopy": """public static int SUCCESS;
        public static void request(Object a,Object b,java.util.function.IntConsumer c,Object d){}""",
    app + ".input.TouchZoneEditor": "public static void show(Object a,Object p,Object image,Runnable save){}",
    app + ".input.ControllerMotion": "public static void update(ControllerInput pad,Object event){}",
}.items():
    short = name.split()[0]
    source(short, "public class " + name[len(short.rpartition(".")[0]) + 1:] + " {" + body + "}")

(out / "sources").write_text("\n".join(map(str, sources)) + "\n")
(out / "classpath").write_text(cp)
