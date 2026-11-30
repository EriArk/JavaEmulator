#!/usr/bin/env python3
"""Describe native Tizen launch targets without installing or executing the package."""
# SPDX-License-Identifier: GPL-3.0-only
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from zipfile import BadZipFile, ZipFile


def binary_info(archive, name):
    if name not in archive.namelist():
        return {"path": name, "present": False}
    result = {"path": name, "present": True}
    with archive.open(name) as src:
        if src.read(4) != b"\x7fELF":
            return {**result, "elf": False}
        with tempfile.TemporaryDirectory() as directory:
            binary = Path(directory) / "application.elf"
            with binary.open("wb") as output:
                output.write(b"\x7fELF")
                shutil.copyfileobj(src, output)
            report = subprocess.run(
                ["readelf", "-Whld", binary],
                capture_output=True, text=True, env={**os.environ, "LC_ALL": "C"},
                check=True,
            ).stdout
    result["elf"] = True
    for field in ("Class", "Data", "Machine", "Flags"):
        match = re.search(rf"^\s*{field}:\s*(.+)$", report, re.MULTILINE)
        if match:
            result[field.lower()] = match[1]
    interp = re.search(r"Requesting program interpreter: ([^\]]+)", report)
    result["interpreter"] = interp[1] if interp else None
    result["needed"] = re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", report)
    return result


def inspect(path):
    with ZipFile(path) as archive:
        names = set(archive.namelist())
        if "tizen-manifest.xml" in names:
            root = ET.fromstring(archive.read("tizen-manifest.xml"))
            if root.tag != "{http://tizen.org/ns/packages}manifest":
                raise ValueError("Unrecognized Tizen manifest namespace")
            package = root.get("package")
            profile = root.find("{*}profile")
            result = {"manifest": "tizen-manifest.xml", "package": package, "api": root.get("api-version"),
                      "profile": profile.get("name") if profile is not None else None}
            entries = []
            for app in root:
                kind = app.tag.split("}")[-1]
                if kind.endswith("-application") and app.get("exec"):
                    exe = app.attrib["exec"]
                    name = exe if exe in names or exe.startswith("bin/") else "bin/" + exe
                    entries.append({"kind": kind, "id": app.get("appid"), "binary": binary_info(archive, name)})
        elif "info/manifest.xml" in names:
            root = ET.fromstring(archive.read("info/manifest.xml"))
            if root.tag != "{http://schemas.tizen.org/2012/12/manifest}Manifest":
                raise ValueError("Unrecognized OSP manifest namespace")
            result = {"manifest": "info/manifest.xml", "package": root.findtext("{*}Id"),
                      "api": root.findtext("{*}Apps/{*}ApiVersion"), "profile": None}
            entries = [{"kind": app.tag.split("}")[-1], "name": app.attrib["Name"],
                        "binary": binary_info(archive, "bin/" + app.attrib["Name"] + ".exe")}
                       for app in root.findall("{*}Apps/*") if app.get("Name")]
        else:
            raise ValueError("No native Tizen manifest found")
        result["signature_files"] = sorted(n for n in names if re.fullmatch(r"author-signature\.xml|signature\d+\.xml", n))
        result["applications"] = entries
        return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("package", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(inspect(args.package), indent=2, ensure_ascii=False))
    except (OSError, BadZipFile, ET.ParseError, ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"{args.package}: {error}\n")
