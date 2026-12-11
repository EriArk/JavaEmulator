"""Rebuild the offline KaiOS package with stable ZIP metadata."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_STORED

root = Path(__file__).resolve().parent
with ZipFile(root / "pocket-lights-1.0.0.zip", "w") as package:
    for name in ("LICENSE", "game.js", "index.html", "manifest.webmanifest"):
        entry = ZipInfo(name, date_time=(2026, 12, 11, 0, 0, 0))
        entry.create_system = 3
        entry.external_attr = 0o100644 << 16
        package.writestr(entry, (root / name).read_bytes(), compress_type=ZIP_STORED)
