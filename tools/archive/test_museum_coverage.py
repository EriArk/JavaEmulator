"""Regression checks using the reviewed catalogue and in-memory ZIP entries."""
import hashlib
import io
import json
import runpy
import unittest
from pathlib import Path
from zipfile import ZipFile

tool = runpy.run_path(str(Path(__file__).with_name('museum-coverage.py')))
directory = tool['DIR']


def package(extra=None):
    stream = io.BytesIO()
    with ZipFile(stream, 'w') as apk:
        apk.write(directory / 'catalogue.signed.json', 'assets/archive/catalogue.signed.json')
        if extra:
            apk.write(extra, 'assets/renamed.dat')
    return stream


class MuseumCoverageTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.report = tool['coverage']()

    def test_digest_after_gallery_validation(self):
        payload = (directory / 'baseline.json').read_bytes()
        self.assertEqual(self.report['baselineSha256'], hashlib.sha256(payload).hexdigest())
        tool['check_apk'](package(), self.report)

    def test_renamed_package_is_rejected(self):
        data = json.loads((directory / 'baseline.json').read_bytes())
        game = next(g for g in data['games'] if 'frames' in g)
        binary = directory.parent / 'games' / game['id'].split('.')[-1] / game['file']
        with self.assertRaisesRegex(ValueError, 'Bundled game'):
            tool['check_apk'](package(binary), self.report)


if __name__ == '__main__':
    unittest.main()
