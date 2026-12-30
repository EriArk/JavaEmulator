# SPDX-License-Identifier: GPL-3.0-only
"""Android stand-ins for NewtonActivity. Stop at the native open arguments."""


def activity_stubs(stub, replace, app, engine):
    replace("android.R", "ic_popup_sync,", "ic_menu_agenda, ic_input_add, ic_menu_manage, ic_popup_sync,")
    replace(app + ".config.Config", "getConfigsDir() { throw new AssertionError(); }",
            'getConfigsDir() { return new File("config"); }')
    stub("android.content.Intent", """class Intent {
        public static final String ACTION_OPEN_DOCUMENT = "open", CATEGORY_OPENABLE = "openable";
        public String target;
        public android.net.Uri data;
        public final java.util.Map<String,Object> extras = new java.util.HashMap<>();
        public Intent() {}
        public Intent(String action) { assert action.equals(ACTION_OPEN_DOCUMENT); }
        public Intent setClassName(Context c, String name) { target = name; return this; }
        public Intent putExtra(String key, Object value) { extras.put(key,value); return this; }
        public Intent setType(String type) { return this; }
        public Intent addCategory(String category) { return this; }
        public String getStringExtra(String name) { return (String) extras.get(name); }
        public android.net.Uri getData() { return data; }
    }""")
    stub("android.app.Activity", """class Activity extends android.content.Context {
        public static final int RESULT_OK = -1;
        public int starts, request, recreations;
        public boolean finished;
        public android.content.Intent intent;
        public android.content.Intent getIntent() { return intent; }
        public void startActivity(android.content.Intent i) { starts++; intent = i; }
        public void startActivityForResult(android.content.Intent i, int code) { request = code; }
        public void finish() { finished = true; }
        public boolean isFinishing() { return finished; }
        public boolean isDestroyed() { return false; }
        public void recreate() { recreations++; }
        public void setContentView(Object view) {}
        public void onCreate(android.os.Bundle state) {}
        public void onPause() {}
        protected void onSaveInstanceState(android.os.Bundle state) {}
        protected void onActivityResult(int req, int res, android.content.Intent data) {}
        public void runOnUiThread(Runnable task) { androidx.lifecycle.MutableLiveData.events.add(task); }
    }""")
    stub("android.app.AlertDialog", """class AlertDialog {
        public static Builder shown;
        public interface Click { void click(Object dialog, int item); }
        public static class Builder {
            public String[] labels;
            public Click items, positive, negative;
            public java.util.function.Consumer<Object> cancel;
            public Builder(Activity activity) {}
            public Builder setTitle(String title) { return this; }
            public Builder setMessage(String text) { return this; }
            public Builder setItems(String[] names, Click fn) { labels = names; items = fn; return this; }
            public Builder setPositiveButton(String text, Click fn) { positive = fn; return this; }
            public Builder setNegativeButton(String text, Click fn) { negative = fn; return this; }
            public Builder setOnCancelListener(java.util.function.Consumer<Object> fn) { cancel = fn; return this; }
            public void show() { shown = this; }
        }
    }""")
    stub(app + ".input.ControllerInput", """class ControllerInput {
        public interface Sink { void press(int key); void release(int key); void repeat(int key); }
    }""")
    stub(app + ".storage.StorageActivity",
         "class StorageActivity { public static boolean guard(Object c) { return false; } }")
    stub(app + ".handheld.HandheldActivity", f"""abstract class HandheldActivity extends android.app.Activity {{
        public File config;
        public boolean started;
        protected void prepareSession(File file) {{ config = file; }}
        protected void sessionStarted(String title) {{ started = true; }}
        protected void fail(String error) {{ throw new AssertionError(error); }}
        protected abstract int width();
        protected abstract int height();
        protected abstract boolean frame(int[] pixels);
        protected abstract boolean usesStylus();
        protected abstract boolean directTouchFirst();
        protected abstract void stylus(float x, float y, boolean down);
        protected abstract {app}.input.ControllerInput.Sink keys();
        protected abstract void more({app}.input.GameMenuDialog menu);
        protected abstract void pauseCore(boolean paused);
        protected abstract void stopCore();
        protected abstract boolean supportsFastForward();
        protected abstract void setSpeed(int percent);
        protected abstract boolean exited();
        protected abstract boolean autoSavesOnExit();
    }}""")
    stub(engine + ".NewtonGuest", """class NewtonGuest {
        static String image, data, game;
        static int opens, closes;
        static long open(String rom, String dir, String pkg) throws IOException {
            assert opens == closes;
            image = rom; data = dir; game = pkg;
            return ++opens;
        }
        static void close(long h) { assert h == opens; closes++; }
        static void save(long h) throws IOException { assert h == opens; }
        static void run(long h, boolean b) { throw new AssertionError(); }
        static boolean frame(long h, int[] p) { throw new AssertionError(); }
        static int audio(long h, short[] s) { throw new AssertionError(); }
        static void pen(long h, int x, int y, boolean b) { throw new AssertionError(); }
        static void key(long h, int code, boolean b) { throw new AssertionError(); }
        static void install(long h) { throw new AssertionError(); }
    }""")
    stub("android.widget.Toast", """class Toast {
        public static int LENGTH_LONG, LENGTH_SHORT;
        public static Toast makeText(Object... args) { return new Toast(); }
        public void show() {}
    }""")
    stub("android.widget.ProgressBar", "class ProgressBar { public ProgressBar(Object c) {} }")
    stub("android.os.Looper", "class Looper { public static Looper getMainLooper() { return new Looper(); } }")
    stub("android.os.Handler", """class Handler {
        public Handler(Looper looper) {}
        public void postDelayed(Runnable task, long ms) { throw new AssertionError(); }
        public void removeCallbacksAndMessages(Object token) {}
    }""")
    stub("javax.microedition.lcdui.Canvas", """class Canvas {
        public static final int KEY_LEFT=1, KEY_RIGHT=2, KEY_UP=3, KEY_DOWN=4,
            KEY_SOFT_LEFT=5, KEY_SOFT_RIGHT=6, KEY_FIRE=7;
    }""")
    for name, fields, setters in [
            ("AudioAttributes", "USAGE_GAME, CONTENT_TYPE_MUSIC", ["Usage", "ContentType"]),
            ("AudioFormat", "CHANNEL_OUT_MONO, ENCODING_PCM_16BIT", ["SampleRate", "ChannelMask", "Encoding"]),
            ("AudioTrack", "MODE_STREAM, PLAYSTATE_PLAYING, WRITE_BLOCKING",
             ["AudioAttributes", "AudioFormat", "BufferSizeInBytes", "TransferMode"])]:
        methods = "".join("public Builder set" + s + "(Object o) { return this; }" for s in setters)
        track = "" if name != "AudioTrack" else """
            public static int getMinBufferSize(int r, int c, int e) { return 4096; }
            public int getPlayState() { return -1; }
            public void pause() {}
            public void flush() {}
            public void play() { throw new AssertionError(); }
            public int write(short[] s, int o, int n, int mode) { throw new AssertionError(); }
            public void release() {}
        """
        stub("android.media." + name, f"""class {name} {{
            public static int {fields};
            public static class Builder {{ {methods} public {name} build() {{ return new {name}(); }} }}
            {track}
        }}""")
