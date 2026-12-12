"""Pack Playdate projects with pdc, or rebuild PicoPad ZIPs from pinned source."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[1]


def pack(name, prefix, files, base):
    with ZipFile(name, 'w') as out:
        for path in sorted(files, key=lambda f: f.name.lower()):
            if path.is_file():
                item = ZipInfo(prefix + path.relative_to(base).as_posix(), (2026, 12, 12, 0, 0, 0))
                item.create_system = 3
                item.external_attr = 0o100644 << 16
                if not prefix:  # Preserve the original PicoPad test archive identities.
                    item.date_time = (2026, 11, 29, 0, 54, 36)
                    item.external_attr = 0o100600 << 16
                out.writestr(item, path.read_bytes(), compress_type=ZIP_DEFLATED)


if __name__ == '__main__':
    if len(sys.argv) == 2:
        for title in ('PicoRacer', 'PicoWing'):
            slug = title.lower()
            src = Path(sys.argv[1]) / 'games' / slug
            pack(root / slug / (title + '.zip'), '', src.iterdir(), src)
    else:
        for slug in ('tide-lock', 'sun-dial'):
            src = root / slug
            with tempfile.TemporaryDirectory() as tmp:
                pdx = Path(tmp) / (slug + '.pdx')
                subprocess.run(['pdc', '-s', str(src / 'Source'), str(pdx)], check=True)
                pack(src / (slug + '.pdx.zip'), pdx.name + '/', pdx.rglob('*'), pdx)
