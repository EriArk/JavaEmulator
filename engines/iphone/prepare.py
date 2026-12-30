"""Stage the patched touchHLE source build and matching official Android resources."""
import argparse
import hashlib
import io
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

SDL_REVISION = "07d0f51fa292895443f563f0cbde4cb3802d87fa"


def readelf(path, *options):
    ndk = os.environ.get("ANDROID_NDK_HOME")
    tool = Path(ndk) / "toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf" if ndk else "readelf"
    return subprocess.check_output([tool, "-W", *options, path.resolve()],
                                   env=dict(os.environ, LC_ALL="C"), text=True)


def check_sdl(path, core=None):
    path = Path(path)
    info = readelf(path, "-h", "-l", "-d", "--dyn-syms")
    if not (re.search(r"Class:\s+ELF64", info) and "little endian" in info and
            re.search(r"Machine:\s+AArch64", info) and re.search(r"Type:\s+DYN", info) and
            re.search(r"\(SONAME\).*\[libSDL2\.so\]", info)):
        raise ValueError("Expected an arm64-v8a shared library with SONAME libSDL2.so")
    loads = [line.split() for line in info.splitlines() if line.lstrip().startswith("LOAD ")]
    if not loads:
        raise ValueError("Missing SDL load segments")
    for load in loads:
        align = int(load[-1], 0)
        if align < 16384 or align & (align - 1) or (int(load[1], 0) - int(load[2], 0)) % align:
            raise ValueError("SDL load segment is not 16 KiB compatible")
    if f"SDL-2.26.4-g{SDL_REVISION}\0".encode() not in path.read_bytes():
        raise ValueError("Expected the pinned revision from build-sdl.sh")

    exports = set(re.findall(r"FUNC\s+GLOBAL\s+DEFAULT\s+\d+\s+(\w+)", info))
    # The 50 JNI names exported by the pinned library, sorted with one LF per name.
    jni = "".join(name + "\n" for name in sorted(exports) if name.startswith("Java_org_libsdl_app_"))
    if ("JNI_OnLoad" not in exports or hashlib.sha256(jni.encode()).hexdigest() !=
            "0703634d5b66856409308089d0e7a8723434cf872b059acf93c07ee941520aeb"):
        raise ValueError("SDL JNI exports differ from touchHLE v0.3.0")
    if core is not None:
        imports = set(re.findall(r"UND\s+(SDL_\w+)", readelf(core, "--dyn-syms")))
        if not imports:
            raise ValueError("No SDL imports found in libtouchHLE.so")
        if imports - exports:
            raise ValueError(f"Missing SDL exports required by touchHLE: {sorted(imports - exports)}")


def check_java(java):
    # All nine Java sources after applying sdl-host.patch at the pinned revision.
    digest = hashlib.sha256()
    for path in sorted(java.rglob("*.java")):
        digest.update(path.relative_to(java).as_posix().encode() + b"\0" + path.read_bytes())
    if digest.hexdigest() != "3f50b90045b4106382edf3c223d68e38b68ee9806211a4d0c22907b1fda793be":
        raise ValueError("Expected the pinned SDL Java sources with sdl-host.patch applied")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("release_zip", type=Path)
    parser.add_argument("project", type=Path)
    parser.add_argument("--sdl-lib", type=Path, help="Use the 16 KiB library produced by build-sdl.sh")
    args = parser.parse_args()
    core = args.source / "target/aarch64-linux-android/release/libtouchHLE.so"
    java = args.source / "vendor/SDL/android-project/app/src/main/java/org"
    if args.sdl_lib:
        check_sdl(args.sdl_lib, core)
        check_java(java)
    out = args.project / "build/iphone"
    jni = out / "jniLibs/arm64-v8a"
    jni.mkdir(exist_ok=True, parents=True)
    shutil.copy2(core, jni)
    shutil.copytree(java, out / "sdl-java/org", dirs_exist_ok=True)
    # Upstream maintains the source links and license files next to each guest binary.
    # Compare the APK to the complete pinned directories, including their notices.
    pin = "8eb3418b3343bc1e3d1a330b55cb1d708a015721"
    entries = subprocess.check_output(["git", "-C", str(args.source), "ls-tree", "-r", pin,
                                       "touchHLE_dylibs", "touchHLE_fonts"], text=True)
    expected = {}
    for entry in entries.splitlines():
        mode, kind, blob, name = entry.split(maxsplit=3)
        expected["assets/" + name] = blob
    with zipfile.ZipFile(args.release_zip) as release:
        apk_name = next(n for n in release.namelist() if n.endswith(".apk"))
        with zipfile.ZipFile(io.BytesIO(release.read(apk_name))) as apk:
            if args.sdl_lib:
                shutil.copy2(args.sdl_lib, jni / "libSDL2.so")
            else:
                (jni / "libSDL2.so").write_bytes(apk.read("lib/arm64-v8a/libSDL2.so"))
            actual = {n for n in apk.namelist() if n.startswith(("assets/touchHLE_dylibs/", "assets/touchHLE_fonts/"))
                      and not n.endswith("/")}
            if actual != expected.keys():
                raise ValueError("Guest library/font inventory differs from touchHLE " + pin)
            for name in sorted(actual):
                data = apk.read(name)
                if hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest() != expected[name]:
                    raise ValueError("Guest resource differs from pinned source: " + name)
            for name in apk.namelist():
                if name.startswith("assets/touchHLE") and not name.endswith("/"):
                    apk.extract(name, out)
        shutil.copy2(args.source / "touchHLE_default_options.txt", out / "assets")
        notices = out / "assets/licenses/iphone"
        notices.mkdir(exist_ok=True, parents=True)
        copying = next(n for n in release.namelist() if n.endswith("COPYING.txt"))
        (notices / "COPYING.txt").write_bytes(release.read(copying))
        shutil.copy2(args.source / "LICENSE", notices / "MPL-2.0.txt")
        shutil.copy2(args.source / "vendor/SDL/LICENSE.txt", notices / "SDL.txt")


if __name__ == "__main__":
    main()
