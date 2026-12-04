import tempfile
import unittest
import zipfile
import zlib
from pathlib import Path

from check_minigolf import IMAGE, check_directory, check_zip


class MediaTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.files = {IMAGE: b"dummy image", "data": b"dummy resource"}
        self.manifest = {k: (len(v), zlib.crc32(v)) for k, v in self.files.items()}

    def test_directory(self):
        (self.root / "Executables").mkdir()
        for name, contents in self.files.items():
            (self.root / name).write_bytes(contents)
        self.assertIsNone(check_directory(self.root, self.manifest))
        (self.root / "data").write_bytes(b"wrong resource")
        self.assertIn("CRC differs", check_directory(self.root, self.manifest))

    def test_archive_roots(self):
        path = self.root / "example.ipg"
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr("88888/" + IMAGE, self.files[IMAGE])
            archive.writestr("another/data", self.files["data"])
            archive.writestr("__MACOSX/88888/data", self.files["data"])
        self.assertIn("missing data", check_zip(path, self.manifest))
        with zipfile.ZipFile(path, "a") as archive:
            for name, data in self.files.items():
                archive.writestr("backup/Games_RO/88888/" + name, data)
        self.assertIsNone(check_zip(path, self.manifest))


if __name__ == "__main__":
    unittest.main()
