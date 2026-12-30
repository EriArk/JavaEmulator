#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""JDK-only launcher checks. Run from a cool host with the shared CPU lock."""

import argparse
from hashlib import sha256
import os
from pathlib import Path
import re
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
APP = "ru.playsoftware.j2meloader"
ENGINE = "io.github.eriark.abyssme"
JAVA = ROOT / "app/src/main/java/ru/playsoftware/j2meloader"
HOSTS = {
    "gnex": ("GnexLibrary", "GnexActivity"),
    "hiptop": ("HiptopLibrary", "HiptopActivity"),
    "exen": ("ExenLibrary", "ExenActivity"),
    "wqx": ("WqxLibrary", "WqxGameActivity"),
    "nspire": ("NspireLibrary", "NspireActivity"),
    "bbk": ("BbkLibrary", "BbkGameActivity"),
}


def sources(work, *, zaurus=False, hiptop_only=False, nspire_only=False, bbk_only=False):
    files = [HERE / "ResourceProbe.java", JAVA / "applist/AppItem.java",
             JAVA / "handheld/ManagedGameLibrary.java", JAVA / "handheld/CartridgeLibrary.java",
             ROOT / "engines/hiptop/host/HiptopResources.java"]
    catalog = JAVA / "catalog"
    files.extend(catalog / (name + ".java") for name in
                 ("ExternalLibrary", "SourceIdentity", "ExenPackage", "HiptopPackage"))

    def stub(name, body="", parent="", kind="class"):
        package, _, short = name.rpartition(".")
        path = work / "src" / package.replace(".", "/") / (short + ".java")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(f"""package {package};
import java.io.*;
import android.net.Uri;
public {kind} {short} {parent} {{
    {body}
}}
""", encoding="utf-8")
        files.append(path)

    hosts = {"hiptop": HOSTS["hiptop"]} if hiptop_only else dict(HOSTS)
    if hiptop_only:
        files = [p for p in files if p.stem not in ("CartridgeLibrary", "ExenPackage")]
    if nspire_only or bbk_only:
        name = "bbk" if bbk_only else "nspire"
        hosts = {name: HOSTS[name]}
        files = [p for p in files if p.stem not in ("HiptopResources", "HiptopPackage", "ExenPackage")]
    if "nspire" in hosts:
        files.append(catalog / "NspireDocument.java")
    if "bbk" in hosts:
        files.append(catalog / "BbkPackage.java")
    if zaurus:
        hosts["zaurus"] = ("ZaurusLibrary", "ZaurusActivity")
        files.extend(catalog / (name + ".java") for name in
                     ("LinuxPhoneDeb", "ZaurusMedia", "ZaurusDiskBackup"))
    for engine, (library, activity) in hosts.items():
        host = ROOT / "engines" / engine / "host"
        if engine in ("gnex", "zaurus"):
            host /= "io/github/eriark/abyssme/" + engine
        if engine == "zaurus":
            files.append(host / "ZaurusDisk.java")
        files.append(host / (library + ".java"))
        stub(f"{ENGINE}.{engine}.{activity}", parent="extends android.app.Activity")

    # Keep the real registry and dispatch. Only the selected providers are on this classpath.
    registry = (catalog / "ExternalLibrary.java").read_text(encoding="utf-8")
    flags = sorted(set(re.findall(r"BuildConfig\.(\w+)", registry)))
    enabled = {name.upper() + "_PROBE" for name in hosts}
    stub(APP + ".BuildConfig", "\n".join(
        f"public static final boolean {flag} = {str(flag in enabled).lower()};" for flag in flags))
    for name in sorted(set(re.findall(r"case (\w+)\.", registry))):
        if zaurus and name == "LinuxPhoneDeb":
            continue
        text = (catalog / (name + ".java")).read_text(encoding="utf-8")
        fields = re.findall(rf"case {name}\.(\w+):", registry)
        values = [re.search(rf"\b{field}\s*=\s*(\d+)\b", text)[1] for field in fields]
        stub(APP + ".catalog." + name, "\n".join(
            f"public static final int {field} = {value};" for field, value in zip(fields, values)))
    stub(ENGINE + ".exen.bridge.BuildConfig",
         'public static final boolean PORTABLE = Boolean.getBoolean("portable");')
    stub(ENGINE + ".storage.StoragePaths",
         "public static File library(android.content.Context c) { return c.root; }")

    # File URIs only. The dialog double stops at the handoff to setup.
    stub("android.content.Context", """
    public File root;
    public static final int MODE_PRIVATE = 0;
    private final java.util.Map<String, SharedPreferences> prefs = new java.util.HashMap<>();
    public SharedPreferences getSharedPreferences(String key, int mode) {
        return prefs.computeIfAbsent(key, k -> new SharedPreferences());
    }
    public ContentResolver getContentResolver() { return new ContentResolver(); }
    public String getPackageName() { return "probe"; }
    public String getString(int id) { throw new AssertionError(); }""")
    stub("android.content.SharedPreferences", """
    private final java.util.Map<String, Integer> map = new java.util.HashMap<>();
    public boolean contains(String key) { return map.containsKey(key); }
    public int getInt(String key, int value) { return map.getOrDefault(key, value); }
    public SharedPreferences edit() { return this; }
    public SharedPreferences putInt(String key, int value) { map.put(key, value); return this; }
    public void apply() {}""")
    stub("android.app.Activity", """
    public int starts;
    public void startActivity(android.content.Intent intent) { starts++; }""",
         "extends android.content.Context")
    stub("android.content.Intent", """
    public Intent setClassName(Context c, String name) { return this; }
    public Intent putExtra(String key, Object value) { return this; }""")
    stub("android.net.Uri", """
    private final File file;
    private Uri(File f) { file = f; }
    public static Uri fromFile(File f) { return new Uri(f); }
    public String getScheme() { return "file"; }
    public String getLastPathSegment() { return file.getName(); }
    public String getPath() { return file.getPath(); }
    public String toString() { return file.toURI().toString(); }
    public Uri normalizeScheme() { return this; }
    public static String encode(String s) { throw new AssertionError(); }
    public static Uri parse(String s) { throw new AssertionError(); }
    public Uri buildUpon() { throw new AssertionError(); }
    public Uri fragment(String s) { throw new AssertionError(); }
    public Uri build() { throw new AssertionError(); }
    public String getEncodedQuery() { throw new AssertionError(); }
    public String getAuthority() { throw new AssertionError(); }
    public java.util.List<String> getPathSegments() { throw new AssertionError(); }""")
    stub("android.provider.DocumentsContract",
         "public static Uri buildDocumentUri(String a, String b) { throw new AssertionError(); }")
    stub("android.provider.OpenableColumns", 'public static final String DISPLAY_NAME = "name";')
    stub("android.database.Cursor", """
    boolean moveToFirst(); String getString(int n); void close();""", "extends AutoCloseable", "interface")
    stub("android.content.ContentResolver", """
    public InputStream openInputStream(Uri uri) throws IOException { return new FileInputStream(uri.getPath()); }
    public android.database.Cursor query(Object... args) { throw new AssertionError(); }
    public ContentProviderClient acquireUnstableContentProviderClient(String authority) { return null; }""")
    stub("android.content.ContentProviderClient", """
    public void call(Object... args) throws android.os.RemoteException { throw new AssertionError(); }
    public void close() {}""", "implements AutoCloseable")
    stub("android.os.RemoteException", parent="extends Exception")
    stub("android.util.AtomicFile", """
    private final File file;
    public AtomicFile(File f) { file = f; }
    public FileInputStream openRead() throws IOException { return new FileInputStream(file); }
    public FileOutputStream startWrite() throws IOException { return new FileOutputStream(file); }
    public void finishWrite(FileOutputStream out) throws IOException { out.close(); }
    public void failWrite(FileOutputStream out) { throw new AssertionError(); }""")
    stub("android.util.Log", """
    public static void w(String tag, String msg, Throwable t) { throw new AssertionError(msg, t); }
    public static void d(Object... args) { throw new AssertionError(); }""")
    stub(APP + ".applist.SetupDialog", """
    public static boolean offer(android.app.Activity host, ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item game) {
        return game.missingSystemFile(host) != null;
    }""")
    stub(APP + ".applist.GameArtwork", """
    public static final String USER_COVER = "cover", USER_ICON = "icon";
    public static void extractArchive(Object... args) throws IOException { throw new AssertionError(); }""")
    stub(APP + ".R", """public static class string {
        public static int author, version, setup_wrong_system, platform_files_nspire = 1, transfer_restore_backup = 2;
    }""")
    stub(APP + ".config.Config", """
    public static String getAppDir() { throw new AssertionError(); }
    public static File getConfigsDir() { throw new AssertionError(); }""")
    stub(APP + ".config.ProfileModel")
    stub(APP + ".config.ProfilesManager", "public static ProfileModel loadGameConfig(File f) { throw new AssertionError(); }")
    stub(APP + ".config.GameSettingsPages", "public void display() {}")
    stub(APP + ".config.SharedProfiles", "public static void bindControls(Object... args) {}")
    stub(APP + ".input.PlatformControls", "public static Object forEngine(String name) { throw new AssertionError(); }")
    stub(APP + ".handheld.LibretroKeys", "public static void defaultMappings(Object p) {}")
    stub("androidx.room.Entity", "String tableName(); Index[] indices();", kind="@interface")
    stub("androidx.room.Index", "String[] value(); boolean unique();", kind="@interface")
    stub("androidx.room.PrimaryKey", "boolean autoGenerate();", kind="@interface")
    stub(APP + ".util.IOUtils", "public static byte[] toByteArray(InputStream in) throws IOException { return in.readAllBytes(); }")
    stub("org.json.JSONException", parent="extends Exception")
    # Only the compact v1 manifest emitted by ResourceProbe, with plain ASCII paths.
    stub("org.json.JSONObject", r"""
    private final JSONArray files;
    public JSONObject(String s) throws JSONException {
        String prefix = "{\"version\":1,\"files\":[\"";
        if (!s.startsWith(prefix) || !s.endsWith("\"]}")) throw new JSONException();
        files = new JSONArray(s.substring(prefix.length(), s.length() - 3).split("\",\""));
    }
    public int getInt(String s) { if (!s.equals("version")) throw new AssertionError(); return 1; }
    public JSONArray getJSONArray(String s) { if (!s.equals("files")) throw new AssertionError(); return files; }""")
    stub("org.json.JSONArray", """
    private final String[] paths;
    public JSONArray() { this(new String[0]); }
    JSONArray(String[] paths) { this.paths = paths; }
    public int length() { return paths.length; }
    public String getString(int i) { return paths[i]; }""")
    return files


def check(work, *, hiptop_only=False, nspire_only=False, bbk_only=False):
    files = sources(work, hiptop_only=hiptop_only, nspire_only=nspire_only, bbk_only=bbk_only)
    digest = sha256()
    for path in files:
        if work not in path.parents:
            digest.update(path.read_bytes())
    print("Java source SHA-256 in compile order", digest.hexdigest(), flush=True)
    classes = work / "classes"
    classes.mkdir()
    jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else Path()
    limits = ["-Xmx160m", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-XX:-UsePerfData",
              "-XX:TieredStopAtLevel=1", f"-Djava.io.tmpdir={work}"]
    subprocess.run([jdk / "javac", *("-J" + option for option in limits), "--release", "11",
                    "-proc:none", "-encoding", "UTF-8", "-classpath", classes, "-d", classes, *files],
                   check=True)
    if hiptop_only or nspire_only or bbk_only:
        name = "bbk" if bbk_only else "nspire" if nspire_only else "hiptop"
        subprocess.run([jdk / "java", *limits, "-ea", "-cp", classes,
                        "ResourceProbe", work / name, "--" + name], check=True)
        return
    for mode in ("false", "true"):
        subprocess.run([jdk / "java", *limits, "-ea", "-Dportable=" + mode, "-cp", classes,
                        "ResourceProbe", work / mode], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    focus = parser.add_mutually_exclusive_group()
    focus.add_argument("--hiptop", action="store_true", help="only compile and check the Hiptop provider")
    focus.add_argument("--nspire", action="store_true", help="only compile and check the TI-Nspire provider")
    focus.add_argument("--bbk", action="store_true", help="only compile and check the BBK A-Series provider")
    args = parser.parse_args()
    scratch = ROOT / "build/continuation-1229"
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="resource-probe-", dir=scratch) as tmp:
        check(Path(tmp), hiptop_only=args.hiptop, nspire_only=args.nspire, bbk_only=args.bbk)
