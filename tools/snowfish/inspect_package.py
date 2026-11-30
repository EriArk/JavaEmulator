#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inspect SnowFish game packages without running guest code or extracting a ZIP."""
import argparse
import json
import struct
import zipfile
from pathlib import Path, PurePosixPath

HEADER = struct.Struct("<4s7I")
HEADER_SIZES = {b"SFA\x19": 32, b"TFA\x19": 36}


def inspect_app(stream, size):
    raw = stream.read(HEADER.size)
    if len(raw) != HEADER.size:
        raise ValueError("truncated SnowFish header")
    magic, version, reserved1, reserved2, offset, code, bss, relocs = HEADER.unpack(raw)
    if magic not in HEADER_SIZES:
        raise ValueError("missing SFA/TFA signature")
    if offset != HEADER_SIZES[magic] or version not in (0, 1) or reserved1 or reserved2:
        raise ValueError("invalid SnowFish header")
    if size < 36 or code == 0 or offset + code + 4 * relocs > size:
        raise ValueError("missing code or truncated relocation table")
    if relocs:
        stream.seek(offset + code)
        remaining = relocs
        while remaining:
            count = min(remaining, 4096)
            words = stream.read(4 * count)
            if len(words) != 4 * count:
                raise ValueError("truncated relocation table")
            if any(pos + 4 > code for pos, in struct.iter_unpack("<I", words)):
                raise ValueError("relocation outside code")
            remaining -= count
    return {"format": magic[:3].decode(), "version": version, "code_bytes": code,
            "bss_bytes": bss, "relocations": relocs}


def inspect_path(path):
    if not zipfile.is_zipfile(path):
        with path.open("rb") as source:
            return [{"path": path.name, **inspect_app(source, path.stat().st_size)}]
    rows = []
    with zipfile.ZipFile(path) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            name = PurePosixPath(entry.filename).name.lower()
            if name.endswith(".app"):
                with archive.open(entry) as source:
                    try:
                        details = inspect_app(source, entry.file_size)
                    except ValueError as error:
                        details = {"error": str(error)}
                rows.append({"path": entry.filename, **details})
            elif name.endswith((".pak", ".res")) or "res" in name:
                rows.append({"path": entry.filename, "resource_candidate": True})
    if not any("format" in row for row in rows):
        raise ValueError("ZIP contains no valid SnowFish application")
    return rows


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("file", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(inspect_path(args.file), ensure_ascii=False, indent=2))
    except (OSError, ValueError, RuntimeError, zipfile.BadZipFile) as error:
        parser.exit(1, f"{args.file}: {error}\n")
