# SPDX-License-Identifier: GPL-3.0-only
"""Stage a standalone offline Hiptop game probe from separately supplied runtime files."""
import argparse
import json
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
from urllib.parse import quote
from zipfile import BadZipFile

from package import inspect, prepare


def replace_once(source, before, after):
    if source.count(before) != 1:
        raise ValueError("Unexpected websim worker revision at " + before)
    return source.replace(before, after)


def stage(websim, vendor, game, linker, output, listing=None):
    info = inspect(game)
    if output.exists():
        raise ValueError("Choose a new output directory")
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        root = Path(tmp) / "site"
        shutil.copytree(websim / "src", root / "src")
        shutil.copytree(websim / "public/skin", root / "skin")
        shutil.copyfile(websim / "index.html", root / "index.html")
        for filename in ("sampled-sound.js", "wave.js"):
            shutil.copyfile(Path(__file__).with_name(filename), root / "src" / filename)
        worker = root / "src/worker.js"
        src = replace_once(worker.read_text(), '"apps/classof09.jar"', '"apps/game.jar"')
        database = json.dumps("hiptop:" + info["name"])
        main = root / "src/main.js"
        page = replace_once(main.read_text(), 'indexedDB.deleteDatabase("websim")',
                            'indexedDB.deleteDatabase(' + database + ')')
        # Touch browsers can defer Web Audio activation until the gesture finishes.
        page = replace_once(page, 'if (unlocked) return;', 'if (unlocked && actx?.state === "running") return;')
        listener = 'document.addEventListener("pointerdown", unlock, true);'
        main.write_text(replace_once(page, listener, listener + '\ndocument.addEventListener("pointerup", unlock, true);'))
        src = replace_once(src, 'indexedDB.open("websim", 1)',
                           'indexedDB.open(' + database + ', 1)')
        src = replace_once(src, '  self.onmessage = (e) => {',
                           '  installSampledSound(natives, host, m => postMessage({type: "audio", ...m}));\n'
                           '  self.onmessage = (e) => {')
        worker.write_text('import { installSampledSound } from "./sampled-sound.js";\n' + src)

        runtime = root / "vendor"
        (runtime / "apps").mkdir(parents=True)
        for folder in ("state", "jre-lib"):
            shutil.copytree(vendor / folder, runtime / folder)
        for file in ("websim.jar", "simulator.jar", "library.jar", "rt-pack.dat", "rt.json"):
            shutil.copyfile(vendor / file, runtime / file)
        size = json.loads((runtime / "rt.json").read_text())["size"]
        chunk = 1 << 20
        if not isinstance(size, int) or size <= 0:
            raise ValueError("Invalid rt.jar size in rt.json")
        for offset in range(0, size, chunk):
            file = "rt.jar" if size <= chunk else f"rt.jar.{offset // chunk}"
            if (vendor / file).stat().st_size != min(chunk, size - offset):
                raise ValueError("Incomplete runtime chunk: " + file)
            shutil.copyfile(vendor / file, runtime / file)
        (runtime / "card-manifest.json").write_text("[]\n")
        prepare(game, runtime / "apps/game.jar", info, linker, listing)
        root.rename(output)
    return "/?autostart=" + quote(info["name"], safe="")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("websim", "vendor", "game", "output"):
        parser.add_argument(name, type=Path)
    parser.add_argument("--linker", type=Path)
    parser.add_argument("--listing", type=Path, metavar="SDK_LST")
    args = parser.parse_args()
    try:
        print(stage(args.websim, args.vendor, args.game, args.linker, args.output, args.listing))
    except (ValueError, KeyError, IndexError, struct.error, OverflowError, BadZipFile, OSError, subprocess.CalledProcessError) as err:
        parser.exit(1, f"{err}\n")
