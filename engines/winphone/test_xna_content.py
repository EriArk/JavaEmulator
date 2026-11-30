# SPDX-License-Identifier: GPL-3.0-only
import tempfile
import unittest
from pathlib import Path
from zipfile import BadZipFile, ZipFile

from xna_content import stage


class XnaContentTest(unittest.TestCase):
    def package(self, directory, name):
        path = Path(directory) / "game.xap"
        with ZipFile(path, "w") as archive:
            archive.writestr("WMAppManifest.xml", '<Deployment><App RuntimeType="XNA"/></Deployment>')
            archive.writestr(name, b"asset")
        return path

    def test_original_windows_central_directory_spelling(self):
        with tempfile.TemporaryDirectory() as directory:
            archive = self.package(directory, "Content/Sound/shot.xnb")
            data = archive.read_bytes()
            offset = data.index(b"PK\x01\x02")
            archive.write_bytes(data[:offset] + data[offset:].replace(b"Content/Sound/shot.xnb",
                                                                       b"Content\\Sound\\shot.xnb"))
            dest = Path(directory) / "stage"
            self.assertEqual(stage(archive, dest), 1)
            self.assertEqual((dest / "Content/Sound/shot.xnb").read_bytes(), b"asset")
            with self.assertRaises(FileExistsError):
                stage(archive, dest)

    def test_mismatched_member_and_parent_traversal(self):
        with tempfile.TemporaryDirectory() as directory:
            dest = Path(directory) / "stage"
            archive = self.package(directory, "Content/a.xnb")
            data = archive.read_bytes().replace(b"Content/a.xnb", b"Content/b.xnb", 1)
            archive.write_bytes(data)
            with self.assertRaises(BadZipFile):
                stage(archive, dest)
            archive = self.package(directory, "Content\\..\\elsewhere")
            with self.assertRaises(ValueError):
                stage(archive, dest)
            self.assertFalse(dest.exists())
            self.assertFalse((Path(directory) / "elsewhere").exists())


if __name__ == "__main__":
    unittest.main()
