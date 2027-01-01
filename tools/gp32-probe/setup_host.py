#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare isolated Java sources or contend for the GP32 lock from another process."""
import fcntl
from pathlib import Path
import runpy
import sys


def prepare(work):
    # Generate the existing file-URI support in a fresh scratch tree only.
    support = runpy.run_path(str(Path(__file__).resolve().parents[1] / "resource-probe/check.py"))
    support["HOSTS"].clear()
    (work / "src").mkdir()
    support["sources"](work)
    app = support["APP"]
    engine = support["ENGINE"]

    def source(name):
        return work / "src" / (name.replace(".", "/") + ".java")

    def stub(name, body):
        package, _, short = name.rpartition(".")
        file = source(name)
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(f"package {package};\nimport java.io.*;\npublic {body}\n", encoding="utf-8")

    def extend(name, code):
        file = source(name)
        file.write_text(file.read_text().rsplit("}", 1)[0] + code + "}\n")

    config = source(app + ".BuildConfig")
    flag = 'public static final boolean GP32_PORTABLE = !Boolean.getBoolean("legacy");'
    existing = "public static final boolean GP32_PORTABLE = false;"
    if existing in config.read_text():
        config.write_text(config.read_text().replace(existing, flag))
    else:
        extend(app + ".BuildConfig", flag)
    extend("android.content.Context", 'public File getFilesDir() { return new File(root.getParentFile(), "files"); }')
    extend(app + ".applist.GameArtwork", "public static void writeBitmap(Object... args) { throw new AssertionError(); }")
    extend(app + ".config.ProfileModel", "public int screenRotation;")
    stub(app + ".util.Gp32Preview", """class Gp32Preview {
        public interface Source { int previewRotation(); }
        public Gp32Preview(File dir, int warmup) {}
        public void offer(int[] pixels, int rotation) { throw new AssertionError(); }
    }""")
    stub(engine + ".storage.StoragePaths", """class StoragePaths {
        public static boolean online = true, moving;
        public static File library(android.content.Context c) { return c.root; }
        public static boolean available(android.content.Context c) { return online; }
        public static boolean moving(android.content.Context c) { return moving; }
    }""")
    stub("android.content.Intent", """class Intent {
        private final java.util.Map<String, Object> extras = new java.util.HashMap<>();
        public Intent setClassName(Context c, String s) { return this; }
        public Intent putExtra(String k, Object v) { extras.put(k, v); return this; }
        public String getStringExtra(String key) { return (String) extras.get(key); }
    }""")
    stub("android.graphics.Bitmap", """class Bitmap {
        public enum Config { ARGB_8888 }
        public static Bitmap createBitmap(Object... args) { throw new AssertionError(); }
        public void recycle() {}
    }""")
    stub("android.os.Bundle", "class Bundle {}")
    stub("android.R", "class R { public static class drawable { public static int ic_menu_save, ic_menu_revert; } }")
    stub("android.widget.Toast", """class Toast {
        public static int LENGTH_LONG, LENGTH_SHORT;
        public static Toast makeText(Object... args) { return new Toast(); }
        public void show() {}
    }""")
    stub(app + ".storage.StorageActivity",
         "class StorageActivity { public static boolean guard(Object host) { return false; } }")
    stub(app + ".config.Config", """class Config {
        public static File getConfigsDir() { return new File("config"); }
        public static String getAppDir() { throw new AssertionError(); }
    }""")
    stub(app + ".input.ControllerInput", "class ControllerInput { public interface Sink {} }")
    stub(app + ".input.GameMenuDialog", """class GameMenuDialog {
        public void action(String name, int icon, Runnable action) {}
        public boolean isShowing() { return false; }
        public void dismiss() {}
    }""")
    stub(app + ".handheld.LibretroKeys", """abstract class LibretroKeys
            implements ru.playsoftware.j2meloader.input.ControllerInput.Sink {
        protected abstract void button(int id, boolean down);
        public static void defaultMappings(Object profile) {}
    }""")
    stub(app + ".handheld.HandheldActivity", """abstract class HandheldActivity extends android.app.Activity {
        private static HandheldActivity active;
        private final android.content.Intent intent = new android.content.Intent();
        public boolean started, failed, reject;
        public android.content.Intent getIntent() { return intent; }
        public void onCreate(android.os.Bundle state) {}
        protected void prepareSession(File config) throws IOException {
            if (active != null && active != this) active.finish();
            active = this;
        }
        protected void sessionStarted(String title) { if (reject) stopCore(); else started = true; }
        public void finish() {
            if (active != this) return;
            active = null;
            if (started) stopCore();
            started = false;
        }
        protected void fail(String message) { failed = true; }
        public boolean isDestroyed() { return false; }
        public boolean isFinishing() { return false; }
        public void runOnUiThread(Runnable action) { throw new AssertionError(); }
        protected abstract void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu);
        protected abstract ru.playsoftware.j2meloader.input.ControllerInput.Sink keys();
        protected abstract void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile);
        protected abstract void setSpeed(int n);
        protected abstract void pauseCore(boolean paused);
        protected abstract void stopCore();
        protected abstract boolean frame(int[] pixels);
        protected int nativeDisplayRotation() { return 0; }
        protected int artworkWarmupFrames() { return 240; }
        protected boolean artworkReady() { return true; }
        protected abstract int width();
        protected abstract int height();
        protected abstract boolean exited();
    }""")
    stub(engine + ".gp32.Gp32Core", """class Gp32Core {
        static boolean startResult = true;
        static Runnable onStart = () -> {}, onStop = () -> {};
        static boolean start(String file, String saves) { onStart.run(); return startResult; }
        static void stop() { onStop.run(); }
        static boolean checkpoint(String path, boolean save) { throw new AssertionError(); }
        static void speed(int n) {}
        static void button(int id, boolean down) {}
        static void pause(boolean b) {}
        static boolean frame(int[] pixels) { return false; }
        static boolean exited() { return false; }
    }""")


def contender(path):
    with path.open("r+b") as file:
        try:
            fcntl.lockf(file, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            print("busy")
            return
        print("held", flush=True)
        sys.stdin.readline()  # Released on EOF from the parent, including a failed assertion.


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--lock":
        contender(Path(sys.argv[2]))
    elif len(sys.argv) == 2:
        prepare(Path(sys.argv[1]))
    else:
        raise SystemExit("usage: setup_host.py WORK | --lock FILE")
