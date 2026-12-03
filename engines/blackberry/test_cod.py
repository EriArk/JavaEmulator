# SPDX-License-Identifier: GPL-3.0-only
import io
import struct
import zipfile
import tempfile
import unittest
from pathlib import Path

from inspect_cod import MAGIC, inspect, modules_in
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

    def test_nested_cod_with_parent_relative_offsets(self):
        inner = io.BytesIO()
        payloads = [MAGIC + b"first", MAGIC + b"second"]
        with zipfile.ZipFile(inner, "w") as archive:
            for index, payload in enumerate(payloads):
                archive.writestr(f"game-{index}.cod", payload)
        bad_offsets = bytearray(inner.getvalue())
        start = bad_offsets.index(b"PK\x01\x02")
        second = bad_offsets.index(b"PK\x01\x02", start + 4)
        for at in (start, second):
            offset = struct.unpack_from("<I", bad_offsets, at + 42)[0]
            struct.pack_into("<I", bad_offsets, at + 42, offset + 4096)
        outer = io.BytesIO()
        with zipfile.ZipFile(outer, "w") as archive:
            archive.writestr("bundle.cod", bad_offsets)
        self.assertEqual(list(modules_in("game.zip", outer.getvalue())), payloads)
        bad_offsets[second + 16] ^= 1  # directory CRC disagrees with the local member
        with self.assertRaisesRegex(ValueError, "differ from the ZIP directory"):
            list(modules_in("bundle.cod", bad_offsets))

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
            store.replace("settings", record, [0, 1], 1, 1)
            self.assertEqual(store.get("settings", record), b"\x01")
            store.remove("settings", record)
            self.assertEqual(store.next_id("settings"), record + 2)
            with self.assertRaises(LookupError):
                store.get("settings", record)
            store.db.close()

    def test_segmented_resource_offsets(self):
        from run_cod import join_resource_chunks

        parts = {"level": b"base", "__level@4": b"tail", "__level@0": b"base"}
        join_resource_chunks(parts)
        self.assertEqual(parts["level"], b"basetail")
        with self.assertRaisesRegex(ValueError, "Incomplete COD resource"):
            join_resource_chunks({"level": b"a", "__level@0": b"a", "__level@3": b"b"})

    def test_sibling_import_preserves_suite_and_rejects_conflict(self):
        import json
        from android_cod import metadata, merge, read_suite

        def module(name):
            section = bytearray(56)
            section[4] = 1
            struct.pack_into("<HH", section, 52, 56, 57 + len(name))
            section.extend(name + b"\x00" + b"1.0\x00")
            header = bytearray(44)
            header[:4] = MAGIC
            struct.pack_into("<4H", header, 36, 80, 0, len(section), 0)
            return bytes(header + section)

        with tempfile.TemporaryDirectory() as directory:
            main = Path(directory) / "first.cod"
            other = Path(directory) / "second.cod"
            main.write_bytes(module(b"Demo"))
            other.write_bytes(module(b"Demo-1"))
            self.assertEqual(
                json.loads(metadata(main))["id"], json.loads(metadata(other))["id"]
            )
            merge(main, other)
            self.assertEqual(set(read_suite(main)), {"Demo", "Demo-1"})
            saved = main.read_bytes()
            other.write_bytes(other.read_bytes() + b"revision")
            with self.assertRaisesRegex(ValueError, "Different editions"):
                merge(main, other)
            self.assertEqual(main.read_bytes(), saved)

    def test_native_touch_uses_inverse_of_presented_rotation(self):
        from types import SimpleNamespace
        from unittest.mock import Mock
        from PIL import Image
        from rim_ui import RimUi

        for host_height in (320, 360):
            with self.subTest(host_height=host_height):
                vm = SimpleNamespace(width=480, height=host_height,
                                     modules={"main": SimpleNamespace(touch_screen=True)},
                                     buffer=Image.new("RGB", (480, host_height)),
                                     has_callback=lambda *args: True, callback=Mock(),
                                     present_frame=Mock())
                ui = RimUi(vm)
                ui.screen = object()
                ui.surface.putpixel((359, 0), (10, 20, 30))
                ui.call("net.rim.device.api.ui.UiApplication", "repaint", [])
                self.assertEqual(vm.buffer.getpixel(ui.origin), (10, 20, 30))
                for kind in (3, 4, 5):
                    ui.input(kind, *ui.origin)
                touches = [call.args[2].fields for call in vm.callback.call_args_list
                           if call.args[1] == "touchEvent"]
                self.assertEqual([t["event"] for t in touches], [13569, 13573, 13571, 13574, 13570])
                self.assertTrue(all((t["x"], t["y"]) == (359, 0) for t in touches))

    def test_native_bitmap_blit_respects_clip_and_transparency(self):
        from PIL import Image
        from rim_ui import RimUi
        from midp_host import Instance
        from run_cod import Runtime

        ui = RimUi(Runtime([], 4, 4))
        source = Image.new("RGBA", (3, 2), "red")
        source.putpixel((1, 1), (100, 100, 100, 0))
        target = {"image": Image.new("RGB", (4, 4), "blue")}
        ui.draw(target, "pushContext", [1, 1, 2, 2, 1, 1])
        ui.draw(target, "drawBitmap", [0, 0, 3, 2, Instance("Bitmap", {"image": source}), 0, 0])
        ui.draw(target, "popContext", [])
        self.assertEqual(target["image"].getpixel((1, 1)), (255, 0, 0))
        self.assertEqual(target["image"].getpixel((2, 2)), (0, 0, 255))
        self.assertEqual(target["image"].getpixel((3, 1)), (0, 0, 255))

    def test_cleanup_handler_rethrows_original_guest_object_and_location(self):
        from types import SimpleNamespace
        from midp_host import GuestException, Instance
        from run_cod import Runtime

        # aload_0, athrow, then a catch-all handler with another athrow.
        code = bytes([0x3F, 0xBC, 0xBC])
        method = SimpleNamespace(owner="Screen", name="paint", end=len(code), parameters=1)
        guest = SimpleNamespace(code=code, methods={0: method},
                                handlers=lambda method, pc: [(None, 2)] if pc == 1 else [])
        error = Instance("java.lang.ArrayIndexOutOfBoundsException", {"message": "3"})
        with self.assertRaises(GuestException) as caught:
            Runtime([], 1, 1).execute(guest, 0, [error])
        self.assertIs(caught.exception.value, error)
        self.assertEqual(caught.exception.__notes__, ["Screen.paint at 0x0001", "Screen.paint at 0x0002"])

    def test_long_division_uses_java_rounding_and_overflow(self):
        from types import SimpleNamespace
        from run_cod import Runtime
        from midp_host import Long

        vm = Runtime([], 1, 1)
        for op, left, right, expected in [
            (0x81, -11, 3, -3),
            (0x83, -11, 3, -2),
            (0x81, -(1 << 63), -1, -(1 << 63)),
        ]:
            # Two long literals, the requested arithmetic opcode and lreturn.
            code = (
                b"\x27"
                + struct.pack("<q", left)
                + b"\x27"
                + struct.pack("<q", right)
                + bytes([op, 0x1E])
            )
            guest = SimpleNamespace(
                code=code, methods={0: SimpleNamespace(end=len(code), parameters=0)}
            )
            result = vm.execute(guest, 0, [])
            self.assertIsInstance(result, Long)
            self.assertEqual(result, expected)
