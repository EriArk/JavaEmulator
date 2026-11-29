"""Restore the pinned local PicoPad runtime and its sound effects."""
import hashlib
import os
from pathlib import Path
import tempfile
from urllib.request import urlopen

root = Path(__file__).resolve().parent
assets = root / "assets/picopad"
vendor = "https://picogame.makerclass.cz/play/vendor/micropython."
audio = "https://raw.githubusercontent.com/MakerClassCZ/picogame/11c4a657f649314aa88590c696cc36aa2460221a/docs/audio/"

for line in (root / "runtime-files.sha256").read_text().splitlines():
    checksum, name = line.split()
    dest = assets / name
    if dest.is_file() and hashlib.sha256(dest.read_bytes()).hexdigest() == checksum:
        continue
    url = {"pico-vm.js": vendor + "mjs?v=r026", "pico-vm.wasm": vendor + "wasm?v=r026"}.get(name, audio + name)
    with urlopen(url, timeout=60) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise ValueError(f"Checksum mismatch for {name}")
    with tempfile.NamedTemporaryFile(dir=assets, delete=False) as temp:
        temp.write(data)
    os.replace(temp.name, dest)
