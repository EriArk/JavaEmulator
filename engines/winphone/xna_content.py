#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Stage XNA Content files with Windows path separators for a POSIX runner."""
import argparse
import copy
from pathlib import Path, PureWindowsPath
import shutil
import tempfile
from zipfile import BadZipFile, ZipFile
import xml.etree.ElementTree as ET


def stage(package, destination):
    with ZipFile(package) as archive:
        manifest = ET.fromstring(archive.read("WMAppManifest.xml"))
        if not any(app.get("RuntimeType") == "XNA" for app in manifest.iter()):
            raise ValueError("Package does not declare an XNA application")
        if destination.exists():
            raise FileExistsError(destination)
        with tempfile.TemporaryDirectory(dir=destination.parent) as temporary:
            root = Path(temporary) / "staged"
            root.mkdir()
            count = 0
            for info in archive.infolist():
                path = PureWindowsPath(info.filename)
                if not path.parts or path.parts[0].lower() != "content":
                    continue
                if ".." in path.parts:
                    raise ValueError(f"Invalid XNA content path: {info.filename}")
                if info.filename.endswith(("/", "\\")):
                    continue
                target = root.joinpath(*path.parts)
                if not target.resolve().is_relative_to(root.resolve()):
                    raise ValueError(f"Invalid XNA content path: {info.filename}")
                target.parent.mkdir(parents=True, exist_ok=True)
                try:
                    source = archive.open(info)
                except BadZipFile:
                    # Some WP packagers use backslashes only in the central directory.
                    local = copy.copy(info)
                    local.orig_filename = info.orig_filename.replace("\\", "/")
                    source = archive.open(local)
                with source, target.open("xb") as output:
                    shutil.copyfileobj(source, output)
                count += 1
            if not count:
                raise ValueError("Package contains no XNA Content files")
            root.rename(destination)
    return count


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("xap", type=Path)
    parser.add_argument("destination", type=Path, help="New directory for the staged asset tree")
    args = parser.parse_args()
    try:
        print(f"Staged {stage(args.xap, args.destination)} content files")
    except (BadZipFile, KeyError, OSError, ValueError, ET.ParseError) as error:
        parser.exit(1, f"{args.xap}: {error}\n")
