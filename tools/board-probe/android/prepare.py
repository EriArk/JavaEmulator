#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Stage the isolated WebView probe's fixed asset list. No APK or network operations."""
from hashlib import sha256
from pathlib import Path
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
WORK = ROOT / 'build/continuation-1229'
sys.path.insert(0, str(HERE.parent))
sys.path.insert(0, str(ROOT / 'engines/thumby'))
import page
import prepare as thumby

runtime = page.runtime


def checked(data, expected):
    if sha256(data).hexdigest() != expected:
        raise ValueError(f'Unexpected input, expected SHA-256 {expected}')
    return data


def assets(stage):
    result = {'webgames/session.js': runtime.SESSION.read_bytes()}
    for name in ('board.html', 'screen.js', 'worker.js'):
        result['boards/common/' + name] = (runtime.COMMON / name).read_bytes()
    for board, module in runtime.MODULES.items():
        folder = stage / module / 'assets/boards' / board
        payload = runtime.read_tree(folder)
        runtime.validate_payload(board, payload)
        result.update({'boards/' + board + '/' + k: v for k, v in payload.items()})
        print(board, runtime.digest(payload))

    game, elf = page.esp_images()
    result['probe/display.bin'] = checked(game, 'cc059a6fb2d5740de4d05510eb267a0489f9dada5a288ff5107290ce14aee2f2')
    result['probe/reset.elf'] = checked(elf, '3b555ae0d06390bebd56508fbabcfec6f6471e7197ccde67ec9722008506f126')
    result['probe/input.uf2'] = checked(page.input_image(), '40ed0c3fba4c3e5ee91a893159c9ac87976100edb30fac9049f7d1ec1f006f3b')

    # The original Thumby probe deliberately stops at the absent boot image.
    folder = stage / 'thumby/assets'
    modules = thumby.read(folder, include=thumby.selected)
    thumby.verify_runtime(modules)
    result.update({k: v for k, v in modules.items() if k.startswith('thumby/rp2040/') or k in thumby.LICENSES.values()})
    result['thumby/littlefs.js'] = checked((folder / 'thumby/littlefs.js').read_bytes(),
                                         '1b25c82b078c6fed25e4f94d49400f1deaf8ec6c3339e3fbcc87256c430466aa')
    for name in ('licenses/thumby-littlefs.txt', 'licenses/thumby-wasm.txt'):
        result[name] = (folder / name).read_bytes()
    for name in ('thumby/index.html', 'thumby/runtime.js', 'licenses/thumby-runtime.txt'):
        result[name] = (thumby.HOST / name).read_bytes()
    return result


if __name__ == '__main__':
    stage = (ROOT / (WORK / 'stage-joint-path').read_text().strip() / 'build').resolve(strict=True)
    stage.relative_to(WORK.resolve())
    data = assets(stage)
    destination = WORK / 'board-webview-probe/assets'
    destination.parent.mkdir(exist_ok=True)
    if destination.exists():
        if runtime.read_tree(destination) != data:
            raise SystemExit('Existing probe assets differ. Move them aside before preparing fresh inputs.')
    else:
        with TemporaryDirectory(dir=destination.parent) as tmp:
            scratch = Path(tmp) / 'assets'
            runtime.write_files(scratch, data)
            scratch.rename(destination)
    print(destination.relative_to(ROOT), len(data), 'files', runtime.digest(data))
