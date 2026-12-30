#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the offline checks using a completed cargo_graph.py run."""
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest

from cargo_cache import PINS, archives, collect, packages
from cargo_graph import validate


class OfflineChecks(unittest.TestCase):
    def setUp(self):
        self.root = work / 'touchHLE'
        self.tree = (work / 'tree.txt').read_text()
        self.metadata = json.loads((work / 'metadata.json').read_bytes())

    def test_recorded_graph(self):
        self.assertEqual(validate(self.root, self.tree, self.metadata),
                         (work / 'resolved.tsv').read_text())

    def test_changed_lock(self):
        with TemporaryDirectory(dir=work.parent) as tmp:
            for line in PINS.read_text().splitlines():
                _, name = line.split()
                dest = Path(tmp) / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes((self.root / name).read_bytes())
            with (Path(tmp) / 'Cargo.lock').open('ab') as lock:
                lock.write(b'\n')
            with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch for Cargo.lock'):
                packages(Path(tmp))

    def test_missing_and_corrupt_source(self):
        locked = packages(self.root)
        with TemporaryDirectory(dir=work.parent) as tmp:
            cache = Path(tmp)
            with self.assertRaisesRegex(FileNotFoundError, 'Missing locked archives'):
                collect(locked, cache, [], False)
            name, _, _ = next(archives(locked))
            (cache / name).write_bytes(b'corrupt')
            with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
                collect(locked, cache, [], False)

    def test_other_git_revision(self):
        sdl = next(p for p in self.metadata['packages'] if p['name'] == 'sdl2')
        sdl['source'] = sdl['source'].split('#')[0] + '#' + '0' * 40
        with self.assertRaisesRegex(ValueError, 'Unlocked source'):
            validate(self.root, self.tree, self.metadata)

    def test_bundled_sdl_in_tree(self):
        tree = self.tree.replace('|default,hidapi|', '|bundled,default,hidapi|')
        with self.assertRaisesRegex(ValueError, 'Unexpected features for sdl2'):
            validate(self.root, tree, self.metadata)

    def test_metadata_features(self):
        for name, features in [('sdl2-sys', ['default', 'static-link']),
                               ('touchHLE_openal_soft_wrapper', [])]:
            with self.subTest(name=name):
                key = next(p['id'] for p in self.metadata['packages'] if p['name'] == name)
                node = next(n for n in self.metadata['resolve']['nodes'] if n['id'] == key)
                original = node['features']
                node['features'] = features
                with self.assertRaisesRegex(ValueError, f'Unexpected features for {name}'):
                    validate(self.root, self.tree, self.metadata)
                node['features'] = original


if __name__ == '__main__':
    work = Path(sys.argv.pop(1)).resolve()
    unittest.main()
