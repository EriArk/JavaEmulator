#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare an isolated touchHLE source tree or stage a clean server rebuild from reviewed inputs."""
import argparse
from contextlib import contextmanager
from hashlib import sha256
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

FRONTEND = Path(__file__).resolve().parent
BUILDER = FRONTEND.parents[1] / "tools/remote-build"
sys.path.insert(0, str(FRONTEND / "tests"))
import check_sdl_rebuild as check
import prepare
import restore_platform as platform

SUPPLEMENT = "AbyssME-0.8.0-beta.1-platform-sources.zip"
JAVA = "vendor/SDL/android-project/app/src/main/java/org"
# src/paths.rs uses include_str! on both files. The supplement omitted them.
# Upstream touchHLE commit 8eb3418b3343bc1e3d1a330b55cb1d708a015721.
TEMPLATES = {
    "touchHLE_apps/README.txt": "f2c739ca0233944b40b30763039dd3ec34abbd9f213c4ac0c824e1044147ff27",
    "touchHLE_options.txt": "b5abfc95541853a25d723c23a1cbddb81ba700d0a081d3a08d59540d54bee14e",
}
# Digest of the 41 original non-native inputs, including the old default options.
# The two native binaries must come only from the new build.
RESOURCES = "81d865c3dc9bbc16e4be9ff949576e175e5df5246c2b628c1ef05a3972283371"


@contextmanager
def fresh(dest):
    if dest.exists() or dest.is_symlink():
        raise ValueError(f"Refusing to overlay {dest}")
    dest.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=dest.parent) as tmp:
        work = Path(tmp).resolve() / "work"
        work.mkdir()
        yield work
        work.rename(dest)


def templates(directory):
    result = {}
    for name, digest in TEMPLATES.items():
        data = (directory / name).read_bytes()
        if sha256(data).hexdigest() != digest:
            raise ValueError(f"Unexpected touchHLE template: {name}")
        result[name] = data
    return result


def boost_headers(archive, destination):
    # The Symbian archive already supplies the Boost 1.71 subset used by Dynarmic.
    lock = json.loads((FRONTEND.parent / "symbian/source-lock.json").read_text())
    component, = [c for c in lock["components"] if c["path"] == "src/external/ext-boost"]
    platform.check_pin(archive, component["sha256"])
    platform.kit.check_paths(archive, ("",))
    with ZipFile(archive) as z:
        for entry in z.infolist():
            if not entry.is_dir() and (entry.filename.startswith("boost/") or
                                       entry.filename in ("LICENSE_1_0.txt", "Readme.md")):
                z.extract(entry, destination)


def restore(archive, upstream, dest, boost=None):
    lock = (BUILDER / "platform-archives.sha256").read_text().splitlines()
    pin, = [line.split()[0] for line in lock if line.split()[1] == SUPPLEMENT]
    extras = templates(upstream)
    platform.check_pin(archive, pin)
    platform.kit.check_paths(archive, ("",))
    with fresh(dest) as root, ZipFile(archive) as z:
        for entry in z.infolist():
            if entry.is_dir() or not entry.filename.startswith("touchHLE/"):
                continue
            name = entry.filename.removeprefix("touchHLE/")
            # The separate GNU guest sources remain in the original supplement.
            if name.startswith("gnu-guest-source/") or name.endswith("/gradle-wrapper.jar"):
                continue
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            with z.open(entry) as src, path.open("xb") as out:
                shutil.copyfileobj(src, out)
        for name, data in extras.items():
            path = root / name
            path.parent.mkdir(exist_ok=True)
            with path.open("xb") as out:
                out.write(data)
        # A destination under the application checkout must not make git apply
        # treat patch paths as relative to the outer project.
        env = dict(os.environ, GIT_CEILING_DIRECTORIES=str(root.parent))
        for folder, patch in [(".", "arguments"), (".", "compatibility"), (".", "armv7"),
                              (".", "playback"), (".", "display"),
                              ("vendor/SDL", "sdl-host"), ("vendor/dynarmic", "dynarmic"),
                              ("vendor/dynarmic", "arm64-halt"),
                              ("vendor/openal-soft", "opensl-pause"),
                              ("vendor/openal-soft", "openal-archive")]:
            subprocess.run(["git", "apply", "--no-index", FRONTEND / (patch + ".patch")],
                           cwd=root / folder, env=env, check=True)
        with (root / "src/abyss_android.rs").open("xb") as out:
            out.write((FRONTEND / "android_host.rs").read_bytes())
        prepare.check_java(root / JAVA)
        if boost is not None:
            boost_headers(boost, root / "vendor/boost")
    print(f"Restored and patched touchHLE at {dest}. No compilation was performed.")


def resources(z, source):
    templates(source)
    prepare.check_java(source / JAVA)
    original = {}
    for entry in z.infolist():
        if entry.is_dir() or not entry.filename.startswith(check.PREFIX):
            continue
        name = entry.filename[len(check.PREFIX):]
        if name not in (check.SDL, check.CORE):
            original[name] = z.read(entry)
    digest = sha256()
    for name, data in sorted(original.items()):
        digest.update(name.encode() + b"\0" + sha256(data).digest())
    if digest.hexdigest() != RESOURCES:
        raise ValueError("Unexpected iPhone resources or notices in the reference inputs")
    for name, path in [("MPL-2.0.txt", "LICENSE"), ("SDL.txt", "vendor/SDL/LICENSE.txt")]:
        if original["assets/licenses/iphone/" + name] != (source / path).read_bytes():
            raise ValueError(f"Changed upstream license: {name}")
    for name in original:
        if name.startswith("sdl-java/org/"):
            if original[name] != (source / JAVA / name.removeprefix("sdl-java/org/")).read_bytes():
                raise ValueError(f"Changed SDL Java source: {name}")
    options = (source / check.OUTPUTS[check.OPTIONS]).read_bytes()
    check.check_options(original[check.OPTIONS], options)
    original[check.OPTIONS] = options
    return original


def stage(inputs, pin, source, dest=None):
    platform.check_pin(inputs, pin)
    platform.kit.check_paths(inputs, ("",))
    with ZipFile(inputs) as z:
        platform.check_inputs(z)
        files = resources(z, source)
        if dest is None:
            print(f"Verified {len(files) - 1} retained files and the options update. No native outputs checked.")
            return
        with fresh(dest) as root:
            for name in (check.SDL, check.CORE):
                path = source / check.OUTPUTS[name]
                if path.is_symlink() or not path.is_file():
                    raise ValueError(f"Expected a newly built {path}")
                files[name] = path.read_bytes()
            for name, data in files.items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
            check.check_stage(z, root, source)
            prepare.check_sdl(root / check.SDL, root / check.CORE)
            check.check_core(root / check.CORE)
    print(f"Created separate iPhone candidate at {dest}. No platform archive changed.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_subparsers(dest="action", required=True)
    src = actions.add_parser("restore", help="Restore and patch the locked Beta 1 source supplement")
    src.add_argument("archive", type=Path)
    src.add_argument("templates", type=Path, help="Directory with the two pinned upstream text templates")
    src.add_argument("checkout", type=Path, help="New touchHLE directory")
    src.add_argument("--boost", type=Path, help="Optional locked 12-src_external_ext-boost.zip")
    for mode in ("check", "stage"):
        cmd = actions.add_parser(mode, help="Check resources" if mode == "check" else "Verify both new native builds and stage")
        cmd.add_argument("inputs", type=Path, help="Reviewed platform-inputs.zip")
        cmd.add_argument("pin", help="SHA-256 of that archive")
        cmd.add_argument("checkout", type=Path)
        if mode == "stage":
            cmd.add_argument("destination", type=Path, help="New candidate build/iphone directory")
    args = parser.parse_args()
    try:
        if args.action == "restore":
            restore(args.archive, args.templates, args.checkout, args.boost)
        else:
            stage(args.inputs, args.pin, args.checkout, getattr(args, "destination", None))
    except (BadZipFile, OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.error(str(error))
