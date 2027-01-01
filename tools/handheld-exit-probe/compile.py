#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the player callbacks and exit poll with the shared JVM view stand-ins."""
from pathlib import Path
import shutil
import subprocess
import sys

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BUILD = ROOT / "build/continuation-hud"
OUT = BUILD / "exit" / ("baseline" if len(sys.argv) > 1 else "current")
SRC = OUT / "src"
STUBS = BUILD / "current/src"
if not (STUBS / "android/app/Activity.java").exists():
    sys.exit("Run tools/handheld-lifecycle-probe/compile.py first to generate the JVM stand-ins")
shutil.copytree(STUBS, SRC, dirs_exist_ok=True)
APP = "ru.playsoftware.j2meloader"
ENGINE = "io.github.eriark.abyssme"
JAVA = ROOT / "app/src/main/java"
BASE = JAVA / APP.replace(".", "/")
GP = ROOT / "engines/gp2x"
GP_HOST = GP / "host/io/github/eriark/abyssme/gp2x"
NOKIA = GP / "mobile/java/io/github/eriark/abyssme/gp2x/NokiaPlayer.java"
MOTO = GP / "motorola-portable/java/MotoPortable.java"
for candidate in (NOKIA, MOTO):
    if not candidate.is_file():
        sys.exit(f"This probe requires the local player source {candidate.relative_to(ROOT)}")
DIDJ = ROOT / "engines/didj/host/io/github/eriark/abyssme/didj"
ZAURUS = ROOT / "engines/zaurus/host/io/github/eriark/abyssme/zaurus"
ZODIAC = ROOT / "engines/zodiac/host/io/github/eriark/abyssme/palm"
TARGETS = [BASE / "handheld/HandheldScreen.java", DIDJ / "DidjActivity.java", ZODIAC / "ZodiacActivity.java"]
if len(sys.argv) > 1:
    TARGETS = [Path(sys.argv[1]) / file.name for file in TARGETS]


def file(name):
    return SRC / Path(*name.split(".")).with_suffix(".java")


def stub(name, body, parent=""):
    package, _, short = name.rpartition(".")
    path = file(name)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(f"""package {package};
import java.io.*;
import java.nio.file.*;
import java.util.function.*;
import android.content.Context;
public class {short} {parent} {{
{body}
}}
""")


def extend(name, body):
    path = file(name)
    path.write_text(path.read_text().rsplit("}", 1)[0] + body + "\n}\n")


def change(name, before, after):
    path = file(name)
    text = path.read_text()
    assert text.count(before) == 1, name
    path.write_text(text.replace(before, after))


# Only modify the probe's private copies. Activity and worker callbacks share one test queue.
change("android.os.Handler", "java.util.Queue<Runnable> queue = new java.util.ArrayDeque<>()",
       "java.util.concurrent.BlockingQueue<Runnable> queue = new java.util.concurrent.LinkedBlockingQueue<>()")
change("android.app.Activity", "finished=true;", "finished=true; finishes++;")
change("android.app.Activity", "getStringExtra(String s){return null;}",
       'getStringExtra(String s){return "installed".equals(s) ? "a".repeat(64) : null;}')
extend("android.app.Activity", """
    public static final int RESULT_OK=-1;
    public int finishes;
    public final java.io.File root = new java.io.File(System.getProperty("java.io.tmpdir"),java.util.UUID.randomUUID().toString());
    public String nativeLibraryDir = root.getPath();
    public java.io.File getCacheDir(){root.mkdirs();return root;}
    public Activity getApplicationInfo(){return this;}
    public void runOnUiThread(Runnable action){android.os.Handler.queue.add(action);}
    public Activity getPreferences(int mode){return this;}
    public boolean getBoolean(String key,boolean fallback){return true;}
    public Activity edit(){return this;}
    public Activity putBoolean(String k,boolean v){return this;}
    public void apply(){}
    public void startActivityForResult(android.content.Intent i,int code){}
    protected void onActivityResult(int request,int result,android.content.Intent value){}
    protected void onSaveInstanceState(android.os.Bundle state){}
""")
extend("android.os.Bundle", """
    public boolean awaiting;
    public boolean getBoolean(String k){return awaiting;}
    public String getString(String k){return null;}
    public void putBoolean(String k,boolean b){awaiting=b;}
    public void putString(String k,String s){}
""")
stub("android.net.Uri", "")
stub("android.content.Intent", """
    public static String ACTION_OPEN_DOCUMENT,CATEGORY_OPENABLE;
    public Intent(String action){}
    public Intent addCategory(String s){return this;}
    public Intent setType(String t){return this;}
    public android.net.Uri getData(){return new android.net.Uri();}
""")
stub("android.app.AlertDialog", """
    public static final class Builder {
        public Builder(Context c){}
        public Builder setTitle(String s){return this;}
        public Builder setMessage(String s){return this;}
        public Builder setItems(String[] items,BiConsumer<Object,Integer> action){return this;}
        public Builder setPositiveButton(String s,BiConsumer<Object,Integer> action){return this;}
        public Builder setNegativeButton(String s,BiConsumer<Object,Integer> action){return this;}
        public Builder setNeutralButton(String s,BiConsumer<Object,Integer> action){return this;}
        public Builder setOnCancelListener(Consumer<Object> action){return this;}
        public void show(){throw new AssertionError("Unexpected picker");}
    }
""")
stub("android.R", "public static class drawable {public static int ic_menu_upload, ic_menu_save;}")
extend("android.widget.TextView", "public void setGravity(int i){}")
extend("android.view.Gravity", "public static int CENTER;")
extend("android.widget.Toast", """
    public static final int LENGTH_SHORT = 0;
    public static int messages;
    public static Toast makeText(Context c,String s,int t){messages++;return new Toast();}
""")
extend(APP + ".ui.NativeMenuAlertBuilder", "public static final java.util.List<String> errors = new java.util.ArrayList<>();")
change(APP + ".ui.NativeMenuAlertBuilder", "setMessage(String message){return", "setMessage(String message){errors.add(message); return")
extend(APP + ".input.GameMenuDialog", "public void action(String s,int icon,Runnable r){}")
extend(APP + ".input.ControllerMotion", """
    public static class Sticks { public float leftX,leftY; }
    public static Sticks sticks(MotionEvent e){return new Sticks();}
""")
stub(APP + ".config.Config", 'public static String getConfigsDir(){return "generated";}')
stub(APP + ".storage.StorageActivity", "public static boolean guard(Context c){return false;}")
stub(APP + ".handheld.LibretroKeys", """
    public static void defaultMappings(Object profile,int... buttons){}
    protected void button(int id,boolean down){}
    public void press(int key){button(0,true);}
    public void release(int key){button(0,false);}
    public void repeat(int key){}
""", "implements " + APP + ".input.ControllerInput.Sink")
extend("javax.microedition.lcdui.Canvas", "public static final int KEY_UP=-1, KEY_DOWN=-2, KEY_LEFT=-3, KEY_RIGHT=-4, KEY_FIRE=-5, KEY_SOFT_LEFT=-6, KEY_SOFT_RIGHT=-7;")
stub(ENGINE + ".storage.StoragePaths", "public static File library(Context c){return ((android.app.Activity)c).getCacheDir();}")
stub(ENGINE + ".zaurus.ZaurusLibrary", """
    public File installed(android.app.Activity a,String id){return new File(a.getCacheDir(),"game.ipk");}
    public static File system(android.app.Activity a){return a.getCacheDir();}
""")
stub(ENGINE + ".zaurus.ZaurusDisk", """
    public static File nand(File system){return new File(system,"nand.bin");}
    public static File open(File system, File game, File runner, File cache) throws IOException {
        return new File(cache,"microdrive.img");
    }
""")
stub(ENGINE + ".didj.DidjLibrary", """
    public File installed(android.app.Activity a,String id){return new File(a.getCacheDir(),"cart");}
    public static Path runtime(android.app.Activity a) throws IOException {
        return Files.createDirectory(a.getCacheDir().toPath().resolve("didj-session"));
    }
""")
stub(ENGINE + ".palm.ZodiacLibrary", """
    public File game(android.app.Activity a,String id){return new File(a.getCacheDir(),"generated.prc");}
    public static java.util.zip.ZipFile zip(File f) throws IOException {throw new AssertionError();}
    public static File firmware(android.app.Activity a){return new File(a.getCacheDir(),"absent");}
    public void installSystemFile(Context c,android.net.Uri uri,String name) throws IOException {}
""")
stub(ENGINE + ".zodiac.bridge.BuildConfig", "public static boolean PORTABLE;")

# Compile the actual portable player classes with generated native call results.
stub(APP + ".catalog.LinuxPhoneDeb", "public static final int MAEMO=1,HARMATTAN=2;")
for name in ["Gp2xProgram", "MotoProgram"]:
    stub(ENGINE + ".gp2x." + name, """
    static File create(File card,java.util.Properties meta,File cache) throws IOException {
        return File.createTempFile("probe-", ".tmp", cache);
    }
""")
stub(ENGINE + ".gp2x.Gp2xLegacySaves", "static boolean prepareGame(Object... args){return false;}")
stub(ENGINE + ".gp2x.Gp2xPhoneSaves", """
    static boolean prepareNokia(Object... args) {return false;}
    static boolean prepareMotorola(Object... args) {return false;}
""")
for name in ["gp2x.Gp2xCore", "gp2x.NokiaCore", "moto.MotoCore"]:
    stub(ENGINE + "." + name, "", "extends " + ENGINE + ".gp2x.TestCore")
source, delimiter, _ = NOKIA.read_text().partition("final class NokiaCore {")
assert delimiter
file(ENGINE + ".gp2x.NokiaPlayer").write_text(source)

# Use the current delegation methods without compiling the game importer or UI.
activity = (GP_HOST / "Gp2xActivity.java").read_text()
methods = [s for s in activity.splitlines() if "protected boolean exited()" in s or "protected String error()" in s]
assert len(methods) == 2
player = (HERE / "PlayerHost.java").read_text().replace("// EXIT_METHODS", "\n".join(methods))
file(ENGINE + ".gp2x.PlayerHost").write_text(player)

sources = [
    *TARGETS, ZAURUS / "ZaurusActivity.java", *SRC.rglob("*.java"), HERE / "ExitProbe.java", HERE / "TestCore.java", HERE / "ProcessBuilder.java",
    ROOT / "tools/handheld-lifecycle-probe/LifecycleProbe.java",
    JAVA / "javax/microedition/lcdui/overlay/FpsCounter.java",
    BASE / "handheld/HandheldActivity.java", BASE / "handheld/NativeHandheldProcess.java",
    BASE / "input/ControllerInput.java", BASE / "input/ControllerZones.java", BASE / "input/VirtualAxes.java",
    BASE / "ui/NativeFrame.java", BASE / "ui/PictureScale.java",
    BASE / "catalog/DidjFat.java", BASE / "catalog/DidjPackage.java", BASE / "catalog/ZodiacMedia.java",
    DIDJ / "DidjFiles.java", DIDJ / "DidjRootfs.java", ZODIAC / "ZodiacLaunch.java", ZODIAC / "ZodiacCard.java",
    GP_HOST / "Gp2xPlayer.java", GP_HOST / "Gp2xPortable.java", MOTO,
]
subprocess.run(["javac", "-proc:none", "--release", "11", "-encoding", "UTF-8",
                "-d", OUT / "classes", *sources], check=True)
