#!/usr/bin/env python3
"""Check privately supplied Click Wheel Mini Golf media against the Android port."""

import argparse
import hashlib
import re
import sys
import zipfile
import zlib
from collections import defaultdict
from pathlib import Path, PurePosixPath

# v1.0.1 of DogParty/iPodClickWheelRecomps, the version tested on Android.
MANIFEST = Path("Mini Golf/src/gamedata/manifest_data.cpp")
MANIFEST_SHA256 = "ce944fc8967f9eaa09eb51be3ebc1e8cf900cebcdd74786b3c3085ffdf63abcc"
IMAGE = "Executables/Minigolf_1_1_2563296.bin"


def load_manifest(checkout):
    source = (checkout / MANIFEST).read_bytes().replace(b"\r\n", b"\n")
    if hashlib.sha256(source).hexdigest() != MANIFEST_SHA256:
        raise ValueError("Use the Mini Golf manifest from upstream v1.0.1.")
    rows = re.findall(r'\{"([^"]+)", (\d+), 0x([\da-f]+)u\}', source.decode())
    return {name: (int(size), int(crc, 16)) for name, size, crc in rows}


def check_stream(stream, size, crc):
    actual_size = actual_crc = 0
    while block := stream.read(min(65536, size - actual_size + 1)):
        actual_size += len(block)
        if actual_size > size:
            return False
        actual_crc = zlib.crc32(block, actual_crc)
    return (actual_size, actual_crc) == (size, crc)


def check_directory(root, manifest):
    for name, (size, crc) in manifest.items():
        path = root / name
        if not path.is_file():
            return f"missing {name}"
        if path.stat().st_size == size:
            with path.open("rb") as stream:
                if check_stream(stream, size, crc):
                    continue
        return f"size or CRC differs for {name}"
    return None


def check_zip(path, manifest):
    with zipfile.ZipFile(path) as archive:
        entries = defaultdict(list)
        for entry in archive.infolist():
            name = PurePosixPath(entry.filename)
            if name.is_absolute() or any(p in name.parts for p in ("..", "__MACOSX")):
                continue
            entries[name].append(entry)
        roots = [p.parent.parent for p in entries if p.parts[-2:] == tuple(IMAGE.split("/"))]
        if not roots:
            return f"missing {IMAGE}"
        failures = []
        for root in roots:
            for name, (size, crc) in manifest.items():
                candidates = entries.get(root / name, [])
                if not candidates:
                    error = f"missing {name}"
                elif len(candidates) > 1:
                    error = f"duplicate {name}"
                elif candidates[0].flag_bits & 1:
                    error = f"encrypted ZIP entry {name}"
                elif (candidates[0].file_size, candidates[0].CRC) != (size, crc):
                    error = f"size or CRC differs for {name}"
                else:
                    with archive.open(candidates[0]) as stream:
                        if check_stream(stream, size, crc):
                            continue
                    error = f"contents differ for {name}"
                failures.append(f"{root}: {error}")
                break
            else:
                return None
        return "\n".join(failures)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("checkout", type=Path, help="upstream iPodClickWheelRecomps v1.0.1 checkout")
    parser.add_argument("media", type=Path, help="game directory, ZIP or original IPG")
    args = parser.parse_args()
    try:
        manifest = load_manifest(args.checkout)
        if args.media.is_dir():
            problem = check_directory(args.media, manifest)
        else:
            problem = check_zip(args.media, manifest)
        if problem:
            print(problem, file=sys.stderr)
            return 1
    except (OSError, ValueError, zipfile.BadZipFile, RuntimeError, zlib.error, EOFError) as error:
        print(error, file=sys.stderr)
        return 1
    print(f"Mini Golf media matches all {len(manifest)} files expected by the Android port.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
