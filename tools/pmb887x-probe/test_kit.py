#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline tests with generated source files and temporary manifest locks."""
import hashlib
import json
import os
from pathlib import Path
import struct
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
import warnings
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile, ZipInfo

import kit


class KitTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(self.enterContext(TemporaryDirectory()))
        self.cache = self.root / 'cache'
        self.archive = self.root / 'sources.zip'
        self.out = self.root / 'restored'
        self.copy = self.root / 'copy.zip'
        self.enterContext(patch.object(kit.sources, 'download', side_effect=AssertionError('Network access')))
        locks = {}
        for key, names in {'q': ['scripts/check.py', 'VERSION'], 'b': ['LICENSE'],
                           'k': ['data/keymaps.csv'], 't': ['src/tomlc17.c']}.items():
            rows = []
            for name in names:
                path = self.cache / key / name
                path.parent.mkdir(parents=True, exist_ok=True)
                data = f'Generated {key}/{name}\n'.encode()
                path.write_bytes(data)
                oid = hashlib.sha1(f'blob {len(data)}\0'.encode() + data).hexdigest()
                rows.append(dict(type='blob', mode='100644', path=name, size=len(data), sha=oid))
            # As in a full Git tree, excluded rows and API fields are metadata only.
            rows.append(dict(type='blob', mode='120000', path='omitted', url='do not copy'))
            tree = dict(sha=kit.sources.PINS[key][1], tree=rows, truncated=False, url='do not copy')
            (self.cache / (key + 'tree.json')).write_text(json.dumps(tree))
            selected = kit.sources.entries(key, tree)
            locks[key] = hashlib.sha256(kit.sources.manifest(selected)).hexdigest()
        self.enterContext(patch.object(kit.sources, 'LOCK', locks))
        self.pin = kit.export(self.cache, self.archive)
        with ZipFile(self.archive) as archive:
            self.entries = {name: archive.read(name) for name in archive.namelist()}

    def reject_cache(self):
        output = self.root / 'unexpected.zip'
        with self.assertRaises((OSError, ValueError)):
            kit.export(self.cache, output)
        self.assertFalse(output.exists())

    def reject_zip(self, data, reason=''):
        self.copy.write_bytes(data)
        # Supply the *new* digest. The inner source and archive checks must still fail.
        pin = hashlib.sha256(data).hexdigest()
        before = set(self.root.iterdir())
        with self.assertRaisesRegex(ValueError, reason):
            kit.verify(self.copy, pin)
        with self.assertRaisesRegex(ValueError, reason):
            kit.restore(self.copy, pin, self.out)
        self.assertEqual(set(self.root.iterdir()), before)
        self.assertFalse(self.out.exists())

    def repack(self, items, *, mode=0o100644, method=ZIP_STORED):
        with warnings.catch_warnings(), ZipFile(self.copy, 'w') as archive:
            warnings.filterwarnings('ignore', message='Duplicate name')
            for name, data in items:
                entry = ZipInfo(name)
                entry.external_attr = mode << 16
                archive.writestr(entry, data, compress_type=method)
        return self.copy.read_bytes()

    def test_canonical_round_trip(self):
        self.assertEqual(self.pin, hashlib.sha256(self.archive.read_bytes()).hexdigest())
        self.assertNotIn(b'do not copy', self.archive.read_bytes())
        self.assertEqual(len(self.entries), 9)
        self.assertEqual(kit.verify(self.archive, self.pin), 5)
        self.assertEqual(kit.restore(self.archive, self.pin, self.out), 5)
        plan = kit.sources.inventory(self.out, False)
        self.assertEqual(plan, kit.sources.inventory(self.cache, False))
        for key, rows in plan.items():
            self.assertEqual(len(json.loads(self.entries[key + 'tree.json'])['tree']), len(rows))
            for row in rows:
                self.assertEqual(kit.sources.read_source(self.out, key, row, False),
                                 (self.cache / key / row[0]).read_bytes())
        self.assertEqual(kit.export(self.out, self.copy), self.pin)
        self.assertEqual(self.copy.read_bytes(), self.archive.read_bytes())

    def test_cache_must_match_exactly(self):
        for extra in ('receipt.sha256', 'q/hw/arm/pmb887x/gen/brom.c', 'q/.gitmodules', 'b/other'):
            with self.subTest(extra=extra):
                path = self.cache / extra
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(b'generated')
                self.reject_cache()
                path.unlink()
                while not any(path.parent.iterdir()):
                    path = path.parent
                    path.rmdir()
        (self.cache / 'empty').mkdir()
        self.reject_cache()
        (self.cache / 'empty').rmdir()
        path = self.cache / 'q/VERSION'
        data = path.read_bytes()
        for wrong in (data[:-1], data + b'x', b'x' * len(data)):
            path.write_bytes(wrong)
            self.reject_cache()
        path.unlink()
        self.reject_cache()

    def test_cache_links_and_special_files(self):
        for name in ('qtree.json', 'q/VERSION', 'q/scripts'):
            with self.subTest(name=name):
                path = self.cache / name
                saved = self.root / 'saved'
                path.rename(saved)
                path.symlink_to(saved)
                self.reject_cache()
                path.unlink()
                if saved.is_file():
                    os.link(saved, path)
                    self.reject_cache()
                    path.unlink()
                saved.rename(path)
        (self.cache / 'q/VERSION').unlink()
        os.mkfifo(self.cache / 'q/VERSION')
        self.reject_cache()

    def test_no_output_overlap_or_replacement(self):
        self.out.mkdir()
        with self.assertRaises(FileExistsError):
            kit.restore(self.archive, self.pin, self.out)
        marker = self.out / 'keep'
        marker.write_bytes(b'original')
        with self.assertRaises(FileExistsError):
            kit.restore(self.archive, self.pin, self.out)
        with self.assertRaises(FileExistsError):
            kit.export(self.cache, marker)
        self.assertEqual(marker.read_bytes(), b'original')
        with self.assertRaises(ValueError):
            kit.export(self.cache, self.cache / 'kit.zip')
        self.copy.symlink_to(self.root / 'missing')
        for action in (lambda: kit.export(self.cache, self.copy),
                       lambda: kit.restore(self.archive, self.pin, self.copy)):
            with self.assertRaises(FileExistsError):
                action()
        self.assertTrue(self.copy.is_symlink())

    def test_linked_roots_and_archives(self):
        alias = self.root / 'alias'
        alias.symlink_to(self.root)
        self.copy.symlink_to(self.archive)
        for action in (lambda: kit.export(alias / 'cache', self.out),
                       lambda: kit.export(self.cache, alias / 'kit.zip'),
                       lambda: kit.restore(self.archive, self.pin, alias / 'out'),
                       lambda: kit.verify(alias / self.archive.name, self.pin),
                       lambda: kit.verify(self.copy, self.pin)):
            with self.assertRaises(ValueError):
                action()
        self.copy.unlink()
        os.link(self.archive, self.copy)
        with self.assertRaises(ValueError):
            kit.verify(self.copy, self.pin)

    def test_outputs_created_during_validation_survive(self):
        read = kit.read_archive

        def competing_writer(stream, stage=None):
            count = read(stream, stage)
            if stage is None:
                self.copy.write_bytes(b'other export')
            else:
                self.out.mkdir()
            return count

        with patch.object(kit, 'read_archive', competing_writer):
            with self.assertRaises(FileExistsError):
                kit.export(self.cache, self.copy)
            with self.assertRaises(FileExistsError):
                kit.restore(self.archive, self.pin, self.out)
        self.assertEqual(self.copy.read_bytes(), b'other export')
        self.assertEqual(list(self.out.iterdir()), [])

    def test_stale_receipt_or_wrong_pin(self):
        for pin in ('', '0' * 64, self.pin + '  sources.zip', 'z' * 64):
            with self.subTest(pin=pin), self.assertRaisesRegex(ValueError, 'SHA-256'):
                kit.restore(self.archive, pin, self.out)
            self.assertFalse(self.out.exists())
        with patch.dict(kit.sources.LOCK, q='0' * 64):
            self.reject_cache()
            with self.assertRaisesRegex(ValueError, 'selection'):
                kit.verify(self.archive, self.pin)
        with patch.dict(kit.sources.PINS, q=('generated', '0' * 40)):
            self.reject_cache()
            with self.assertRaisesRegex(ValueError, 'upstream tree'):
                kit.verify(self.archive, self.pin)

    def test_malformed_indexes_and_disguised_metadata(self):
        name = 'qtree.json'
        raw = self.entries[name]
        tree = json.loads(raw)
        for invalid in (b'{', b'{}', b'{"tree":null}', raw.replace(b'{"sha"', b'{"sha":"x","sha"', 1),
                        raw.replace(b'false', b'true'), raw.replace(b'100644', b'100755'),
                        raw.replace(b'VERSION', b'../VERSION'), raw.replace(b'VERSION', b'scripts/check.py')):
            with self.subTest(invalid=invalid[:60]):
                (self.cache / name).write_bytes(invalid)
                self.reject_cache()
                self.reject_zip(self.repack({**self.entries, name: invalid}.items()))
        for extra in (dict(tree, url='extra'), dict(tree, tree=tree['tree'] + [
                dict(type='blob', mode='100644', path='omitted.bin', size=1, sha='0' * 40)])):
            data = json.dumps(extra, sort_keys=True, separators=(',', ':')).encode() + b'\n'
            self.reject_zip(self.repack({**self.entries, name: data}.items()), 'canonical')

    def test_blob_id_and_length_with_new_crc_and_digest(self):
        name = 'q/VERSION'
        data = self.entries[name]
        for wrong, reason in ((data[:-1], 'size'), (data + b'x', 'size'), (b'x' * len(data), 'Git blob')):
            self.reject_zip(self.repack({**self.entries, name: wrong}.items()), reason)

    def test_unexpected_names_and_duplicates(self):
        items = list(self.entries.items())
        _, data = items[-1]
        for name in ('../outside', '/absolute', 't/./file', 't//file', 't\\file', 'T/src/tomlc17.c',
                     'C:/file', 'q/VERSION', 't/', 'receipt.sha256', 'q/hw/arm/pmb887x/gen/dsp_rom.c'):
            with self.subTest(name=name):
                self.reject_zip(self.repack(items[:-1] + [(name, data)]))
        self.reject_zip(self.repack(items + [items[0]]))
        self.reject_zip(self.repack(items[:-1]))
        self.reject_zip(self.archive.read_bytes().replace(b'q/VERSION', b'q/VER\x00ION'))
        self.assertFalse((self.root / 'outside').exists())

    def test_zip_structure_and_bounds(self):
        items = self.entries.items()
        self.reject_zip(self.repack(items, mode=0o120777), 'directory')
        self.reject_zip(self.repack(items, method=ZIP_DEFLATED), 'attributes')
        data = self.archive.read_bytes()
        for wrong in (data[:-1], b'other' + data, data + b'other',
                      data.replace(b'Generated', b'generated', 1), data.replace(b'btree.json', b'x' * 10, 1)):
            self.reject_zip(wrong)
        huge = bytearray(data)
        struct.pack_into('<II', huge, 18, 0xffffffff, 0xffffffff)
        self.reject_zip(huge, 'size')
        with patch.object(kit, 'MAX_ZIP', len(data) - 1):
            self.reject_zip(data, 'oversized')
            self.reject_cache()


if __name__ == '__main__':
    unittest.main()
