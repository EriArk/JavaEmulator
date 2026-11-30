#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inspect BB10 BAR launch declarations and their payloads without running them."""
import argparse
import json
import os
import re
import shlex
import shutil
import subprocess
import tempfile
from pathlib import Path
from zipfile import BadZipFile, ZipFile


def native_target(archive, command):
    args = shlex.split(command)
    while args and re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*=.*", args[0]):
        args.pop(0)
    if not args or not args[0].startswith("app/native/"):
        return {}
    name = args[0][4:]
    if name not in archive.namelist() or ".." in name.split("/"):
        return {}
    with archive.open(name) as src, tempfile.TemporaryDirectory() as directory:
        if src.read(4) != b"\x7fELF":
            return {}
        executable = Path(directory) / "target"
        with executable.open("wb") as output:
            output.write(b"\x7fELF")
            shutil.copyfileobj(src, output)
        report = subprocess.run(["readelf", "-Whld", executable], capture_output=True,
                                text=True, env={**os.environ, "LC_ALL": "C"})
    if report.returncode:
        return {}
    machine = re.search(r"^\s*Machine:\s*(.+)$", report.stdout, re.M)
    loader = re.search(r"Requesting program interpreter: ([^\]]+)", report.stdout)
    needed = re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", report.stdout)
    qnx_loader = loader and loader[1] == "/usr/lib/ldqnx.so.2"
    qnx_libraries = "libc.so.3" in needed and any(
        lib.startswith(("libbbsystem.", "libbps.")) for lib in needed
    )
    if not machine or not (qnx_loader or qnx_libraries):
        return {}
    return {"family": "native-qnx", "file": name, "machine": machine[1],
            "interpreter": loader[1] if loader else None, "libraries": needed}


def android_target(archive, command):
    if not re.fullmatch(r"android://[\w.]+(?:\?[^\s]*)?", command):
        return {}
    files = [n for n in archive.namelist() if n.startswith("android/") and n.lower().endswith(".apk")]
    if len(files) != 1:
        return {}
    with archive.open(files[0]) as src, ZipFile(src) as apk:
        if "AndroidManifest.xml" not in apk.namelist():
            return {}
        with apk.open("AndroidManifest.xml") as manifest:
            if manifest.read(4) != b"\x03\x00\x08\x00":
                return {}
    return {"family": "android-apk", "file": files[0]}


def inspect(path):
    with ZipFile(path) as archive:
        names = archive.namelist()
        if len(set(names)) != len(names) or "META-INF/MANIFEST.MF" not in names:
            raise ValueError("Missing manifest or duplicate archive member")
        raw = archive.read("META-INF/MANIFEST.MF").replace(b"\r\n", b"\n").replace(b"\n ", b"")
        package, entries = {}, []
        for section in raw.decode("utf-8").split("\n\n"):
            fields = dict(line.split(": ", 1) for line in section.splitlines() if ": " in line)
            for key in ("Package-Name", "Package-Architecture", "Application-Requires-System"):
                if key in fields:
                    package[key] = fields[key]
            if "Entry-Point-Type" not in fields:
                continue
            kind = fields["Entry-Point-Type"]
            command = fields.get("Entry-Point", "")
            row = {"type": kind, "command": command, "family": "unknown"}
            if kind in ("Qnx/Elf", "Qnx/Cascades"):
                row.update(native_target(archive, command))
            elif kind == "Qnx/Android":
                row.update(android_target(archive, command))
            entries.append(row)
        return {"package": package, "entries": entries}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("bar", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(inspect(args.bar), indent=2))
    except (BadZipFile, ValueError, OSError, RuntimeError) as error:
        parser.exit(1, f"{args.bar}: {error}\n")
