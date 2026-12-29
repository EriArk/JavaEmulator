# SPDX-License-Identifier: GPL-3.0-only
"""Stage the pinned Little Game Engine SDK runtime for an offline build."""
import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'boards'))
import support

parser = argparse.ArgumentParser()
parser.add_argument("sdk", type=Path)
parser.add_argument("assets", type=Path)
args = parser.parse_args()
files = support.sources('lge', args.sdk)
out = args.assets / "espboy"
out.mkdir(parents=True, exist_ok=True)
# Stage pristine sources from Git. Route EEPROM writes through the host's
# synchronous storage bridge and expose lifecycle control over the sound context.
for name in ("cpu.js", "sound.js", "font.js"):
    script = files[name].decode("utf-8", errors="replace")
    if name == "cpu.js":
        script = script.replace("reg[r1] = globalJKey;", "reg[r1] = readButtons();")
        script = script.replace("localStorage[name] = array;", "localStorage.setItem(name, array.join(','));")
        script = script.replace("localStorage[name]", "localStorage.getItem(name)")
    if name == "sound.js":
        script = script.replace("initAudio: initAudio,", "initAudio: initAudio, active(on) { if (audio) on ? audio.resume() : audio.suspend(); },")
        script = script.replace("while (c != 0) {", "while (c && i < 65536) {")
    (out / name).write_bytes(script.encode("utf-8"))
licenses = args.assets / "licenses"
licenses.mkdir(exist_ok=True)
(licenses / "espboy-lge-bsd.txt").write_bytes(files["LICENSE"])
