#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run Didj setup with generated media and a headless Android fragment on a JDK."""
from pathlib import Path
import os
import runpy
from struct import pack_into
import subprocess
import tempfile
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
APP = "ru.playsoftware.j2meloader"
JAVA = ROOT / "app/src/main/java" / APP.replace(".", "/")
ENGINE = "io.github.eriark.abyssme.didj"
HOST = ROOT / "engines/didj/host" / ENGINE.replace(".", "/")


def root_image():
    """The same little-endian dirent, directory, link and file fields read by DidjRootfs."""
    data = bytearray()

    def node(kind, size, payload):
        length = size + len(payload)
        buf = bytearray((length + 3) & ~3)
        pack_into("<HHI", buf, 0, 0x1985, kind, length)
        buf[size:length] = payload
        return buf

    for parent, ino, name, mode, content in [
            (1, 2, b"lib", 0o040000, b""),
            (2, 3, b"libc.so.0", 0o120000, b"libfixture.so"),
            (2, 4, b"libfixture.so", 0o100000, b"generated")]:
        entry = node(0xe001, 40, name)
        pack_into("<III", entry, 12, parent, 1, ino)
        entry[28] = len(name)
        inode = node(0xe002, 68, content)
        pack_into("<III", inode, 12, ino, 1, mode)
        pack_into("<I", inode, 28, len(content))
        pack_into("<II", inode, 48, len(content), len(content))
        data.extend(entry + inode)
    return data


def os_image():
    """Nine sectors with the FAT16 fields and VFAT names used by the partition reader."""
    disk = bytearray(9 * 512)
    pack_into("<HBHBHHBH", disk, 11, 512, 1, 1, 1, 16, 9, 0xf8, 1)
    pack_into("<H", disk, 510, 0xaa55)

    def entry(sector, row, name, cluster, payload=b""):
        pos = sector * 512 + row * 32
        chunks = [name[i:i + 13] for i in range(0, len(name), 13)]
        for index in reversed(range(len(chunks))):
            disk[pos] = (index + 1) | (64 if index == len(chunks) - 1 else 0)
            disk[pos + 11] = 15
            for offset, char in zip((1, 3, 5, 7, 9, 14, 16, 18, 20, 22, 24, 28, 30), chunks[index]):
                disk[pos + offset] = ord(char)
            pos += 32
        disk[pos] = ord("X")
        disk[pos + 11] = 32 if payload else 16
        pack_into("<HI", disk, pos + 26, cluster, len(payload))
        pack_into("<H", disk, 512 + 2 * cluster, 0xffff)
        start = (cluster + 1) * 512
        disk[start:start + len(payload)] = payload

    entry(2, 0, "Base", 2)
    entry(3, 0, "Brio", 3)
    entry(3, 2, "lib", 4)
    entry(4, 0, "lib", 5)
    entry(5, 0, "libfixture.so.1", 6, b"partition-base")
    entry(6, 0, "libDisplayMPI.so", 7, b"partition-brio")
    return disk


def fixtures(work):
    def archive(name, entries):
        with ZipFile(work / name, "w") as output:
            for path, data in entries.items():
                output.writestr(path, data)

    def lfp(name, folder, entries, kind="System"):
        items = {"meta.inf": f"Device=Didj\nType={kind}\nName=Generated\n", **entries}
        archive(name + ".lfp", {folder + "/" + key: data for key, data in items.items()})

    lfp("card", "Test", {"App.so": b"\x7fELF"}, "Application")
    lfp("root", "LF1000", {"erootfs.jffs2": root_image()})
    lfp("brio", "Brio", {"lib/libDisplayMPI.so": "lfp-brio"})
    lfp("other", "Brio", {"lib/libDisplayMPI.so": "another-brio"})
    lfp("base", "lib", {"libfixture.so.1": "lfp-base"})
    lfp("fonts", "Fonts", {"test.txt": "font"})
    lfp("avatar", "Avatar1", {"test.txt": "avatar"}, "Avatar")
    lfp("bad-brio", "Brio", {"lib/libDisplayMPI.so": b""})
    lfp("bad-base", "lib", {})
    lfp("bad-root", "LF1000", {"erootfs.jffs2": bytes(128)})
    for name, marker in (("brio", b"lfp-brio"), ("root", b"generated")):
        damaged = bytearray((work / (name + ".lfp")).read_bytes())
        damaged[damaged.index(marker)] ^= 1
        (work / ("damaged-" + name + ".lfp")).write_bytes(damaged)
    parts = {"firmware/rootfs/lib/libc.so.0": "zip-root",
             "firmware/os/Base/Brio/lib/libDisplayMPI.so": "zip-brio"}
    archive("partial.zip", parts)
    archive("full.zip", {**parts, "firmware/os/Base/lib/libfixture.so.1": "zip-base",
                         "firmware/os/Data/Avatars/Avatar1/test.txt": "zip-avatar"})
    (work / "os.img").write_bytes(os_image())


def compile_probe(work):
    # Reuse the existing file-URI and fragment doubles. Compile the real SetupDialog.
    support = runpy.run_path(str(HERE.parent / "resource-probe/check.py"))
    support["HOSTS"].clear()
    support["HOSTS"]["didj"] = ("DidjLibrary", "DidjActivity")
    support["sources"](work)
    src = work / "src"
    (src / APP.replace(".", "/") / "applist/SetupDialog.java").unlink()
    context = src / "android/content/Context.java"
    context.write_text(context.read_text().rsplit("}", 1)[0] + """
        public Context getApplicationContext() { return this; }
        public File getCacheDir() { return new File("cache").getAbsoluteFile(); }
    }""")

    def stub(name, body):
        package, _, short = name.rpartition(".")
        path = src / name.replace(".", "/")
        path.parent.mkdir(parents=True, exist_ok=True)
        if short == "DialogFragment":
            body = body.replace("return String.valueOf(key);",
                                "return args.length == 1 ? String.valueOf(args[0]) : String.valueOf(key);")
        path.with_suffix(".java").write_text(f"package {package};\nimport java.io.*;\npublic {body}\n")

    runpy.run_path(str(HERE.parent / "nokiageos-probe/setup.py"))["dialog_stubs"](stub)
    stub("android.util.Log", """class Log {
        public static int cancelled;
        public static void w(String tag, String msg, Throwable t) {
            if (!"game-setup".equals(tag) || !"Library changed during setup".equals(t.getMessage()))
                throw new AssertionError(msg, t);
            cancelled++;
        }
        public static void d(Object... args) { throw new AssertionError(); }
    }""")
    stub("android.widget.Toast", """class Toast {
        public static int LENGTH_LONG, LENGTH_SHORT;
        public static Toast makeText(Object... args) { return new Toast(); }
        public void show() {}
    }""")
    files = [JAVA / (name + ".java") for name in (
        "catalog/ExternalLibrary", "catalog/SourceIdentity", "catalog/DidjPackage", "catalog/DidjFat",
        "handheld/ManagedGameLibrary", "handheld/CartridgeLibrary", "applist/AppItem", "applist/SetupDialog")]
    files.extend(HOST / ("Didj" + name + ".java") for name in ("Library", "Files", "Rootfs"))
    classes = work / "classes"
    classes.mkdir()
    jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else Path()
    limits = ["-Xmx160m", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC",
              "-XX:-UsePerfData", "-XX:TieredStopAtLevel=1", f"-Djava.io.tmpdir={work}"]
    subprocess.run([jdk / "javac", *("-J" + option for option in limits), "--release", "11",
                    "-proc:none", "-encoding", "UTF-8", "-classpath", classes, "-d", classes,
                    *sorted(src.rglob("*.java")), *files, HERE / "DidjSetupProbe.java"], check=True)
    subprocess.run([jdk / "java", *limits, "-ea", "-cp", classes, ENGINE + ".DidjSetupProbe"],
                   cwd=work, check=True)


if __name__ == "__main__":
    scratch = ROOT / "build/continuation-1229"
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="didj-setup-", dir=scratch) as tmp:
        fixtures(Path(tmp))
        compile_probe(Path(tmp))
