#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compile the shared host unchanged against tiny JVM stand-ins. No Android SDK or network."""
from pathlib import Path
import subprocess
import sys

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
JAVA = ROOT / "app/src/main/java"
OUT = ROOT / "build/continuation-hud" / ("baseline" if len(sys.argv) > 1 else "current")
APP = "ru.playsoftware.j2meloader"
HOST = APP + ".handheld"
INPUT = APP + ".input"
CONFIG = APP + ".config"
UI = APP + ".ui"
SOURCES = [HERE / "LifecycleProbe.java"]


def path(name):
    return Path(*name.split(".")).with_suffix(".java")


def stub(name, body="", parent=""):
    package, _, short = name.rpartition(".")
    file = OUT / "src" / path(name)
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(f"""package {package};
import android.view.*;
import android.content.Context;
import {CONFIG}.ProfileModel;
import java.util.function.*;
public class {short} {parent} {{
{body}
}}
""")
    SOURCES.append(file)


for name in [HOST + ".HandheldActivity", HOST + ".NativeHandheldProcess",
             "javax.microedition.lcdui.overlay.FpsCounter"]:
    src = JAVA / path(name)
    SOURCES.append(Path(sys.argv[1]) / src.name if len(sys.argv) > 1 else src)
for name in [HOST + ".HandheldScreen", INPUT + ".ControllerInput", INPUT + ".ControllerZones",
             INPUT + ".VirtualAxes", UI + ".NativeFrame", UI + ".PictureScale"]:
    SOURCES.append(JAVA / path(name))

stub("android.os.SystemClock", "public static long now; public static long elapsedRealtime(){return now;}")
stub("android.os.Looper", "public static Looper getMainLooper(){return null;}")
stub("android.os.Handler", """
    public Handler(Looper l){}
    public static final java.util.Queue<Runnable> queue = new java.util.ArrayDeque<>();
    public void post(Runnable r){queue.add(r);}
""")
stub("android.os.Bundle")
stub("android.util.Log", """
    public static void e(String tag,String s){}
    public static void w(String tag,String s,Throwable t){}
    public static void d(String tag,String s,Throwable t){}
""")
stub("android.util.SparseIntArray", """
    private final java.util.Map<Integer,Integer> map = new java.util.HashMap<>();
    public int get(int k,int fallback){return map.getOrDefault(k,fallback);}
    public int get(int k){return get(k,0);}
    public int indexOfKey(int k){return map.containsKey(k)?0:-1;}
    public void put(int k,int v){map.put(k,v);}
    public void delete(int k){map.remove(k);}
""")
stub("android.util.SparseArray", """
    public int keyAt(int i){return (int)keySet().toArray()[i];}
    public T valueAt(int i){return get(keyAt(i));}
""", "<T> extends java.util.HashMap<Integer,T>")
stub("android.util.AtomicFile", """
    public AtomicFile(java.io.File f){}
    public java.io.FileOutputStream startWrite() throws java.io.IOException {throw new UnsupportedOperationException();}
    public void finishWrite(java.io.FileOutputStream s){}
    public void failWrite(java.io.FileOutputStream s){}
""")
stub("android.content.res.Configuration")
stub("android.content.pm.ActivityInfo", "public static int SCREEN_ORIENTATION_SENSOR_LANDSCAPE,SCREEN_ORIENTATION_SENSOR_PORTRAIT,SCREEN_ORIENTATION_FULL_SENSOR;")
stub("android.content.Context", """
    public float density = 1;
    public String getString(int id){return "source FPS";}
    public Context getResources(){return this;}
    public Context getDisplayMetrics(){return this;}
""")
stub("android.app.Activity", """
    public boolean focused, finished, destroyed;
    protected void attachBaseContext(Context c){}
    public void onCreate(android.os.Bundle b){}
    public void onResume(){}
    public void onPause(){}
    public void onDestroy(){destroyed=true;}
    public void onConfigurationChanged(android.content.res.Configuration c){}
    public void onWindowFocusChanged(boolean f){focused=f;}
    public boolean hasWindowFocus(){return focused;}
    public boolean isDestroyed(){return destroyed;}
    public boolean isFinishing(){return finished;}
    public void finish(){finished=true;}
    public void recreate(){}
    public void setTitle(String s){}
    public String getTitle(){return "Probe";}
    public void setRequestedOrientation(int o){}
    public void setContentView(View v){}
    public Activity getIntent(){return this;}
    public String getStringExtra(String s){return null;}
    public boolean getBooleanExtra(String s,boolean b){return b;}
    public void removeExtra(String s){}
    public Activity getWindow(){return this;}
    public View getDecorView(){return new View(this);}
    public boolean dispatchKeyEvent(KeyEvent e){return false;}
    public boolean dispatchGenericMotionEvent(MotionEvent e){return false;}
""", "extends Context")
stub("android.view.View", """
    public static final int GONE=8,VISIBLE=0,IMPORTANT_FOR_ACCESSIBILITY_NO=2;
    private final Context context;
    private boolean attached;
    private int visibility;
    public final java.util.List<Runnable> timers = new java.util.ArrayList<>();
    public View(Context c){context=c;}
    public Context getContext(){return context;}
    public Context getResources(){return context;}
    public void setVisibility(int v){visibility=v;}
    public int getVisibility(){return visibility;}
    public boolean hasWindowFocus(){return ((android.app.Activity)context).hasWindowFocus();}
    public void onWindowFocusChanged(boolean f){}
    public void invalidate(){}
    public void requestLayout(){}
    public boolean isAttachedToWindow(){return attached;}
    protected void onAttachedToWindow(){attached=true;}
    protected void onDetachedFromWindow(){attached=false;}
    public void attach(){onAttachedToWindow();}
    public void detach(){onDetachedFromWindow();}
    public void postDelayed(Runnable r,long ms){timers.add(r);}
    public void removeCallbacks(Runnable r){timers.removeIf(t->t==r);}
    public void post(Runnable r){android.os.Handler.queue.add(r);}
    public void postInvalidateDelayed(long ms){}
    public void postInvalidateOnAnimation(){}
    public void setSystemUiVisibility(int i){}
    public void setFocusableInTouchMode(boolean b){}
    public void setDefaultFocusHighlightEnabled(boolean b){}
    public void requestFocus(){}
    public void setImportantForAccessibility(int i){}
    public void setLayoutParams(Object p){}
    public int getWidth(){return 320;}
    public int getHeight(){return 240;}
    protected void onSizeChanged(int w,int h,int oldW,int oldH){}
    public boolean onHoverEvent(MotionEvent e){return false;}
    public boolean onTouchEvent(MotionEvent e){return false;}
    protected void onDraw(android.graphics.Canvas c){}
""")
stub("android.view.Gravity", "public static int TOP,CENTER_HORIZONTAL,END;")
stub("android.view.ViewConfiguration", """
    public static ViewConfiguration get(Context c){return new ViewConfiguration();}
    public int getScaledTouchSlop(){return 0;}
""")
stub("android.view.InputDevice", "public static int SOURCE_JOYSTICK=1,SOURCE_MOUSE=2;")
stub("android.view.KeyEvent", """
    public static final int KEYCODE_DEL=67,KEYCODE_BACK=4,KEYCODE_MENU=82,ACTION_DOWN=0,ACTION_UP=1;
    private final int action,code,repeats;
    public boolean canceled;
    public KeyEvent(int a,int k,int n){action=a;code=k;repeats=n;}
    public int getKeyCode(){return code;}
    public int getDeviceId(){return 1;}
    public int getAction(){return action;}
    public int getRepeatCount(){return repeats;}
    public boolean isCanceled(){return canceled;}
""")
stub("android.view.MotionEvent", """
    public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6;
    public boolean isFromSource(int s){return false;}
    public int getActionMasked(){return ACTION_DOWN;}
    public int getActionIndex(){return 0;}
    public int getPointerCount(){return 1;}
    public int getPointerId(int i){return 1;}
    public int findPointerIndex(int id){return 0;}
    public float getX(int... i){return 1;}
    public float getY(int... i){return 1;}
""")
stub("android.widget.FrameLayout", """
    public static class LayoutParams {public int topMargin; public LayoutParams(int... dims){}}
    public FrameLayout(Context c){super(c);}
    public void addView(View v,Object... params){v.attach();}
    public int indexOfChild(View v){return 0;}
    public void getLocationInWindow(int[] origin){}
    public int getPaddingTop(){return 0;}
""", "extends View")
stub("android.widget.TextView", """
    public TextView(Context c){super(c);}
    private String text;
    public void setText(String s){text=s;}
    public String getText(){return text;}
    public void setPadding(int l,int t,int r,int b){}
    public void setTextSize(int x){}
    public void setTextColor(int c){}
    public void setBackgroundColor(int c){}
""", "extends View")
stub("android.widget.ImageButton", """
    public ImageButton(Context c){super(c);}
    public void setId(int id){}
    public void setImageResource(int id){}
    public void setBackgroundResource(int id){}
    public void setContentDescription(String s){}
    public void setOnClickListener(Consumer<View> c){}
""", "extends View")
stub("android.widget.Toast", """
    public static int LENGTH_LONG;
    public static Toast makeText(Context c,int i,int t){return new Toast();}
    public void show(){}
""")
stub("androidx.core.view.ViewCompat", "public static void setOnApplyWindowInsetsListener(View v,BiFunction<View,WindowInsetsCompat,WindowInsetsCompat> f){}")
stub("androidx.core.view.WindowInsetsCompat", """
    public static class Type {public static int systemBars(){return 0;} public static int displayCutout(){return 0;}}
    public int top;
    public WindowInsetsCompat getInsets(int i){return this;}
""")
stub("android.graphics.Color", "public static int WHITE;")
stub("android.graphics.RectF", """
    public void set(float x,float y,float w,float h){left=x;top=y;}
    public float left,top;
    public float width(){return 320;}
    public float height(){return 240;}
    public float centerX(){return 160;}
    public float centerY(){return 120;}
""")
stub("android.graphics.Bitmap", """
    public enum Config {ARGB_8888}
    public static Bitmap createBitmap(int w,int h,Config c){return new Bitmap();}
    public static Bitmap createScaledBitmap(Bitmap b,int w,int h,boolean f){return b;}
    public int getWidth(){return 320;}
    public int getHeight(){return 240;}
    public void setPixels(int[] p,int... r){}
    public void getPixels(int[] p,int... r){}
    public Bitmap copy(Config c,boolean mutable){return this;}
    public void recycle(){}
""")
stub("android.graphics.Matrix", """
    public void setScale(float x,float y){}
    public void postTranslate(float x,float y){}
    public void postRotate(float a){}
    public void mapPoints(float[] p){}
    public boolean invert(Matrix m){return true;}
""")
stub("android.graphics.Paint", "public void setFilterBitmap(boolean f){}")
stub("android.graphics.Canvas", """
    public void drawColor(int c){}
    public void save(){}
    public void restore(){}
    public void clipRect(RectF r){}
    public void translate(float x,float y){}
    public void rotate(float r){}
    public void drawBitmap(Bitmap b,Object src,RectF dst,Paint p){}
""")
stub("android.media.AudioAttributes", """
    public static int USAGE_GAME,CONTENT_TYPE_MUSIC;
    public static class Builder {
        public Builder setUsage(int i){return this;}
        public Builder setContentType(int i){return this;}
        public AudioAttributes build(){return new AudioAttributes();}
    }
""")
stub("android.media.AudioFormat", """
    public static int CHANNEL_OUT_STEREO,ENCODING_PCM_16BIT;
    public static class Builder {
        public Builder setSampleRate(int i){return this;}
        public Builder setChannelMask(int i){return this;}
        public Builder setEncoding(int i){return this;}
        public AudioFormat build(){return new AudioFormat();}
    }
""")
stub("android.media.AudioTrack", """
    public static final int MODE_STREAM=1,PLAYSTATE_PLAYING=3,WRITE_BLOCKING=0,WRITE_NON_BLOCKING=1;
    public static int fail, writes, releases, flushes;
    public static final java.util.List<Integer> samples = new java.util.ArrayList<>();
    public static class Builder {
        public Builder setAudioAttributes(AudioAttributes a){return this;}
        public Builder setAudioFormat(AudioFormat f){return this;}
        public Builder setBufferSizeInBytes(int n){return this;}
        public Builder setTransferMode(int i){return this;}
        public AudioTrack build(){return new AudioTrack();}
    }
    public static int getMinBufferSize(int r,int c,int f){return 1024;}
    private int state;
    public void play(){state=PLAYSTATE_PLAYING;}
    public int getPlayState(){return state;}
    public void setVolume(float v){if(fail==1)throw new IllegalStateException();}
    public void pause(){state=0;if(fail==2)throw new IllegalStateException();}
    public void flush(){flushes++;if(fail==3)throw new IllegalStateException();}
    public void release(){releases++;if(fail==4)throw new IllegalStateException();}
    public int write(byte[] p,int offset,int n,int mode){
        if(fail==5)return -1;
        writes++;
        samples.add((int)p[offset]);
        return mode==WRITE_NON_BLOCKING ? Math.min(4,n) : n;
    }
""")

stub("javax.microedition.lcdui.Canvas", "public static int KEY_CLEAR=-8;")
stub("javax.microedition.lcdui.keyboard.KeyMapper")
stub("io.github.eriark.abyssme.storage.StoragePaths", "public static java.io.File library(Context c){throw new AssertionError();}")
stub(APP + ".applist.GameArtwork", "public static void writeBitmap(java.io.File f,android.graphics.Bitmap b) throws java.io.IOException {throw new AssertionError();}")
stub(APP + ".R", """
    public static class id {public static int game_menu_button;}
    public static class drawable {public static int ic_baseline_tune_24,bg_quick_setting_button;}
    public static class string {public static int game_source_fps,game_menu_title,game_save_settings_failed,game_enhancements_unavailable;}
""")
stub(APP + ".util.AppearanceContext", "public static Context wrap(Context c){return c;}")
stub(APP + ".util.RecentSession", """
    public boolean playing;
    public void active(Context c,String game,boolean active,Supplier<android.graphics.Bitmap> frame){playing=active;}
""")
stub(APP + ".mophun.MophunGpuView", """
    public MophunGpuView(Context c,Runnable ready,Runnable fail){super(c);}
    public static boolean enabled(ProfileModel p){return false;}
    public void active(boolean enabled){}
    public void setZOrderMediaOverlay(boolean b){}
    public boolean update(Object... args){return false;}
""", "extends View")
stub(UI + ".NativeMenuAlertBuilder", """
    public NativeMenuAlertBuilder(Context c){}
    public NativeMenuAlertBuilder setMessage(String message){return this;}
    public NativeMenuAlertBuilder setPositiveButton(String text,BiConsumer<Object,Integer> action){return this;}
    public NativeMenuAlertBuilder setOnCancelListener(Consumer<Object> c){return this;}
    public void show(){}
""")
stub(UI + ".GameArea", "public static View wrap(View v){return v;}")
stub(UI + ".AppPalette", "public static void apply(Context c){}")
stub(UI + ".LcdEffect", "public void draw(Object... args){}")
stub(CONFIG + ".ProfileModel", """
    public java.io.File dir;
    public ru.playsoftware.j2meloader.input.PlatformControls platformControls;
    public java.util.Map<Integer,float[]> controllerTouchZones = new java.util.HashMap<>();
    public boolean showFps,frameInterpolation,screenFilter,vkFeedback;
    public int orientation,controlMode,screenRotation,screenScaleType,screenEffect,screenEffectIntensity;
    public int getEmulationSpeed(){return 100;}
    public int getNativeFpsLimit(){return 0;}
    public int getRetroShader(){return 0;}
    public int getTouchVisibility(){return 0;}
    public void ensureKeyMappingProfiles(){}
    public android.util.SparseIntArray getActiveKeyMappings(){return new android.util.SparseIntArray();}
""")
stub(CONFIG + ".ProfilesManager", """
    public static ProfileModel loadGameConfig(java.io.File dir) throws java.io.IOException {
        ProfileModel p = new ProfileModel(); p.dir=dir; return p;
    }
    public static void copyInto(ProfileModel from,ProfileModel to){to.showFps=from.showFps;}
    public static ProfileModel copy(ProfileModel p){ProfileModel c=new ProfileModel();copyInto(p,c);return c;}
    public static boolean keepPreview(ProfileModel p){return true;}
    public static boolean isPreview(ProfileModel p){return false;}
    public static void beginPreview(ProfileModel p){}
    public static void undoPreview(ProfileModel p){p.showFps=false;}
""")
stub(CONFIG + ".SharedProfiles", "public static void bindControls(ProfileModel p,ru.playsoftware.j2meloader.input.PlatformControls c){p.platformControls=c;}")
stub(CONFIG + ".SettingsTrial", "public static void claim(ProfileModel p){}")
stub(CONFIG + ".GameEdits", "public static boolean testingControls(ProfileModel p){return false;}")
stub(CONFIG + ".GameSettingsPages", """
    public interface Host {void preview(ProfileModel p);}
    public final Host host;
    public GameSettingsPages(Object m,ProfileModel p,boolean a,boolean b,Host h){host=h;}
    public void controls(){}
    public void display(){}
    public ProfileModel draft(){return new ProfileModel();}
""")
stub(CONFIG + ".DisplayPanel", """
    public DisplayPanel(Object menu,ProfileModel p,boolean gpu,boolean phone,Runnable render,Runnable back,Runnable advanced){}
    public void show(){}
""")
stub(INPUT + ".PlatformControls", """
    public static PlatformControls forEngine(String name){return new PlatformControls();}
    public int analogSticks(){return 1;}
    public static android.util.SparseIntArray resolveMappings(PlatformControls p,android.util.SparseIntArray a){
        a.put(19,1); a.put(96,2); return a;
    }
""")
stub(INPUT + ".TouchDeck", """
    public interface Dial {}
    public void setTheme(Context c){}
    public void attachKeypadHost(View v,Runnable menu){}
    public void setDial(Dial d){}
    public void setAxes(VirtualAxes a){}
    public void setEnabled(boolean b){}
    public boolean containsKey(float x,float y){return false;}
""")
stub(INPUT + ".NativeTouchControls", """
    public final TouchDeck deck = new TouchDeck();
    public NativeTouchControls(ProfileModel p,float density,int slop,ControllerInput.Sink s,Runnable i,Runnable t,Runnable f){}
    public void layout(int w,int h){}
    public void cancel(){}
    public boolean touch(MotionEvent e){return true;}
    public android.graphics.RectF gameArea(){return new android.graphics.RectF();}
    public void draw(android.graphics.Canvas c){}
""")
stub(INPUT + ".TouchFeedback", "public static void perform(View v,boolean b){}")
stub(INPUT + ".ControllerMotion", "public static void update(ControllerInput i,MotionEvent e){}")
stub(INPUT + ".DeviceControls", """
    private final Runnable release;
    public DeviceControls(Context c,Runnable r,Runnable changed,Runnable disconnected){release=r;}
    public static boolean showTouch(ProfileModel p,boolean connected){return true;}
    public boolean connected(){return true;}
    public void resume(){}
    public void close(){release.run();}
""")
stub(INPUT + ".GameMenuDialog", """
    private Consumer<GameMenuDialog> dismiss;
    public GameMenuDialog(Context c,String name){}
    public void setOnDismissListener(Consumer<GameMenuDialog> d){dismiss=d;}
    public void dismiss(){
        Consumer<GameMenuDialog> listener=dismiss;
        if(listener!=null) android.os.Handler.queue.add(()->listener.accept(this));
    }
    public void useEdgePanel(){}
    public void show(){}
    public void cancelPreviewPage(){}
    public void editPhysicalMapping(ProfileModel p,Runnable r){}
""")
stub(INPUT + ".FastForwardControl", """
    public FastForwardControl(View root,ProfileModel p,BooleanSupplier available,IntConsumer speed,IntConsumer frames,boolean j){}
    public void configure(){}
    public void button(boolean down){}
    public int binding(){return 0;}
    public void changed(Runnable r){}
    public void cancel(){}
    public void stop(){}
""")
stub(INPUT + ".GameChrome", """
    public GameChrome(View root,ProfileModel p){}
    public void render(){}
    public void update(boolean active,boolean a,boolean b){}
""")
stub(INPUT + ".GameMenuPages", """
    public interface Host {}
    public GameMenuPages(GameMenuDialog m,Host h,Runnable r,FastForwardControl f){}
    public void home(){}
""")
stub(INPUT + ".SettingsPreviewBar", """
    public final Runnable undo;
    public SettingsPreviewBar(Context c,Runnable keep,Runnable u){undo=u;}
    public void attachTo(View root){}
    public void test(ProfileModel p,Runnable edit){}
    public void stop(){}
    public void suspend(){}
    public void resume(){}
""")
stub(HOST + ".HandheldWebDisplay", "public boolean frame(android.graphics.Bitmap b){throw new AssertionError();}")

subprocess.run(["javac", "-proc:none", "--release", "11", "-encoding", "UTF-8",
                "-d", OUT / "classes", *SOURCES], check=True)
