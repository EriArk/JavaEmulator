#!/usr/bin/env python3
"""Prepare a WP8 ARM XAP, APPX or APPXBUNDLE for the native host probe."""
# SPDX-License-Identifier: GPL-3.0-only
import argparse
import shutil
import struct
import tempfile
from pathlib import Path, PureWindowsPath
from xml.etree import ElementTree
from zipfile import BadZipFile, ZipFile


def relative(name):
    path = PureWindowsPath(name)
    if path.anchor or not path.parts or ".." in path.parts:
        raise ValueError(f"Invalid package path {name!r}")
    return Path(*path.parts)


def extract(archive, directory):
    for member in archive.infolist():
        path = directory / relative(member.filename)
        if member.is_dir():
            continue
        path.parent.mkdir(parents=True, exist_ok=True)
        with archive.open(member) as source, path.open("xb") as output:
            shutil.copyfileobj(source, output)


def manifest_executable(directory):
    if (directory / "AppxManifest.xml").is_file():
        root = ElementTree.parse(directory / "AppxManifest.xml")
        identity = root.find("{*}Identity")
        if identity is None or identity.get("ProcessorArchitecture", "").lower() != "arm":
            raise ValueError("The application package must contain an ARM executable")
        task = root.find(".//{*}Applications/{*}Application")
        executable = task.get("Executable") if task is not None else None
    else:
        root = ElementTree.parse(directory / "WMAppManifest.xml")
        app = root.find("{*}App")
        if app is None or app.get("RuntimeType") != "Modern Native":
            raise ValueError("The XAP uses a different runtime (XNA or Silverlight)")
        task = app.find(".//{*}DefaultTask")
        executable = task.get("ImagePath") if task is not None else None
    if not executable:
        raise ValueError("The package does not declare a native game executable")
    entry = relative(executable)
    with (directory / entry).open("rb") as binary:
        header = binary.read(64)
        if len(header) != 64 or header[:2] != b"MZ":
            raise ValueError("Invalid executable header")
        binary.seek(struct.unpack_from("<I", header, 60)[0])
        if binary.read(6) != b"PE\x00\x00\xc4\x01":
            raise ValueError("Expected an ARMv7 PE executable")
    return entry


def unpack(package, target):
    if target.exists():
        raise ValueError("Choose a new output directory")
    with tempfile.TemporaryDirectory(dir=target.parent) as work:
        staged = Path(work) / "package"
        game = staged / "game"
        with ZipFile(package) as archive:
            bundle = "AppxMetadata/AppxBundleManifest.xml"
            if bundle in archive.namelist():
                manifest = ElementTree.fromstring(archive.read(bundle))
                members = manifest.findall(".//{*}Packages/{*}Package")
                applications = [m for m in members if m.get("Type") == "application" and m.get("Architecture") == "arm"]
                if len(applications) != 1:
                    raise ValueError("Expected one ARM application in the bundle")
                for member in [applications[0], *(m for m in members if m.get("Type") == "resource")]:
                    name = member.attrib["FileName"]
                    destination = game if member is applications[0] else staged / "resources" / relative(name)
                    with archive.open(name) as source, tempfile.TemporaryFile(dir=work) as inner:
                        shutil.copyfileobj(source, inner)
                        with ZipFile(inner) as payload:
                            extract(payload, destination)
            else:
                extract(archive, game)
        entry = manifest_executable(game)
        staged.rename(target)
    return target / "game" / entry


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("package", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    try:
        print(unpack(args.package, args.output))
    except (OSError, BadZipFile, ElementTree.ParseError, ValueError, KeyError) as error:
        parser.exit(1, f"{error}\n")
