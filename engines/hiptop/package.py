# SPDX-License-Identifier: GPL-3.0-only
"""Inspect Danger bundles and prepare Hiptop games for the SDK 3.4 websim probe."""
import argparse
import copy
import io
import json
import os
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
from zipfile import BadZipFile, ZipFile, ZIP_DEFLATED

from handset import Handset


def header(stream, size):
    data = stream.read(256)
    if len(data) < 256 or data[:4] != b"BNDL":
        raise ValueError("Missing Danger bundle header")
    if struct.unpack_from("<I", data, 8)[0] != size:
        raise ValueError("Bundle length does not match its header")
    version = data[4:8].decode("ascii")
    name = data[48:112].split(b"\0", 1)[0].decode("ascii")
    if not name or not name.isprintable():
        raise ValueError("Missing bundle name")
    sections = {}
    for offset, tag in ((176, b"MAIN"), (192, b"RSRC")):
        kind, stored, codec, expanded = struct.unpack_from("<4sI4sI", data, offset)
        if kind != tag:
            raise ValueError("Missing " + tag.decode() + " section")
        sections[tag.decode()] = dict(stored=stored, codec=codec.decode("ascii"), expanded=expanded)
    if sum(s["stored"] for s in sections.values()) > size - len(data):
        raise ValueError("Section sizes exceed bundle length")
    return dict(name=name, version=version, sections=sections)


def inspect(path):
    with path.open("rb") as src:
        if src.read(4) == b"BNDL":
            src.seek(0)
            return dict(format="handset bundle", **header(src, path.stat().st_size))
    with ZipFile(path) as jar:
        entries = jar.infolist()
        manifests = [e for e in entries if e.filename == "application.dat"]
        if len(manifests) != 1:
            raise ValueError("Expected one root application.dat in the simulator JAR")
        with jar.open(manifests[0]) as src:
            details = header(src, manifests[0].file_size)
        classes = 0
        for entry in entries:
            if entry.filename.endswith(".class"):
                with jar.open(entry) as src:
                    if src.read(4) != b"\xca\xfe\xba\xbe":
                        raise ValueError("Invalid Java class: " + entry.filename)
                classes += 1
        return dict(format="simulator JAR", classes=classes, **details)


def link_resources(src, remaining, info, tool, work):
    paths = []
    while remaining:
        prefix = src.read(12)
        if len(prefix) != 12 or prefix[:4] != b"J4FF":
            raise ValueError("Missing resource database")
        length = struct.unpack_from("<I", prefix, 8)[0]
        if not 12 <= length <= remaining:
            raise ValueError("Invalid resource database length")
        path = work / f"resource-{len(paths)}.rdb"
        with path.open("wb") as out:
            out.write(prefix)
            left = length - len(prefix)
            while left:
                block = src.read(min(65536, left))
                if not block:
                    raise ValueError("Incomplete resource database")
                out.write(block)
                left -= len(block)
        remaining -= length
        paths.append(path)
    result = work / "application.dat"
    subprocess.run([tool.resolve(), "-n", info["name"], "-o", result, *paths], check=True)
    with result.open("rb") as src:
        linked = header(src, result.stat().st_size)
    if linked["version"] != "V2.4" or linked["name"] != info["name"] or linked["sections"]["MAIN"]["stored"]:
        raise ValueError("SDK linker did not produce the requested 3.4 simulator resource bundle")
    return result


def prepare(source, dest, info, linker, listing=None):
    handset = info["format"] == "handset bundle"
    if handset and listing is None:
        listing = source.with_suffix(".lst")
    if handset and (not listing.is_file() or not linker):
        raise ValueError("Handset translation requires the matching SDK .lst and SDK 3.4 mkbundle")
    if not handset and not info["classes"]:
        raise ValueError("Simulator requires a JAR containing Java classes")
    if source.resolve() == dest.resolve():
        raise ValueError("Use a separate output file")
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        work = Path(tmp).resolve()
        output = work / "game.jar"
        if handset:
            linked = Handset(source.read_bytes(), info, listing.read_text(encoding="latin-1"))
            classes = linked.translate()
            result = link_resources(io.BytesIO(linked.resources), len(linked.resources), info, linker, work)
            with ZipFile(output, "w", ZIP_DEFLATED) as new:
                new.write(result, "application.dat")
                for name, data in classes.items():
                    new.writestr(name, data)
        elif info["version"] == "V2.4":
            shutil.copyfile(source, output)
        else:
            if not linker:
                raise ValueError("Specify SDK 3.4 mkbundle with --linker")
            with ZipFile(source) as jar:
                resource = info["sections"]["RSRC"]
                if (not info["version"].startswith("V1.") or info["sections"]["MAIN"]["stored"] or
                        resource["codec"] != "NONE" or not resource["stored"] or
                        jar.getinfo("application.dat").file_size != 256 + resource["stored"]):
                    raise ValueError("Unexpected SDK 1.x simulator resource layout")
                with jar.open("application.dat") as src:
                    src.read(256)
                    result = link_resources(src, resource["stored"], info, linker, work)
                with ZipFile(output, "w") as new:
                    for member in jar.infolist():
                        with (result.open("rb") if member.filename == "application.dat" else jar.open(member)) as src:
                            with new.open(copy.copy(member), "w") as out:
                                shutil.copyfileobj(src, out)
        os.replace(output, dest)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("package", type=Path)
    parser.add_argument("--prepare", type=Path, metavar="OUTPUT_JAR")
    parser.add_argument("--linker", type=Path, metavar="MKBUNDLE")
    parser.add_argument("--listing", type=Path, metavar="SDK_LST")
    args = parser.parse_args()
    try:
        info = inspect(args.package)
        if args.prepare:
            prepare(args.package, args.prepare, info, args.linker, args.listing)
        print(json.dumps(info, indent=2))
    except (BadZipFile, ValueError, OSError, IndexError, KeyError, struct.error, OverflowError, subprocess.CalledProcessError) as e:
        parser.exit(1, f"{args.package}: {e}\n")
