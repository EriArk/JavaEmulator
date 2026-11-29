# SPDX-License-Identifier: GPL-3.0-only
import struct
import tempfile
import unittest
from pathlib import Path

from inspect_cod import MAGIC, inspect
from rms import RecordStores


class CodTests(unittest.TestCase):
    def test_literal_sibling_filename(self):
        section = bytearray(54)
        section[4] = 1
        struct.pack_into("<H", section, 52, len(section))
        section.extend(b"Suite-1\0")
        header = bytearray(44)
        header[:4] = MAGIC
        struct.pack_into("<4H", header, 36, 80, 0, len(section), 0)
        self.assertEqual(inspect(header + section)["name"], "Suite-1")

    def test_suite_records_survive_reopen(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "records.sqlite"
            store = RecordStores(path, "first")
            store.open("settings", True)
            record = store.add("settings", [0, -1, 42], 1, 2)
            store.db.close()

            other = RecordStores(path, "second")
            other.open("settings", True)
            self.assertEqual(other.count("settings"), 0)
            other.delete("settings")
            other.db.close()

            store = RecordStores(path, "first")
            store.open("settings", False)
            self.assertEqual(store.get("settings", record), b"\xff*")
            self.assertEqual(store.add("settings", [], 0, 0), record + 1)
            store.db.close()
