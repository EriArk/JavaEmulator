"""Regenerate the embedded Gamate bootstrap with cc65 (ca65 and ld65)."""
import subprocess
import tempfile
from pathlib import Path

base = Path(__file__).resolve().parent
with tempfile.TemporaryDirectory() as work:
    obj, rom = (Path(work) / name for name in ("boot.o", "boot.bin"))
    subprocess.run(["ca65", base / "cartridge.s", "-o", obj], check=True)
    subprocess.run(["ld65", "-C", base / "boot.cfg", obj, "-o", rom], check=True)
    data = rom.read_bytes()
if len(data) != 4096:
    raise ValueError("Expected one 4 KiB boot ROM")
lines = ["/* Generated from cartridge.s by generate.py. SPDX-License-Identifier: GPL-3.0-only */"]
for offset in range(0, len(data), 12):
    chunk = data[offset:offset + 12]
    if any(chunk):
        lines.append(f"[{offset}] = " + ", ".join(f"0x{v:02x}" for v in chunk) + ",")
(base / "cartridge.inc").write_text("\n".join(lines) + "\n", encoding="ascii")
