# SPDX-License-Identifier: GPL-3.0-only
"""Stage only runtime components in the private ARM64 build."""
import argparse
import hashlib
import shutil
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

p = argparse.ArgumentParser(description=__doc__)
p.add_argument("runtime", type=Path, help="Android CPython prefix with lib and mod directories")
p.add_argument("host", type=Path, help="VectorVita tools/emu_boot.py")
p.add_argument("native", type=Path, help="output of build-native.sh")
p.add_argument("output", type=Path, help="build/bada")
p.add_argument("--termux-docs", type=Path, required=True, help="share/doc from the extracted Termux packages")
p.add_argument("--rar-notices", type=Path, required=True, help="BREW archive dependency notice directory")
args = p.parse_args()
assets = args.output / "assets/bada"
jni = args.output / "jni/arm64-v8a"
assets.mkdir(parents=True, exist_ok=True)
jni.mkdir(parents=True, exist_ok=True)
shutil.copyfile(args.runtime / "bin/python3.14", jni / "libbadapython.so")
shutil.copyfile(args.native / "libabyssbadarar.so", jni / "libabyssbadarar.so")
bundle = assets / "runtime.zip"
with ZipFile(bundle, "w", ZIP_DEFLATED, compresslevel=1) as z:
    for sub in ("mod", "lib/python3.14"):
        for file in sorted((args.runtime / sub).rglob("*")):
            if file.is_file() and file.suffix in (".py", ".so") and "__pycache__" not in file.parts:
                z.write(file, file.relative_to(args.runtime))
    libs = ("libpython3.14.so", "libunicorn.so", "libcapstone.so", "libandroid-support.so",
            "libandroid-posix-semaphore.so", "libffi.so", "liblzma.so.5", "libbz2.so.1.0", "libz.so.1",
            "libexpat.so.1", "libzstd.so.1", "libcrypto.so.3", "libssl.so.3", "libc++_shared.so")
    for name in libs:
        z.write(args.runtime / "lib" / name, "lib/" + name)
    for name in ("android_player", "trace_s3e", "file_getc", "fixed_gles", "gles", "guest_heap", "pointer", "sound"):
        z.write(Path(__file__).with_name(name + ".py"), name + ".py")
    z.write(args.host, "emu_boot.py")
    for name in ("audio.so", "getc.bin"):
        z.write(args.native / name, name)
(assets / "revision").write_text(hashlib.sha256(bundle.read_bytes()).hexdigest() + "\n")

notices = args.output / "assets/licenses/bada"
notices.mkdir(parents=True, exist_ok=True)
shutil.copyfile(args.host.parents[1] / "LICENSE", notices / "VectorVita-LICENSE")
for package in ("python", "unicorn", "capstone", "libbz2", "libffi", "liblzma", "libexpat", "zlib",
                "libandroid-support", "libandroid-posix-semaphore", "openssl", "libc++", "zstd"):
    files = sorted((args.termux_docs / package).glob("*"))
    if not files:
        raise FileNotFoundError("Missing package notices for " + package)
    for file in files:
        if file.is_file():
            shutil.copyfile(file, notices / (package + "-" + file.name))
for notice in ("libarchive-COPYING", "unarr-AUTHORS", "unarr-COPYING"):
    shutil.copyfile(args.rar_notices / notice, notices / notice)
