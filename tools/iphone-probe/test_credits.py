#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the opt-in native credits with inert bytes and the existing archive checks."""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import credits
from offline import check
import iphone_candidate
import prepare_platform


class Credits(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name).resolve()
        self.source = self.root / 'build/checkout'
        self.dest = self.root / 'build/experiment/credits'
        self.pins = self.root / 'notice-inputs.sha256'
        self.enterContext(patch.object(credits, 'ROOT', self.root))
        self.enterContext(patch.object(credits, 'PINS', self.pins))
        self.files = {
            'vendor/SDL/src/video/yuv2rgb/LICENSE': b'one\r\n\r\n',
            'vendor/openal-soft/BSD-3Clause': b'two \xc2\xa9 \nno final newline',
        }
        self.expected = {
            'build/iphone/assets/licenses/iphone/SDL-yuv2rgb.txt': b'one\r\n\r\n',
            'build/iphone/assets/licenses/iphone/OpenAL-Soft-BSD-3Clause.txt': b'two \xc2\xa9 \nno final newline',
        }
        with self.pins.open('x') as pins:
            for name, data in self.files.items():
                path = self.source / name
                path.parent.mkdir(parents=True)
                path.write_bytes(data)
                print(sha256(data).hexdigest(), 'source/' + name, file=pins)
            print('0' * 64, 'assets/licenses/iphone/SDL.txt', file=pins)

    def test_bytes_and_existing_archive_writer(self):
        self.assertEqual(credits.create(self.source, self.dest), self.expected)
        self.assertEqual({p.name: p.read_bytes() for p in self.dest.iterdir()},
                         {Path(k).name: v for k, v in self.expected.items()})
        old = {credits.PREFIX + 'SDL.txt': b'original'}
        additions = credits.verified_inputs(self.source, self.dest, old)
        self.assertEqual(additions, self.expected)
        self.assertEqual(len(old), 1)
        # The writer gets a checked byte snapshot, independent of later directory changes.
        (self.dest / 'SDL-yuv2rgb.txt').write_bytes(b'changed')
        archive = self.root / 'tiny.zip'
        digest = prepare_platform.write(archive, {**old, **additions}).split()[0]
        pins = {k: sha256(v).hexdigest() for k, v in {**old, **self.expected}.items()}
        sources = {}
        iphone_candidate.record({'inputs': pins, 'sources': {}}, sources, archive, digest)
        self.assertEqual(json.loads(sources[iphone_candidate.REPORT])['inputs'], pins)
        with self.assertRaisesRegex(ValueError, 'Unexpected iPhone member'):
            iphone_candidate.verify(archive, {k: pins[k] for k in old}, check.PREFIX)

    def test_closed_bundle_and_collision(self):
        credits.create(self.source, self.dest)
        for name in self.expected:
            path = self.dest / Path(name).name
            with self.assertRaisesRegex(ValueError, 'replace'):
                credits.verified_inputs(self.source, self.dest, [name.upper()])
            path.write_bytes(b'changed')
            with self.assertRaisesRegex(ValueError, 'Changed'):
                credits.verified_inputs(self.source, self.dest)
            path.unlink()
            with self.assertRaisesRegex(ValueError, 'inventory'):
                credits.verified_inputs(self.source, self.dest)
            path.symlink_to(self.source / next(k for k, v in self.files.items() if v == self.expected[name]))
            with self.assertRaisesRegex(ValueError, 'unlinked'):
                credits.verified_inputs(self.source, self.dest)
            path.unlink()
            path.write_bytes(self.expected[name])
        (self.dest / 'extra').mkdir()
        with self.assertRaisesRegex(ValueError, 'inventory'):
            credits.verified_inputs(self.source, self.dest)

    def test_pin_and_source_drift(self):
        pins = self.pins.read_text().splitlines(keepends=True)
        for lines in (pins[1:], pins + pins[:1]):
            self.pins.write_text(''.join(lines))
            with self.assertRaisesRegex(ValueError, 'pin'):
                credits.create(self.source, self.dest)
        self.pins.write_text(''.join(pins))
        for name, data in self.files.items():
            path = self.source / name
            path.write_bytes(data + b' ')
            with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
                credits.create(self.source, self.dest)
            path.unlink()
            with self.assertRaisesRegex(ValueError, 'unlinked'):
                credits.create(self.source, self.dest)
            path.write_bytes(data)
        self.assertFalse(self.dest.exists())
        vendor = self.source / 'vendor'
        vendor.rename(self.root / 'elsewhere')
        vendor.symlink_to(self.root / 'elsewhere')
        with self.assertRaisesRegex(ValueError, 'unlinked'):
            credits.create(self.source, self.dest)

    def test_separate_output_and_no_overlay(self):
        stage = self.root / 'build/old-stage'
        (stage / 'assets/licenses/iphone').mkdir(parents=True)
        for target in (self.root / 'tracked', self.source / 'credits', stage / 'credits',
                       self.root / 'build/iphone/credits', self.root / 'build/new/assets/credits'):
            with self.subTest(target=target), self.assertRaises(ValueError):
                credits.create(self.source, target)
            self.assertFalse(target.exists())
        with patch.object(credits, 'compare', side_effect=ValueError('readback')):
            with self.assertRaisesRegex(ValueError, 'readback'):
                credits.create(self.source, self.dest)
        self.assertFalse(self.dest.exists())
        credits.create(self.source, self.dest)
        with self.assertRaisesRegex(ValueError, 'overlay'):
            credits.create(self.source, self.dest)

    def test_existing_stage_still_rejects_additions(self):
        stage = self.root / 'build/iphone'
        with ZipFile(BytesIO(), 'w') as reference:
            for name in check.OUTPUTS:
                reference.writestr(check.PREFIX + name, b'inert')
                path = stage / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(b'inert')
            for name, data in self.expected.items():
                path = self.root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
            with self.assertRaisesRegex(ValueError, 'Changed iPhone inventory'):
                check.check_stage(reference, stage, self.source)


if __name__ == '__main__':
    unittest.main()
