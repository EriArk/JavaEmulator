"""Stage the compiled engine, guest system files and component notices."""
import argparse
import json
import shutil
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('micropython', type=Path)
parser.add_argument('output', type=Path)
args = parser.parse_args()
mp = args.micropython
engine = mp / 'TinyCircuits-Tiny-Game-Engine'
target = args.output / 'color'
target.mkdir(parents=True, exist_ok=True)
for source, dest in [('micropython.mjs', 'micropython.js'), ('micropython.wasm', 'micropython.wasm')]:
    shutil.copyfile(mp / 'ports/webassembly/build-standard' / source, target / dest)
files = []
for file in sorted((engine / 'filesystem/system').rglob('*')):
    if file.is_file():
        rel = file.relative_to(engine / 'filesystem')
        (target / rel.parent).mkdir(parents=True, exist_ok=True)
        shutil.copyfile(file, target / rel)
        files.append(rel.as_posix())
(target / 'system.json').write_text(json.dumps(files))
licenses = args.output / 'licenses'
licenses.mkdir(exist_ok=True)
for name, path in [('micropython', mp / 'LICENSE'), ('tiny-game-engine', engine / 'LICENSE.txt')] + [
    (name, engine / 'lib' / name / 'LICENSE') for name in ('cglm','bm8563','FastNoiseLite')
]:
    shutil.copyfile(path, licenses / ('color-' + name + '.txt'))

# These notices live in the library source headers in the pinned snapshot.
with (licenses / 'color-libraries.txt').open('wb') as out:
    out.write(b'AbyssME changes to Tiny Game Engine, 2026-12-26\n'
              b'The WebAssembly build uses an offline audio mixer, a host clock and a cooperative\n'
              b'event loop for frame delivery and pause. See engines/thumby/color/native/engine.patch\n'
              b'and mixer.inc in the corresponding application source.\n')
    for name in ('lib/uzlib/tinflate.c', 'lib/oofatfs/ff.h', 'lib/crypto-algorithms/sha256.c',
                 'ports/webassembly/main.c'):
        out.write(('\nMicroPython ' + name + '\n\n').encode())
        out.write((mp / name).read_bytes().split(b'\n#', 1)[0])
    # The 2023 notice in the compiled header differs from the 2020 LICENSE.
    header = (engine / 'lib/FastNoiseLite/C/FastNoiseLite.h').read_bytes()
    notice, end, _ = header.partition(b'\n// SOFTWARE.')
    if not end:
        raise ValueError('Missing FastNoiseLite header license')
    out.write(b'\nFastNoiseLite C/FastNoiseLite.h\n\n' + notice + end + b'\n')
