#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the Newton installer, Play setup and player picker with generated data."""
import json
import os
from pathlib import Path
import runpy
from struct import pack_into
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from zipfile import ZIP_DEFLATED, ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
APP = "ru.playsoftware.j2meloader"
JAVA = ROOT / "app/src/main/java" / APP.replace(".", "/")
ENGINE = "io.github.eriark.abyssme.newton"
HOST = ROOT / "engines/newton/host" / ENGINE.replace(".", "/")
SIZE = 8 * 1024 * 1024


def fixtures(work):
    (work / "cache").mkdir()
    with ZipFile(work / "games.zip", "w") as archive:
        for index, title in enumerate(("First", "Second")):
            name = title.encode("utf-16be")
            data = bytearray(52 + len(name))
            data[:8] = f"package{index}".encode()
            pack_into(">HI", data, 26, len(name), len(data))
            pack_into(">I", data, 44, len(data))
            data[52:] = name
            (work / (title + ".pkg")).write_bytes(data)
            archive.writestr(title + ".pkg", data)

    for name, head, size in (("a", b"\xeaA", SIZE), ("b", b"\xeaB", SIZE), ("c", b"\xeaC", SIZE),
                             ("short", b"\xea", SIZE - 1), ("long", b"\xea", SIZE + 1),
                             ("header", b"\x00", SIZE)):
        with (work / (name + ".bin")).open("wb") as output:
            output.write(head)
            output.truncate(size)
    with ZipFile(work / "collection.ZIP", "w", ZIP_DEFLATED, compresslevel=1) as archive:
        for name, entry in (("c", "eMate"), ("b", "2000"), ("a", "2100")):
            archive.write(work / (name + ".bin"), entry + ".rom")
    with ZipFile(work / "damaged.zip", "w") as archive:
        archive.write(work / "c.bin", "2100.rom")
    with (work / "damaged.zip").open("r+b") as damaged:
        damaged.seek(4096)
        damaged.write(b"x")  # Change a stored byte without changing the ZIP CRC.


def compile_probe(work):
    support = runpy.run_path(str(HERE.parent / "resource-probe/check.py"))
    support["HOSTS"].clear()
    support["HOSTS"]["newton"] = ("NewtonLibrary", "NewtonActivity")
    support["sources"](work)
    src = work / "src"

    def source(name):
        return (src / name.replace(".", "/")).with_suffix(".java")

    def stub(name, body):
        path = source(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        package = name.rsplit(".", 1)[0]
        path.write_text(f"package {package};\nimport java.io.*;\npublic {body}\n")

    def replace(name, old, new):
        path = source(name)
        text = path.read_text()
        assert old in text, name
        path.write_text(text.replace(old, new))

    runpy.run_path(str(HERE.parent / "nokiageos-probe/setup.py"))["dialog_stubs"](stub)
    source(APP + ".applist.SetupDialog").unlink()
    source(ENGINE + ".NewtonActivity").unlink()
    replace("androidx.fragment.app.DialogFragment", "java.util.List.of(picked)",
            "picked == null ? java.util.List.of() : java.util.List.of(picked)")
    replace("androidx.fragment.app.DialogFragment", "return String.valueOf(key);",
            "return args.length == 1 ? String.valueOf(args[0]) : String.valueOf(key);")
    replace(APP + ".input.GameMenuDialog", "public Runnable install;", "public Runnable install, back, firmware;")
    replace(APP + ".input.GameMenuDialog", "public void setBackAction(Runnable action) {}",
            "public void setBackAction(Runnable action) { back = action; } public void dismiss() {}")
    replace(APP + ".input.GameMenuDialog", "install = task;", '''install = task;
            if (text.equals("Newton firmware")) firmware = task;''')
    replace(APP + ".R", "platform_files_nokiageos", "platform_files_newton")
    strings = ET.parse(ROOT / "app/src/main/res/values/library_ui_strings.xml")
    hint = strings.find("./string[@name='platform_files_newton']").text
    replace("android.content.Context", "private final java.util.Map", "private static final java.util.Map")
    replace("android.content.Context", "public String getString(int id) { throw new AssertionError(); }", f"""
        public static final int MODE_MULTI_PROCESS = 4;
        public Context getApplicationContext() {{ return this; }}
        public File getCacheDir() {{ return new File("cache").getAbsoluteFile(); }}
        public String getString(int id) {{
            if (id == {APP}.R.string.platform_files_newton) return {json.dumps(hint)};
            throw new AssertionError(id);
        }}""")
    stub("android.content.SharedPreferences", """class SharedPreferences {
        private final java.util.Map<String,Object> map = new java.util.HashMap<>();
        public boolean contains(String k) { return map.containsKey(k); }
        public String getString(String k, String v) { return (String) map.getOrDefault(k, v); }
        public int getInt(String k, int v) { return (int) map.getOrDefault(k, v); }
        public SharedPreferences edit() { return this; }
        public SharedPreferences putInt(String k, int v) { map.put(k,v); return this; }
        public SharedPreferences putString(String k, String v) { map.put(k,v); return this; }
        public SharedPreferences remove(String k) { map.remove(k); return this; }
        public void apply() {}
        public boolean commit() { return true; }
    }""")
    replace("android.net.Uri", "public static String encode(String s) { throw new AssertionError(); }",
            'public static String encode(String s) { assert s.matches("[A-Za-z.]+"); return s; }')
    stub("android.util.Log", """class Log {
        public static int cancelled;
        public static void w(String tag, String msg, Throwable t) {
            if (!"game-setup".equals(tag) || !"Library changed during setup".equals(t.getMessage()))
                throw new AssertionError(msg, t);
            cancelled++;
        }
        public static void d(Object... args) { throw new AssertionError(); }
    }""")
    runpy.run_path(str(HERE / "activity.py"))["activity_stubs"](stub, replace, APP, ENGINE)
    files = [JAVA / (name + ".java") for name in (
        "catalog/ExternalLibrary", "catalog/SourceIdentity", "catalog/NewtonPackage",
        "handheld/ManagedGameLibrary", "handheld/CartridgeLibrary", "applist/AppItem", "applist/SetupDialog")]
    files.extend([HOST / "NewtonLibrary.java", HOST / "NewtonActivity.java", HERE / "NewtonSetupProbe.java"])
    classes = work / "classes"
    classes.mkdir()
    jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else Path()
    limits = ["-Xmx160m", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC",
              "-XX:-UsePerfData", "-XX:TieredStopAtLevel=1", f"-Djava.io.tmpdir={work}"]
    subprocess.run([jdk / "javac", *("-J" + option for option in limits), "--release", "11",
                    "-proc:none", "-encoding", "UTF-8", "-classpath", classes, "-d", classes,
                    *sorted(src.rglob("*.java")), *files], check=True)
    subprocess.run([jdk / "java", *limits, "-ea", "-cp", classes, ENGINE + ".NewtonSetupProbe"],
                   cwd=work, check=True)


if __name__ == "__main__":
    scratch = ROOT / "build/continuation-1229"
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="newton-setup-", dir=scratch) as tmp:
        fixtures(Path(tmp))
        compile_probe(Path(tmp))
