#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Use inert crate fixtures to test the offline binding notice extraction."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import tarfile
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import bindings_notices as bindings
import cargo_cache
import credits


class BindingNotices(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name).resolve()
        self.source = self.root / 'build/source'
        self.cache = self.root / 'build/cache'
        self.output = self.root / 'build/review'
        self.cache.mkdir(parents=True)
        self.enterContext(patch.object(credits, 'ROOT', self.root))
        self.enterContext(patch.object(credits, 'PINS', self.root / 'notices.sha256'))
        self.enterContext(patch.object(cargo_cache, 'PINS', self.root / 'cargo.sha256'))
        with credits.PINS.open('x') as pins:
            for name in ('src/gles/gl_bindings/build.rs', 'src/gles/gl_bindings/lib.rs'):
                path = self.source / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(name.encode())
                print(sha256(path.read_bytes()).hexdigest(), 'source/' + name, file=pins)

        # Keep the real package names, paths and offsets. Replace only the
        # contents and corresponding digests, including the lock file pin.
        self.files = {}
        self.members = {}
        specs = {}
        for key, paths in bindings.SLICES.items():
            specs[key] = {}
            self.members[key] = {}
            for member, (start, end, output, _) in paths.items():
                ending = b'\r\n\xc2\xa9 \n'
                raw = member.encode().ljust(end - start - len(ending), b' ') + ending
                self.files[output] = raw
                self.members[key][member] = b'!' * start + raw + b'ignored'
                specs[key][member] = (start, end, output, sha256(raw).hexdigest())
        self.enterContext(patch.object(bindings, 'SLICES', specs))

    def lock(self):
        with (self.source / 'Cargo.lock').open('w') as lock:
            for (name, version), members in self.members.items():
                stem = name + '-' + version
                path = self.cache / (stem + '.crate')
                with tarfile.open(path, 'w:gz') as archive:
                    for member, raw in members.items():
                        entry = tarfile.TarInfo(stem + '/' + member)
                        if raw is None:
                            entry.type = tarfile.SYMTYPE
                            entry.linkname = 'another'
                            archive.addfile(entry)
                        else:
                            entry.size = len(raw)
                            archive.addfile(entry, BytesIO(raw))
                print('[[package]]', f'name = "{name}"', f'version = "{version}"',
                      f'source = "{cargo_cache.REGISTRY}"',
                      f'checksum = "{sha256(path.read_bytes()).hexdigest()}"', sep='\n', file=lock)
        digest = sha256((self.source / 'Cargo.lock').read_bytes()).hexdigest()
        cargo_cache.PINS.write_text(digest + '  Cargo.lock\n')

    def create(self):
        return bindings.create(self.source, self.cache, self.output)

    def test_preserves_the_three_distinct_ranges_and_refuses_overlay(self):
        self.lock()
        self.assertEqual(self.create(), self.files)
        self.assertEqual(set(self.files),
                         {'Khronos-GL-registry.txt', 'gl-rs-2015.txt', 'gl-rs-2015-2016.txt'})
        with self.assertRaisesRegex(ValueError, 'overlay'):
            self.create()
        self.assertEqual({p.name: p.read_bytes() for p in self.output.iterdir()}, self.files)

    def test_rejects_changed_lock_binding_script_and_crate(self):
        self.lock()
        for path in (self.source / 'Cargo.lock', self.source / 'src/gles/gl_bindings/build.rs',
                     self.source / 'src/gles/gl_bindings/lib.rs',
                     self.cache / 'gl_generator-0.14.0.crate', self.cache / 'khronos_api-3.1.0.crate'):
            with self.subTest(path=path):
                original = path.read_bytes()
                path.write_bytes(original + b' ')
                with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
                    self.create()
                self.assertFalse(self.output.exists())
                path.write_bytes(original)

    def test_slice_has_an_independent_pin(self):
        xml = self.members['khronos_api', '3.1.0']
        xml['api/xml/gl.xml'] = xml['api/xml/gl.xml'].replace(b'\r\n', b'\n')
        self.lock()
        with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch for .*gl.xml'):
            self.create()
        self.assertFalse(self.output.exists())

    def test_missing_or_linked_second_header_leaves_no_partial_output(self):
        members = self.members['gl_generator', '0.14.0']
        members['registry/mod.rs'] = None
        self.lock()
        with self.assertRaisesRegex(ValueError, 'regular file'):
            self.create()
        del members['registry/mod.rs']
        self.lock()
        with self.assertRaisesRegex(ValueError, 'Missing binding sources'):
            self.create()
        self.assertFalse(self.output.exists())

    def test_no_writes_to_inputs_assets_or_through_links(self):
        alias = self.root / 'build/alias'
        alias.symlink_to(self.root / 'build', target_is_directory=True)
        for parent in (self.source, self.cache, self.root, self.root / 'build/iphone/assets', alias):
            with self.subTest(parent=parent), self.assertRaisesRegex(ValueError, 'separate'):
                bindings.create(self.source, self.cache, parent / 'review')
            self.assertFalse((parent / 'review').exists())


if __name__ == '__main__':
    unittest.main()
