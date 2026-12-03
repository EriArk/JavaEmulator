"""Inspect BlackBerry COD dependencies and optionally repack a sibling set."""
import argparse
import io
import json
from pathlib import Path
import struct
import sys
import zipfile
import zlib

MAGIC = bytes.fromhex("de c0 ff ff")
TOKENS = json.loads(Path(__file__).with_name("identifier-tokens.json").read_text())


def identifier(data, start):
    if start == 0:
        return ""
    text = []
    while start < len(data):
        token = data[start]
        start += 1
        if token == 0:
            return "".join(text)
        if token == 255:
            if start == len(data):
                break
            text.append(chr(data[start]))
            start += 1
        else:
            text.append(TOKENS[token])
    raise ValueError("Invalid identifier offset or terminator")


def inspect(data):
    if data[:4] != MAGIC or len(data) < 44:
        raise ValueError("Missing COD module header")
    version, code_size, data_size, flags = struct.unpack_from("<4H", data, 36)
    start = 44 + code_size
    section = data[start:start + data_size]
    if len(section) != data_size or data_size < 52:
        raise ValueError("Incomplete COD section")
    modules, classes = section[4:6]
    if modules == 0:
        raise ValueError("No module identity")
    offsets = struct.unpack_from(f"<{modules}H", section, 52 + 2 * classes)
    # Module filenames are literal C strings. Only class/member identifiers use
    # the token dictionary (ASCII "-" would expand to the unrelated token "ry").
    names = [section[offset:section.index(0, offset)].decode("latin1") for offset in offsets]
    refs_start, refs_end = struct.unpack_from("<2H", section, 18)
    if not refs_start <= refs_end <= len(section) or (refs_end - refs_start) % 8:
        raise ValueError("Invalid class reference table")
    imports = {}
    for at in range(refs_start, refs_end, 8):
        owner, pkg, cls = struct.unpack_from("<3H", section, at)
        if 0 < owner < len(names):
            qualified = ".".join(filter(None, (identifier(section, pkg), identifier(section, cls))))
            imports.setdefault(names[owner], set()).add(qualified)
    entries = []
    for at in (40, 46):
        ref, method, _ = struct.unpack_from("<3H", section, at)
        if ref and method:
            owner, pkg, cls = struct.unpack_from("<3H", section, ref)
            entries.append(dict(module=names[owner], method=identifier(section, method),
                                package=identifier(section, pkg), type=identifier(section, cls)))
    return dict(name=names[0], imports=names[1:], format=version, classes=classes,
                midlet=bool(flags & 2), entries=entries,
                class_imports={owner: sorted(refs) for owner, refs in imports.items()})


def recover_members(raw):
    """A missing ZIP directory can leave whole, independently verifiable members."""
    offset = 0
    while raw[offset:offset + 4] == b"PK\x03\x04":
        if len(raw) - offset < 30:
            break
        flags, method, _, _, crc, packed, size, name_len, extra = struct.unpack_from(
            "<4H3I2H", raw, offset + 6)
        name_start = offset + 30
        start = name_start + name_len + extra
        name = raw[name_start:name_start + name_len].decode("utf-8" if flags & 2048 else "cp437")
        if flags & 8:
            print(f"Recovery stopped at data descriptor: {name}", file=sys.stderr)
            break
        offset = start + packed
        if offset > len(raw):
            print(f"Truncated ZIP member: {name}", file=sys.stderr)
            break
        if not name.lower().endswith(".cod"):
            continue
        if flags & 1 or method not in (0, 8):
            raise ValueError(f"Unsupported ZIP recovery encoding for {name}")
        blob = raw[start:offset]
        if method == 8:
            blob = zlib.decompress(blob, -15)
        if size != len(blob) or crc != zlib.crc32(blob):
            raise ValueError(f"CRC or size mismatch for {name}")
        yield name, blob


def modules_in(name, raw, recover=False):
    if raw.startswith(MAGIC):
        yield raw
        return
    if zipfile.is_zipfile(io.BytesIO(raw)):
        with zipfile.ZipFile(io.BytesIO(raw)) as archive:
            members = [m for m in archive.infolist() if m.filename.lower().endswith(".cod")]
            if members and raw.startswith(b"PK\x03\x04") and any(
                raw[m.header_offset:m.header_offset + 4] != b"PK\x03\x04" for m in members
            ):
                # Some sibling bundles retained offsets from a larger parent ZIP.
                # Accept the local records only if the entire COD inventory agrees.
                records = list(recover_members(raw))
                declared = sorted((m.filename, m.file_size, m.CRC) for m in members)
                actual = sorted((n, len(b), zlib.crc32(b)) for n, b in records)
                if actual != declared:
                    raise ValueError("COD local records differ from the ZIP directory")
                for child, data in records:
                    yield from modules_in(child, data, recover)
            else:
                for member in members:
                    yield from modules_in(member.filename, archive.read(member), recover)
    elif recover and raw.startswith(b"PK\x03\x04"):
        for child, data in recover_members(raw):
            yield from modules_in(child, data)
    else:
        raise ValueError(f"Invalid COD or archive: {name}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", type=Path, nargs="+")
    parser.add_argument("--recover", action="store_true", help="read CRC-verified local ZIP members if the directory is missing")
    parser.add_argument("--pack", type=Path, help="write a new ZIP of the recovered raw COD siblings")
    args = parser.parse_args()
    blobs = {}
    modules = {}
    for path in args.files:
        for data in modules_in(path.name, path.read_bytes(), args.recover):
            info = inspect(data)
            name = info["name"]
            if name in blobs and blobs[name] != data:
                raise ValueError(f"Conflicting definitions of module {name}")
            blobs[name] = data
            modules[name] = info
    if not modules:
        raise ValueError("No COD modules found")
    external = sorted({dep for info in modules.values() for dep in info["imports"]} - set(modules))
    if args.pack:
        for name in blobs:
            if not name or name in (".", "..") or any(c in name for c in "/\\:\0"):
                raise ValueError(f"Invalid archive member name {name!r}")
        with zipfile.ZipFile(args.pack, "x") as archive:
            for name, data in blobs.items():
                archive.writestr(name + ".cod", data)
    print(json.dumps(dict(modules=list(modules.values()), external=external), indent=2))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, IndexError, struct.error, OSError, zlib.error, zipfile.BadZipFile) as error:
        sys.exit(str(error))
