# SPDX-License-Identifier: GPL-3.0-only
"""Offline comparisons using synthetic ELF images and in-memory ZIP entries."""
from contextlib import redirect_stderr, redirect_stdout
from io import BytesIO, StringIO
import unittest
from zipfile import ZipFile

import verify_platform as verifier


LIB = 'build/iphone/jniLibs/arm64-v8a/libSDL2.so'
ASSET = 'build/coolbar/publicAssets/licenses/test'


def elf(align=16384, flags=5, sections=0):
    header = verifier.ELF.pack(b'\x7fELF\x02\x01\x01', 3, 183, 1, 0, 64,
                               128 if sections else 0, 0, 64, 56, 1, 64, sections, 0)
    load = verifier.PROGRAM.pack(1, flags, 0, 0, 0, 128, 128, align)
    return header + load + b'abcdefgh' + bytes(64 * sections)


def compare(staged, packaged, strict=False):
    output = StringIO()
    with ZipFile(BytesIO(), 'w') as inputs, ZipFile(BytesIO(), 'w') as package:
        for archive, entries in ((inputs, staged), (package, packaged)):
            for name, data in entries:
                archive.writestr(name, data)
        with redirect_stdout(output), redirect_stderr(output):
            verifier.compare(inputs, package, strict)
    return output.getvalue()


class PlatformComparisonTest(unittest.TestCase):
    def test_strip_preserves_headers_and_load_bytes(self):
        self.assertEqual(verifier.compare_library(elf(sections=2), elf()), ('stripped', 16384))
        for changed in (elf(flags=7), elf()[:-1] + b'!', elf()[:24] + b'x' + elf()[25:]):
            with self.assertRaisesRegex(ValueError, 'differ'):
                verifier.compare_library(elf(), changed)

    def test_malformed_even_when_identical(self):
        for data in (b'', elf()[:100], elf()[:-1], elf(align=12000), elf(sections=1)[:-1],
                     elf()[:18] + b'xx' + elf()[20:], elf()[:64] + bytes(64)):
            with self.assertRaises(ValueError):
                verifier.compare_library(data, data)

    def test_alignment_policy(self):
        def check(align, strict):
            return compare([(LIB, elf(align))], [(verifier.SDL2, elf(align))], strict)
        self.assertIn('1 aligned to 16 KiB', check(16384, True))
        self.assertIn('Warning', check(4096, False))
        with self.assertRaisesRegex(ValueError, '4096'):
            check(4096, True)

    def test_public_mapping_allows_unrelated_entries(self):
        staged = [(ASSET, b'a'), ('build/iphone/sdl-java/Main.java', b'b'),
                  ('build/rp2040-boot/assets/rp2040/guest.rom', b'c'),
                  ('build/webos/assets/webos/webOSconnect_1_3.jar', b'd')]
        package = [('assets/licenses/test', b'a'), ('lib/arm64-v8a/libextra.so', b'e')]
        self.assertIn('1/1 staged other assets', compare(staged, package))

    def test_reports_all_differences(self):
        staged = [(LIB, elf()), (ASSET, b'a'), ('build/espboy/assets/boards/esp/core.js', b'b')]
        for package, reason in (([], 'Missing lib/'), ([(verifier.SDL2, elf(flags=7))], 'differ')):
            with self.assertRaises(ValueError) as error:
                compare(staged, package + [('assets/licenses/test', b'c')])
            for message in (reason, 'Different assets/licenses/test', 'Missing assets/boards/esp/core.js'):
                self.assertIn(message, str(error.exception))

    def test_duplicate_destinations_and_members(self):
        package = [('assets/licenses/test', b'a')]
        with self.assertRaisesRegex(ValueError, 'Duplicate staged'):
            compare([(ASSET, b'a'), ('build/bbk/assets/licenses/test', b'a')], package)
        with self.assertWarns(UserWarning), self.assertRaisesRegex(ValueError, 'Duplicate APK'):
            compare([(ASSET, b'a')], package * 2)


if __name__ == '__main__':
    unittest.main()
