#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compile the Communicator Play, target import and extracted-backup paths on the JDK."""
from pathlib import Path
import json
import runpy
import subprocess
import sys
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
APP = 'ru.playsoftware.j2meloader'
JAVA = ROOT / 'app/src/main/java' / APP.replace('.', '/')
ENGINE = 'io.github.eriark.abyssme.nokiageos'
HOST = ROOT / 'engines/nokiageos/host' / ENGINE.replace('.', '/')


def compile_probe(work):
    # Reuse only the generated support classes. Compile the actual registry, dialog and card.
    support = runpy.run_path(str(HERE.parent / 'resource-probe/check.py'))
    support['HOSTS'].clear()
    support['HOSTS']['nokiageos'] = ('GeosLibrary', 'GeosActivity')
    support['sources'](work)
    src = work / 'src'

    def stub(name, body):
        package, _, short = name.rpartition('.')
        path = src / package.replace('.', '/') / (short + '.java')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(f'package {package};\nimport java.io.*;\npublic {body}\n', encoding='utf-8')

    (src / APP.replace('.', '/') / 'applist/SetupDialog.java').unlink()
    hint = ET.parse(ROOT / 'app/src/main/res/values/nokiageos.xml').find(
        ".//string[@name='platform_files_nokiageos']").text
    stub(ENGINE + '.bridge.BuildConfig', '''class BuildConfig {
        public static final boolean PORTABLE = !Boolean.getBoolean("geos.private");
    }''')
    stub('android.content.Context', '''class Context {
        public File root;
        public String nativeLibraryDir = new File("bin").getAbsolutePath();
        public static final int MODE_PRIVATE = 0;
        private final SharedPreferences prefs = new SharedPreferences();
        public SharedPreferences getSharedPreferences(String s, int mode) { return prefs; }
        public ContentResolver getContentResolver() { return new ContentResolver(); }
        public Context getApplicationContext() { return this; }
        public Context getApplicationInfo() { return this; }
        public Context getAssets() { return this; }
        public File getCacheDir() { return new File("."); }
        public InputStream open(String s) throws IOException { return new FileInputStream(new File("assets", s)); }
        public String getString(int id) {
            if (id != ru.playsoftware.j2meloader.R.string.platform_files_nokiageos) throw new AssertionError();
            return ''' + json.dumps(hint) + ''';
        }
    }''')
    prefs = src / 'android/content/SharedPreferences.java'
    prefs.write_text(prefs.read_text().rsplit('}', 1)[0] +
                     'public String getString(String s, String fallback) { return fallback; } }\n')
    stub('android.os.SystemClock', '''class SystemClock {
        public static long uptimeMillis() { throw new AssertionError(); }
    }''')
    stub(APP + '.catalog.LibraryArchive', '''class LibraryArchive {
        static void remove(File f) throws IOException {
            if (f.isDirectory()) for (File child : f.listFiles()) remove(child);
            java.nio.file.Files.deleteIfExists(f.toPath());
        }
    }''')
    stub(APP + '.catalog.ExtractedBackup', '''class ExtractedBackup {
        public static void restore(File from, File to) throws IOException {
            for (HandheldBackup card : HandheldBackup.list(from))
                card.restore(to, new java.util.concurrent.atomic.AtomicBoolean());
        }
    }''')
    dialog_stubs(stub)
    files = [JAVA / f'{name}.java' for name in (
        'catalog/SourceIdentity', 'catalog/ExternalLibrary', 'catalog/GeosPackage',
        'catalog/HandheldBackup', 'handheld/ManagedGameLibrary', 'applist/AppItem', 'applist/SetupDialog')]
    files.extend(HOST / f'Geos{name}.java' for name in ('Library', 'Disk', 'Fat16', 'Portable', 'Session'))
    classes = work / 'classes'
    classes.mkdir()
    subprocess.run(['javac', '--release', '11', '-proc:none', '-encoding', 'UTF-8',
                    '-classpath', classes, '-d', classes, *sorted(src.rglob('*.java')), *files,
                    HERE / 'GeosSetupProbe.java'], check=True)


def dialog_stubs(stub):
    # Drive the real offer, file callback, Job and resumeGame with a headless fragment.
    stub(APP + '.R', '''class R {
        public static class string {
            public static int platform_files_nokiageos = 1, platform_install_system = 2, author, version,
                setup_wrong_system, setup_installing, setup_stop, native_queue_completed_counts,
                setup_install_error, setup_interrupted, platform_files_added, library_play, game_try_in_game,
                setup_need, recovery_files, setup_retry, helper_launch_failed;
        }
        public static class drawable { public static int ic_setting_folder; }
    }''')
    stub('android.R', '''class R {
        public static class string { public static int cancel; }
        public static class drawable { public static int ic_popup_sync, ic_menu_close_clear_cancel, ic_media_play; }
    }''')
    stub('android.os.Bundle', '''class Bundle {
        private final java.util.Map<String,Object> data = new java.util.HashMap<>();
        public void putString(String k, String v) { data.put(k,v); }
        public void putBoolean(String k, boolean v) { data.put(k,v); }
        public void putInt(String k, int v) { data.put(k,v); }
        public String getString(String k) { return (String)data.get(k); }
        public boolean getBoolean(String k) { return (boolean)data.get(k); }
        public int getInt(String k) { return (int)data.get(k); }
    }''')
    stub('android.app.Dialog', 'class Dialog {}')
    stub('android.widget.Toast', '''class Toast {
        public static int LENGTH_LONG, LENGTH_SHORT;
        public static Toast makeText(Object... args) { throw new AssertionError(); }
        public void show() {}
    }''')
    stub('android.text.TextUtils', '''class TextUtils {
        public static String join(String s, java.util.List<String> values) { return String.join(s, values); }
    }''')
    stub('androidx.activity.result.contract.ActivityResultContracts',
         'class ActivityResultContracts { public static class OpenMultipleDocuments {} }')
    stub('androidx.activity.result.ActivityResultLauncher', '''abstract class ActivityResultLauncher<T> {
        public abstract void launch(T input);
    }''')
    stub('androidx.lifecycle.ViewModel', '''class ViewModel {
        protected void onCleared() {}
        public void clear() { onCleared(); }
    }''')
    stub('androidx.lifecycle.ViewModelProvider', '''class ViewModelProvider {
        private final androidx.fragment.app.DialogFragment dialog;
        public ViewModelProvider(androidx.fragment.app.DialogFragment d) { dialog = d; }
        public <T extends ViewModel> T get(Class<T> type) {
            try { T job = type.getConstructor().newInstance(); dialog.job = job; return job; }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
    }''')
    stub('androidx.lifecycle.MutableLiveData', '''class MutableLiveData<T> {
        private java.util.function.Consumer<T> observer;
        public static final java.util.concurrent.BlockingQueue<Runnable> events =
            new java.util.concurrent.LinkedBlockingQueue<>();
        public void observe(Object host, java.util.function.Consumer<T> fn) { observer = fn; }
        public void setValue(T v) { observer.accept(v); }
        public void postValue(T v) { events.add(() -> observer.accept(v)); }
    }''')
    stub('androidx.fragment.app.FragmentActivity', '''class FragmentActivity extends android.app.Activity {
        private final FragmentManager manager = new FragmentManager(this);
        public FragmentManager getSupportFragmentManager() { return manager; }
    }''')
    stub('androidx.fragment.app.FragmentManager', '''class FragmentManager {
        public DialogFragment current;
        final FragmentActivity owner;
        FragmentManager(FragmentActivity owner) { this.owner = owner; }
        public DialogFragment findFragmentByTag(String tag) { return current; }
        public boolean isStateSaved() { return false; }
        public void setFragmentResult(Object... args) {}
    }''')
    stub('androidx.fragment.app.DialogFragment', '''class DialogFragment {
        public androidx.lifecycle.ViewModel job;
        private android.os.Bundle args;
        private FragmentManager manager;
        private android.app.Dialog dialog;
        public android.net.Uri picked;
        public androidx.activity.result.ActivityResultLauncher<String[]> registerForActivityResult(
                Object contract, java.util.function.Consumer<java.util.List<android.net.Uri>> callback) {
            return new androidx.activity.result.ActivityResultLauncher<String[]>() {
                public void launch(String[] input) { callback.accept(java.util.List.of(picked)); }
            };
        }
        public void show(FragmentManager m, String tag) {
            manager = m; m.current = this; onCreate(null); dialog = onCreateDialog(null); onResume();
        }
        public void setArguments(android.os.Bundle a) { args = a; }
        public android.os.Bundle requireArguments() { return args; }
        public void setCancelable(boolean value) {}
        public FragmentManager getParentFragmentManager() { return manager; }
        public FragmentActivity requireActivity() { return manager.owner; }
        public android.content.Context requireContext() { return manager.owner; }
        public void onCreate(android.os.Bundle state) {}
        public android.app.Dialog onCreateDialog(android.os.Bundle state) { throw new AssertionError(); }
        public android.app.Dialog requireDialog() { return dialog; }
        public void onResume() {}
        public boolean isResumed() { return manager.current == this; }
        public String getString(int key, Object... args) { return String.valueOf(key); }
        public void dismiss() { manager.current = null; job.clear(); }
    }''')
    stub(APP + '.input.GameMenuDialog', '''class GameMenuDialog extends android.app.Dialog {
        public Runnable install;
        public final java.util.List<String> messages = new java.util.ArrayList<>();
        public GameMenuDialog(Object... args) {}
        public void useEdgePanel() {}
        public void page(String title) { install = null; messages.clear(); }
        public void message(String text) { messages.add(text); }
        public void action(String text, int image, Runnable task) {
            if (text.equals(String.valueOf(ru.playsoftware.j2meloader.R.string.platform_install_system))) install = task;
        }
        public void setBackAction(Runnable action) {}
    }''')
    stub(APP + '.applist.LibraryQuery', 'class LibraryQuery { static final String[] PLATFORMS = new String[91]; }')
    stub(APP + '.applist.AppsListFragment', 'class AppsListFragment { static int systemFilesHint(int id) { throw new AssertionError(); } }')
    stub(APP + '.applist.SetupReport', 'class SetupReport { static void add(Object... args) {} }')
    stub(APP + '.catalog.HandheldFormat', '''class HandheldFormat {
        public static void remember(Object... args) { throw new AssertionError(); }
        public static String name(Object c, android.net.Uri uri) { return uri.getPath(); }
    }''')
    stub(APP + '.config.ProfileModel', 'class ProfileModel { public File dir; }')
    stub(APP + '.config.ProfilesManager', '''class ProfilesManager {
        public static ProfileModel copy(ProfileModel p) { throw new AssertionError(); }
        public static ProfileModel loadGameConfig(File f) { throw new AssertionError(); }
    }''')
    stub(APP + '.config.SettingsTrial',
         'class SettingsTrial { public static void launch(ProfileModel p, Runnable start) { throw new AssertionError(); } }')


if __name__ == '__main__':
    compile_probe(Path(sys.argv[1]).resolve())
