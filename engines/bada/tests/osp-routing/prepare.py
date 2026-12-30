# SPDX-License-Identifier: GPL-3.0-only
"""Prepare only host Java sources and a javac response file in a fresh scratch tree."""
from pathlib import Path
import runpy
from shutil import copyfile
import sys
from unittest.mock import patch

here = Path(__file__).resolve().parent
root = here.parents[3]
work = Path(sys.argv[1]).resolve()
# The lifecycle probe derives its output tree from __file__. Run its stub
# generator in scratch and skip its own unrelated compilation and tests.
helper = Path("tools/handheld-lifecycle-probe/compile.py")
(work / helper.parent).mkdir(parents=True)
copyfile(root / helper, work / helper)
with patch("subprocess.run"):
    shared = runpy.run_path(str(work / helper))
stub, path, out = shared["stub"], shared["path"], shared["OUT"]
app = shared["APP"]
bada = "io.github.eriark.abyssme.bada"

def extend(name, body):
    file = out / "src" / path(name)
    head, end = file.read_text().rsplit("}", 1)
    file.write_text(head + body + "}" + end)

extend("android.app.Activity", "public void runOnUiThread(Runnable r){r.run();}")
extend("android.util.Log", """
    public static void d(String t,String s){}
    public static void e(String t,String s,Throwable e){throw new AssertionError(e);}
""")
extend("javax.microedition.lcdui.Canvas", "public static final int KEY_FIRE=-5;")
extend(shared["INPUT"] + ".GameMenuDialog", "public void action(String s,int i,Runnable r){}")
stub("android.R", """
    public static class drawable {public static int ic_menu_edit;}
    public static class string {public static int cancel;}
""")
stub("android.text.InputFilter", "public static class LengthFilter extends InputFilter {public LengthFilter(int n){}}")
stub("android.widget.EditText", """
    public EditText(Context c){super(c);}
    public void setSingleLine(boolean b){}
    public void setHint(String s){}
    public void setFilters(android.text.InputFilter[] f){}
""", "extends TextView")
stub("android.app.AlertDialog", """
    public static class Builder {
        public Builder(Context c){}
        public Builder setTitle(String s){return this;}
        public Builder setView(View v){return this;}
        public Builder setPositiveButton(String s,BiConsumer<Object,Integer> f){return this;}
        public Builder setNegativeButton(int i,Object o){return this;}
        public void show(){}
    }
""")
stub(app + ".storage.StorageActivity", "public static boolean guard(Context c){throw new AssertionError();}")
stub(app + ".config.Config", "public static String getConfigsDir(){throw new AssertionError();}")
stub(bada + ".bridge.BuildConfig", "public static final boolean HAS_OSP=true,HAS_MARMALADE=false;")
stub(bada + ".BadaLibrary", """
    public java.io.File directory(Context c,String id){throw new AssertionError();}
    public static java.util.Properties details(java.io.File f){throw new AssertionError();}
""")
stub(bada + ".BadaRuntime", """
    public static java.io.File prepare(Context c){throw new AssertionError();}
    public static java.io.File newSession(Context c,boolean... b){throw new AssertionError();}
    public static Process start(Object... args){throw new AssertionError();}
    public static void remove(java.io.File f){throw new AssertionError();}
""")
host = root / "engines/bada/host"
size, = (s for s in (host / "OspArchive.java").read_text().splitlines() if "static final int WIDTH =" in s)
stub(bada + ".OspArchive", size + """
    public static boolean nativeGame(java.util.Properties p){throw new AssertionError();}
    public static java.io.File stage(java.io.File f,java.io.File t){throw new AssertionError();}
""")
probe = copyfile(here / "RoutingProbe.java.in", work / "RoutingProbe.java")
java = root / "app/src/main/java"
sources = [probe, *(host / f"{n}.java" for n in ("OspActivity", "BadaActivity", "OspCore", "OspPlayer"))]
sources += [java / path(name) for name in (
    app + ".handheld.HandheldActivity", app + ".handheld.HandheldScreen",
    app + ".input.ControllerInput", app + ".input.ControllerZones", app + ".input.VirtualAxes",
    app + ".ui.NativeFrame", app + ".ui.PictureScale", "javax.microedition.lcdui.overlay.FpsCounter")]
(work / "sources").write_text("".join(f'"{s}"\n' for s in [*sources, *sorted((out / "src").rglob("*.java"))]))
