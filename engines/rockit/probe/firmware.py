#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inspect original PocketPlay firmware packages and trace ARM reset up to the first device access."""

import argparse
import hashlib
import struct
from pathlib import Path
from zipfile import BadZipFile, ZipFile

from unicorn import UC_ARCH_ARM, UC_HOOK_MEM_UNMAPPED, UC_MEM_FETCH_UNMAPPED
from unicorn import UC_MEM_READ_UNMAPPED, UC_MODE_ARM, Uc, UcError
from unicorn.arm_const import UC_ARM_REG_PC


def read_firmware(path):
    with ZipFile(path) as package:
        manifest = package.read("Firmware/meta.inf")
        fields = {}
        for line in manifest.decode("utf-8-sig").splitlines():
            key, sep, value = line.partition("=")
            if sep:
                fields[key.strip()] = value.strip().strip('"')
        if fields.get("Device") != "PocketPlay":
            raise ValueError("Expected a RockIt Twist (PocketPlay) firmware manifest")
        name = fields["BinFile"]
        image = package.read("Firmware/" + name)
        checksums = {}
        for line in package.read("Firmware/packagefiles.md5").decode("ascii").splitlines():
            digest, member = line.split(maxsplit=1)
            checksums[member.lstrip("*")] = digest.lower()
        for member, data in (("meta.inf", manifest), (name, image)):
            if hashlib.md5(data, usedforsecurity=False).hexdigest() != checksums[member]:
                raise ValueError(f"Checksum mismatch for {member}")
    return fields, image


def reset(image):
    # These four system updates have a six-word header, ARM vectors, then a trailer.
    header = struct.unpack_from("<6I", image)
    if header[0] != 0x9ABCDEF0 or header[1] != 1 or header[4] != len(image) - 28:
        raise ValueError("Unrecognized ARM firmware header")
    payload = image[24:-4]
    cpu = Uc(UC_ARCH_ARM, UC_MODE_ARM)
    cpu.mem_map(0, (len(payload) + 4095) & ~4095)
    cpu.mem_write(0, payload)
    access = []

    def unmapped(core, kind, address, size, value, _):
        operation = {UC_MEM_READ_UNMAPPED: "read", UC_MEM_FETCH_UNMAPPED: "fetch"}.get(kind, "write")
        detail = f" value=0x{value:x}" if operation == "write" else ""
        pc = core.reg_read(UC_ARM_REG_PC)
        access.append(f"PC=0x{pc:08x} {operation}{8 * size} 0x{address:08x}{detail}")
        return False

    cpu.hook_add(UC_HOOK_MEM_UNMAPPED, unmapped)
    try:
        cpu.emu_start(0, len(payload), count=50000)
    except UcError:
        if not access:
            raise
    if not access:
        raise ValueError("Reset stopped before an external memory access")
    return access[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("packages", nargs="+", type=Path)
    args = parser.parse_args()
    for path in args.packages:
        try:
            fields, image = read_firmware(path)
            print(f"{fields['PackageID']} {fields['Version']} {fields['BinFile']} ({len(image)} bytes)")
            if fields["BinFile"] in ("Boot", "System", "MfgTest", "Surgeon"):
                print("  " + reset(image))
        except (BadZipFile, KeyError, ValueError, OSError, struct.error, UcError) as exc:
            parser.exit(1, f"{path}: {exc}\n")


if __name__ == "__main__":
    main()
