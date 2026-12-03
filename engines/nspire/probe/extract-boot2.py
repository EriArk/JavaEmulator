#!/usr/bin/env python3
"""Extract the signed Boot2 component from a first-generation TI-Nspire CX OS update."""
import argparse
from pathlib import Path
from zipfile import ZipFile


def fields(data):
    offset = 0
    while offset < len(data):
        if offset + 2 > len(data):
            raise ValueError("Incomplete component header")
        word = int.from_bytes(data[offset:offset + 2], "big")
        size = word & 15
        extra = {13: 1, 14: 2, 15: 4}.get(size, 0)
        start = offset + 2 + extra
        if start > len(data):
            raise ValueError("Incomplete field length")
        if extra:
            size = int.from_bytes(data[offset + 2:start], "big")
        end = start + size
        if end > len(data):
            raise ValueError("Component field extends past the input")
        yield offset, word & 0xfff0, data[start:end], end
        offset = end


def boot2(image):
    start = None
    for offset, tag, payload, end in fields(image):
        if tag == 0x8000:
            name = next((value for _, key, value, _ in fields(payload) if key == 0x8040), b"")
            start = offset if name.rstrip() == b"BOOT2" else None
        elif tag == 0xfff0 and start is not None:
            # Include TI's signature, certificate and component terminator.
            return image[start:end]
    raise ValueError("Missing complete BOOT2 component")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("update", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    with ZipFile(args.update) as archive:
        member = archive.getinfo("boot2.img")
        if member.file_size > 8 * 1024 * 1024:
            raise ValueError("Boot partition input exceeds 8 MiB")
        component = boot2(archive.read(member))
    with args.output.open("xb") as out:
        out.write(component)


if __name__ == "__main__":
    main()
