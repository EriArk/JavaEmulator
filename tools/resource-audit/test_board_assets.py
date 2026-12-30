# SPDX-License-Identifier: GPL-3.0-only
"""Offline Archive checks for the shared RP2040 guests and original Thumby firmware."""
import json
from pathlib import Path
import unittest
from unittest.mock import patch

import audit


BRIDGE = Path('engines/thumby/bridge/build.gradle')
BASELINE = Path('archive/packages/baseline.json')
PLAYER = Path('engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyGameActivity.java')


class BoardAssetChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.src = audit.Sources()
        cls.defaults = {d['id']: d for d in audit.archive(cls.src)}

    def test_reviewed_defaults(self):
        actual = {key: (d['platform'], d['asset'], d['override'], d['size'])
                  for key, d in self.defaults.items()}
        self.assertEqual(actual, {
            'thumby.rp2040-boot': (30, 'rp2040/thumby.rom', 'thumby/system/bootrom.bin', 16384),
            'thumby.micropython': (30, 'thumby/firmware/micropython.uf2',
                                   'thumby/system/emulator-firmware.uf2', 648192),
            'picosystem.rp2040-boot': (69, 'rp2040/guest.rom', 'picosystem/system/bootrom.bin', 16384),
        })

    def reject_descriptor(self, key, field, value):
        items = self.defaults.copy()
        items[key] = {**items[key], field: value}
        data = json.dumps({'systemResources': list(items.values())})
        with self.subTest(key=key, field=field, value=value), patch.dict(self.src.text, {BASELINE: data}):
            with self.assertRaises(ValueError):
                audit.archive(self.src)

    def test_exact_names_and_paths(self):
        for key, asset in [
            ('thumby.rp2040-boot', 'rp2040/other/thumby.rom'),
            ('thumby.rp2040-boot', 'rp2040/guest-source.zip'),
            ('thumby.micropython', 'thumby/firmware/micropython.uf'),
            ('thumby.micropython', 'licenses/thumby-firmware.txt'),
            ('picosystem.rp2040-boot', 'rp2040/guest.ro'),
        ]:
            self.reject_descriptor(key, 'asset', asset)
        for key, d in self.defaults.items():
            self.reject_descriptor(key, 'platform', 69 if d['platform'] == 30 else 30)
            self.reject_descriptor(key, 'asset', Path(d['asset']).name)
            self.reject_descriptor(key, 'override', d['override'].replace('/system/', '//system/'))
            self.reject_descriptor(key, 'override', d['override'] + '.old')

    def test_size_and_provenance(self):
        for key, d in self.defaults.items():
            self.reject_descriptor(key, 'size', d['size'] + 512)
            self.reject_descriptor(key, 'sha256', '0' * 64)
            self.reject_descriptor(key, 'source', d['source'] + '/other')
            self.reject_descriptor(key, 'license', 'Unknown')

    def reject_edit(self, path, old, new):
        with self.subTest(path=path, old=old, new=new):
            before = self.src.read(path)
            self.assertIn(old, before)
            with patch.dict(self.src.text, {path: before.replace(old, new, 1)}):
                with self.assertRaises(ValueError):
                    audit.archive(self.src)

    def test_public_and_preview_guest_selection(self):
        for old, new in [
            ("'thumby.rom'", "'guest.rom'"),
            ("'guest-source.zip'", "'guest-source.zip', 'guest.rom'"),
            ("if (preview) guestFiles.add", 'guestFiles.add'),
            ("if (preview) guestFiles.add", '// if (preview) guestFiles.add'),
            ("'rp2040/' + it", "'rp2040/other/' + it"),
            ('include guestFiles.collect', 'exclude guestFiles.collect'),
            ("'build/rp2040-boot/assets'", "'build/other/assets'"),
        ]:
            self.reject_edit(BRIDGE, old, new)

    def test_firmware_must_be_copied_even_when_prebuild_checks_it(self):
        for asset in ('thumby/firmware/micropython.uf2', 'licenses/thumby-firmware.txt'):
            self.assertEqual(self.src.read(BRIDGE).count(f"'{asset}'"), 2)
            self.reject_edit(BRIDGE, f"'{asset}'", f"'{asset}.old'")

    def test_staging_and_player_paths(self):
        stage = Path('engines/rp2040-boot/stage.py')
        self.reject_edit(stage, 'args.assets / "rp2040"', 'args.assets / "other"')
        self.reject_edit(stage, 'dest / "thumby.rom"', 'dest / "wrong.rom"')
        self.reject_edit(Path('engines/thumby/firmware/build.sh'), '$out/thumby/firmware/', '$out/other/')
        self.reject_edit(Path('engines/thumby/prepare.py'), 'rp2040/thumby.rom', 'rp2040/guest.rom')
        self.reject_edit(Path('engines/thumby/prepare.py'), 'thumby/firmware/', 'thumby/other/')
        self.reject_edit(audit.CAT / 'Rp2040Boot.java', '"rp2040/" + boardImage', '"other/" + boardImage')
        self.reject_edit(PLAYER.with_name('ThumbyFirmware.java'), '"thumby/system"', '"thumby/system2"')
        self.reject_edit(PLAYER, '"thumby.rom"', '"guest.rom"')
        self.reject_edit(PLAYER, '"thumby/firmware/micropython.uf2"', '"other/micropython.uf2"')


if __name__ == '__main__':
    unittest.main()
