"""Build the four LavaX bitmap tables using native 12- and 16-pixel glyphs."""
import gzip
import sys
from pathlib import Path
from zipfile import ZipFile

def read_small_font(archive):
    glyphs = {}
    with ZipFile(archive) as bundle, bundle.open("fusion-pixel-12px-monospaced-zh_hans.bdf") as font:
        lines = iter(font)
        for line in lines:
            if line.startswith(b"ENCODING "):
                code = int(line.split()[1])
            elif line.startswith(b"BBX "):
                width, height, left, bottom = map(int, line.split()[1:])
            elif line.strip() == b"BITMAP":
                rows = [0] * 12
                for y in range(height):
                    bits = int(next(lines).strip() or b"0", 16)
                    dest_y = 10 - bottom - height + y  # BDF FONT_ASCENT is 10.
                    if 0 <= dest_y < 12:
                        for x in range(width):
                            bit = (width + 7) // 8 * 8 - x - 1
                            if bits & (1 << bit) and 0 <= left + x < 16:
                                rows[dest_y] |= 0x8000 >> (left + x)
                glyphs[code] = b"".join(row.to_bytes(2, "big") for row in rows)
    return glyphs

with gzip.open(sys.argv[1], "rt") as stream:
    large = {int(code, 16): bytes.fromhex(bits.strip())
             for code, bits in (line.split(":") for line in stream)}
small = read_small_font(sys.argv[2])

def bitmap(code, width, height):
    if height == 12:
        full = small.get(code, bytes(24))
        return full if width == 12 else full[::2]
    raw = large.get(code, b"")
    if len(raw) == 16 and width == 16:
        return b"".join(bytes((row, 0)) for row in raw)
    return raw if len(raw) == height * (width // 8) else bytes(height * (width // 8))

tables = bytearray()
for width, height in [(6, 12), (8, 16)]:
    for code in range(128):
        tables.extend(bitmap(code, width, height))
for size in (12, 16):
    for high in [*range(0xa1, 0xaa), *range(0xb0, 0xf8)]:
        for low in range(0xa1, 0xff):
            char = bytes([high, low]).decode("gb2312", "replace")
            tables.extend(bitmap(ord(char) if len(char) == 1 else -1, size, size))
Path(sys.argv[3]).write_bytes(tables)
