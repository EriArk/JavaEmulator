#!/usr/bin/env python3
"""Prepare an ARM64 debug runtime from a patched OpoLua tree and matching Qt inputs."""
import argparse
import concurrent.futures
import os
from pathlib import Path
import shutil
import subprocess

parser = argparse.ArgumentParser(description=__doc__)
for name in ("opolua", "qt-android", "qt-host-tools", "minimal", "ndk", "generated", "output"):
    parser.add_argument("--" + name, type=Path, required=True)
args = parser.parse_args()
project = Path(__file__).resolve().parent
qt = args.qt_android.resolve()
generated = args.generated.resolve()
output = args.output.resolve()
objects = output / "objects"
objects.mkdir(parents=True, exist_ok=True)
qt_src = args.opolua.resolve() / "qt"
shared = args.opolua.resolve() / "core/shared"
minimal = args.minimal.resolve()
tools = args.qt_host_tools.resolve()
compiler = args.ndk.resolve() / "toolchains/llvm/prebuilt/linux-x86_64/bin"
modules = ["Core","Gui","Widgets","Network","Multimedia","Core5Compat"]
headers = [qt / "mkspecs/android-clang", qt / "include", qt_src, generated, objects, minimal,
           shared / "include", args.opolua.resolve() / "dependencies/LuaSwift/Sources/CLua/lua"]
for module in modules:
    inc = qt / "include" / ("Qt" + module)
    headers.extend([inc, inc / "6.6.3", inc / "6.6.3" / ("Qt" + module)])
include = ["-I" + str(path) for path in headers]

def run(command):
    subprocess.run(command, cwd=generated, check=True)

run([tools / "moc", "-DQT_STATICPLUGIN", *include, minimal / "main.cpp", "-o", objects / "main.moc"])
run([tools / "rcc", "--no-compress", "-name", "luafiles", "luafiles.qrc", "-o", "qrc_luafiles.cpp"])
units = "oplruntime oplruntimegui oplscreenwidget filesystem clockwidget asynchandle audioplayer luasupport lua oplkeycode".split()
sources = [qt_src / (name + ".cpp") for name in units]
sources += [file for name in units if (file := generated / ("moc_" + name + ".cpp")).exists()]
sources += [generated / "qrc_opolua.cpp", generated / "qrc_luafiles.cpp",
            shared / "src/oplfns.c", project / "native/guest.cpp", *sorted(minimal.glob("*.cpp"))]

def compile_file(source):
    c = source.suffix == ".c"
    obj = objects / (source.stem + ".o")
    run([compiler / ("aarch64-linux-android29-clang" if c else "aarch64-linux-android29-clang++"),
         "-O1", "-fPIC", "-DLUA_USE_POSIX", "-DQT_STATICPLUGIN", *include,
         *([] if c else ["-std=c++17"]), "-c", source, "-o", obj])
    return obj

with concurrent.futures.ThreadPoolExecutor(min(4, os.cpu_count() or 1)) as pool:
    compiled = list(pool.map(compile_file, sources))
jni = output / "jni/arm64-v8a"
jni.mkdir(parents=True, exist_ok=True)
libs = ["Qt6" + module + "_arm64-v8a" for module in modules]
run([compiler / "aarch64-linux-android29-clang++", "-shared", *compiled, "-L" + str(qt / "lib"),
     *["-l" + lib for lib in reversed(libs)], "-llog", "-landroid", "-ldl", "-o", jni / "libpsionguest.so"])
for lib in libs:
    shutil.copy2(qt / "lib" / ("lib" + lib + ".so"), jni)
shutil.copy2(qt / "jar/Qt6Android.jar", output)
sticker = output / "res/drawable-nodpi"
sticker.mkdir(parents=True, exist_ok=True)
shutil.copy2(project.parents[1] / "design-concepts/platform-stickers/psion3.webp", sticker / "sticker_psion3.webp")
