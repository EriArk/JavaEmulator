#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check a fresh prepare.py --sdl-lib output against the reviewed pre-rebuild inputs."""
import argparse
from pathlib import Path
import re
import subprocess
import sys
from zipfile import BadZipFile, ZipFile

FRONTEND = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(FRONTEND))
sys.path.insert(0, str(FRONTEND.parents[1] / "tools/remote-build"))
import prepare
from restore_platform import check_pin
from verify_platform import load_image

PREFIX = "build/iphone/"
SDL = "jniLibs/arm64-v8a/libSDL2.so"
CORE = "jniLibs/arm64-v8a/libtouchHLE.so"
OPTIONS = "assets/touchHLE_default_options.txt"
OUTPUTS = {
    SDL: "android-sdl/libSDL2.so",
    CORE: "target/aarch64-linux-android/release/libtouchHLE.so",
    OPTIONS: "touchHLE_default_options.txt",
}


def check_options(previous, current):
    # The last hunk of compatibility.patch adds the frame-sampled profile.
    if current != previous + (b"\n# Games that poll contact state once per displayed frame.\n"
                              b"com.gameloft.UNOFree: --frame-sampled-touch\n"):
        raise ValueError("Unexpected touchHLE default options change")


def check_stage(archive, stage, source):
    """A rebuilt pair and its patched defaults may change. Keep every other file intact."""
    names = [item.filename[len(PREFIX):] for item in archive.infolist()
             if item.filename.startswith(PREFIX) and not item.is_dir()]
    expected = set(names)
    if len(expected) != len(names) or not OUTPUTS.keys() <= expected:
        raise ValueError("Ambiguous or incomplete iPhone reference")
    files = set()
    if stage.is_symlink() or not stage.is_dir():
        raise ValueError("Expected a real build/iphone directory")
    for path in stage.rglob("*"):
        if path.is_symlink() or not (path.is_file() or path.is_dir()):
            raise ValueError(f"Unexpected iPhone stage entry: {path}")
        if path.is_file():
            files.add(path.relative_to(stage).as_posix())
    if files != expected:
        raise ValueError(f"Changed iPhone inventory: {sorted(files ^ expected)}")
    for name in sorted(files):
        previous = archive.read(PREFIX + name)
        current = (stage / name).read_bytes()
        if name not in OUTPUTS:
            if current != previous:
                raise ValueError(f"Unexpected change: {name}")
            continue
        if current == previous:
            raise ValueError(f"Still using the old input: {name}")
        if current != (source / OUTPUTS[name]).read_bytes():
            raise ValueError(f"Does not match the build checkout: {name}")
        if name == OPTIONS:
            check_options(previous, current)
        if name == CORE:
            image, alignment = load_image(current)
            if alignment < 16384 or image == load_image(previous)[0]:
                raise ValueError("Expected a new 16 KiB compatible touchHLE load image")


def check_core(core):
    info = prepare.readelf(core, "-d", "--dyn-syms")
    if not re.search(r"\(NEEDED\).*\[libSDL2\.so\]", info):
        raise ValueError("Missing touchHLE dependency on libSDL2.so")
    exports = set(re.findall(r"FUNC\s+GLOBAL\s+DEFAULT\s+\d+\s+(\w+)", info))
    required = {"SDL_main"}
    package = "io/github/eriark/abyssme/iphone"
    for cls in ("IphoneActivity", "IphoneLibrary"):
        host = (FRONTEND / "host" / package / (cls + ".java")).read_text(encoding="utf-8")
        methods = re.findall(r"\bstatic\s+native\s+\w+\s+(\w+)\(", host)
        if not methods:
            raise ValueError(f"No native declarations found in {cls}")
        required.update(f"Java_{package.replace('/', '_')}_{cls}_{name}" for name in methods)
    if required - exports:
        raise ValueError(f"Missing touchHLE entry points: {sorted(required - exports)}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("inputs", type=Path, help="Reviewed platform-inputs.zip")
    parser.add_argument("inputs_sha256")
    parser.add_argument("source", type=Path, help="Fresh patched touchHLE checkout after both builds")
    parser.add_argument("stage", type=Path, help="Separate candidate build/iphone directory")
    args = parser.parse_args()
    try:
        check_pin(args.inputs, args.inputs_sha256)
        with ZipFile(args.inputs) as reference:
            check_stage(reference, args.stage, args.source)
        prepare.check_sdl(args.stage / SDL, args.stage / CORE)
        check_core(args.stage / CORE)
    except (BadZipFile, OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.error(str(error))
    print("Rebuilt iPhone stage matches the checkout and preserves the other reviewed inputs")
