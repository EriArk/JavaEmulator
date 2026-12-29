# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the package checks with small ZIP fixtures and no firmware."""
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import patch
import warnings
from zipfile import ZipFile

import runtime


def archive(path, files):
    with ZipFile(path, 'w') as out:
        for name, data in files.items():
            out.writestr(name, data)
    return path


class BoardPackaging(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        constants = patch.multiple(runtime, ROOT=self.root, BUILD=self.root / 'build',
                                   SOURCES=self.root / 'build/boards/sources', PINS={}, PAYLOADS={})
        constants.start()
        self.addCleanup(constants.stop)
        self.apk = {f'assets/boards/common/{name}': data
                    for name, data in runtime.read_tree(runtime.COMMON).items()}
        self.apk['assets/webgames/session.js'] = runtime.SESSION.read_bytes()
        for board in runtime.MODULES:
            files = {name: (board + name).encode() for name in runtime.REQUIRED}
            runtime.PAYLOADS[board] = runtime.digest(files)
            runtime.write_files(runtime.assets_dir(board), files)
            self.apk.update({f'assets/boards/{board}/{name}': data for name, data in files.items()})
            sources = {'LICENSE': files['LICENSE.txt'], 'src/core.c': board.encode()}
            runtime.PINS[board] = ('repo', 'revision', runtime.digest(sources))
            runtime.write_files(runtime.SOURCES / board, sources)
        self.args = SimpleNamespace(apk=None, inputs=None, sources=None, board=None)

    def verify(self):
        with redirect_stdout(StringIO()):
            runtime.verify(self.args)

    def test_probe_checks_only_selected_runtime(self):
        (runtime.assets_dir('pico') / 'core.wasm').unlink()
        self.args.board = ['esp']
        self.verify()
        self.args.board = ['pico']
        with self.assertRaisesRegex(ValueError, 'core.wasm'):
            self.verify()
        self.args.board = None
        with self.assertRaisesRegex(ValueError, 'core.wasm'):
            self.verify()

    def test_stray_board_in_generated_assets(self):
        (runtime.assets_dir('esp').parent / 'firmware.rom').write_bytes(b'stray')
        with self.assertRaisesRegex(ValueError, 'Unexpected board'):
            self.verify()

    def test_packaged_board_files(self):
        self.args.apk = archive(self.root / 'app.zip', self.apk)
        self.verify()
        for name in self.apk:
            for replacement in (None, b'changed'):
                with self.subTest(name=name, replacement=replacement):
                    files = dict(self.apk)
                    if replacement is None:
                        del files[name]
                    else:
                        files[name] = replacement
                    archive(self.args.apk, files)
                    with self.assertRaises(ValueError):
                        self.verify()

    def test_common_files_only_as_in_rc11(self):
        self.args.apk = archive(self.root / 'incomplete.zip', {
            name: data for name, data in self.apk.items() if '/common/' in name})
        with self.assertRaisesRegex(ValueError, 'core.wasm'):
            self.verify()

    def test_foreign_and_duplicate(self):
        self.args.apk = archive(self.root / 'extra.zip', self.apk)
        with ZipFile(self.args.apk, 'a') as out:
            out.writestr('assets/boards/esp/silicon.rom', b'unwanted')
        with self.assertRaisesRegex(ValueError, 'silicon.rom'):
            self.verify()
        with warnings.catch_warnings(), ZipFile(self.args.apk, 'a') as out:
            warnings.simplefilter('ignore', UserWarning)
            out.writestr('assets/boards/pico/core.js', b'duplicate')
        with self.assertRaisesRegex(ValueError, 'duplicate'):
            self.verify()

    def test_source_round_trip(self):
        folders = SimpleNamespace(inputs=self.root / 'inputs', sources=self.root / 'sources')
        with redirect_stdout(StringIO()):
            runtime.export(folders)
        inputs, sources = runtime.read_tree(folders.inputs), runtime.read_tree(folders.sources)
        self.args.inputs = archive(self.root / 'inputs.zip', inputs)
        with self.assertRaisesRegex(ValueError, 'both'):
            self.verify()
        self.args.sources = archive(self.root / 'sources.zip', sources)
        self.verify()
        for name in ('boards/esp/src/core.c', 'boards/esp/extra.bin', 'boards/other/fixture', 'boards/pico'):
            archive(self.args.sources, {**sources, name: b'unreviewed'})
            with self.assertRaises(ValueError):
                self.verify()
        archive(self.args.sources, sources)
        del inputs['build/espboy/assets/boards/esp/LICENSE.txt']
        archive(self.args.inputs, inputs)
        with self.assertRaisesRegex(ValueError, 'LICENSE.txt'):
            self.verify()


if __name__ == '__main__':
    unittest.main()
