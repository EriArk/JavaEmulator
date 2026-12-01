"""Build Mythroad's two BMP-indexed bitmap fonts from GNU Unifont 15.1.05."""
# SPDX-License-Identifier: GPL-3.0-only
import argparse
import hashlib
import tarfile
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("unifont_tar", type=Path)
parser.add_argument("assets", type=Path, help="Mythroad asset output directory")
args = parser.parse_args()
if hashlib.sha256(args.unifont_tar.read_bytes()).hexdigest() != "d275f55f4358750e0f86305b92e87b88eb330aa46c15f553d2edf047fb1c23fa":
    parser.error("Expected the GNU Unifont 15.1.05 source tarball")

large = bytearray(65536 * 32)
small = bytearray(65536 * 18)
# Centre sampling converts a 16-pixel cell to 12, keeping row and column order.
samples = [(2 * i + 1) * 16 // 24 for i in range(12)]
def narrow(row):
    bits = 0
    for x in samples:
        bits = (bits << 1) | ((row >> (15 - x)) & 1)
    return bits

narrow_rows = [narrow(row) for row in range(65536)]
with tarfile.open(args.unifont_tar) as archive:
    for table in ("unifont-base", "wqy", "hangul-syllables", "spaces"):
        source = archive.extractfile(f"unifont-15.1.05/font/plane00/{table}.hex")
        for line in source:
            key, bitmap = line.strip().split(b":")
            code = int(key, 16)
            glyph = bytes.fromhex(bitmap.decode("ascii"))
            if len(glyph) == 16:
                glyph = b"".join(bytes((row, 0)) for row in glyph)
            if len(glyph) != 32 or code > 0xFFFF:
                raise ValueError(f"Unsupported glyph in {table}: {key!r}")
            large[code * 32:(code + 1) * 32] = glyph
            rows = [narrow_rows[int.from_bytes(glyph[y * 2:y * 2 + 2], "big")] for y in samples]
            # The small UC2 table stores ASCII as 12 byte-aligned rows with
            # six bytes of padding. Wide glyphs use 144 contiguous bits.
            if code < 128:
                packed = bytes(row >> 4 for row in rows) + bytes(6)
            else:
                bits = 0
                for row in rows:
                    bits = (bits << 12) | row
                packed = bits.to_bytes(18, "big")
            small[code * 18:(code + 1) * 18] = packed

args.assets.mkdir(parents=True, exist_ok=True)
(args.assets / "gb16.uc2").write_bytes(large)
(args.assets / "gb12.uc2").write_bytes(small)
