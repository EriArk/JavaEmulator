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
    def test_cod_float_opcodes_preserve_ieee_bits(self):
        import math
        from run_cod import real_bits, real_value, real_instruction

        for double in (False, True):
            stack = [real_bits(1.5, double), real_bits(2.0, double)]
            real_instruction(int(double), stack)
            self.assertEqual(real_value(stack.pop(), double), 3.5)
            stack = [real_bits(1.0, double), real_bits(-0.0, double)]
            real_instruction(6 + double, stack)
            self.assertEqual(real_value(stack.pop(), double), -math.inf)
        stack = [real_bits(math.nan, False)]
        real_instruction(16, stack)
        self.assertEqual(stack, [0])

    def test_atc_explicit_alpha_and_clipped_edge(self):
        from cod_gles import atc_rgba
        # Pixel 0 uses red endpoint 0 and zero alpha, pixel 1 blue endpoint 3.
        block = struct.pack("<QHHI", 0xf0, 0x7c00, 0x001f, 3 << 2)
        self.assertEqual(atc_rgba(block, 2, 1, True), bytes((255,0,0,0,0,0,255,255)))
        with self.assertRaises(ValueError):
            atc_rgba(block, 5, 1, True)

    def test_gles_index_bounds_include_stride_and_texture_unit(self):
        from cod_gles import GameGL
        gl = GameGL.__new__(GameGL)
        gl.enabled = {(0x8074, 0), (0x8078, 0x84c1)}
        gl.arrays = {(0x8074, 0): (bytes(24), 12, 12),
                     (0x8078, 0x84c1): (bytes(16), 8, 8)}
        gl.check_draw(1)
        with self.assertRaises(ValueError):
            gl.check_draw(2)

    def test_unrolled_matrix_fast_path_matches_guest_rounding_and_aliasing(self):
        from cod_matrix import BODY, matrix_methods
        from cod_runtime import Method
        from midp_host import Instance
        from run_cod import Runtime, real_bits
        class Module:
            code = bytes.fromhex("0e406300584163005967005a") + BODY
            relocations = {}
            methods = {0: Method("Matrix", "multiply", 0, len(code), 3, 0, 0)}
        module = Module()
        vm = Runtime([], 2, 2)
        a = [real_bits((i - 7) * 0.177, False) for i in range(16)]
        b = [real_bits((2 - i) * 713.124, False) for i in range(16)]
        for alias in (False, True):
            def run():
                left = Instance("Matrix", {0: a.copy()})
                out = left if alias else Instance("Matrix", {0: [0] * 16})
                vm.execute(module, 0, [out, left, Instance("Matrix", {0: b.copy()})])
                return out.fields[0]
            vm.matrices.clear()
            expected = run()
            vm.matrices[module, 0] = matrix_methods(module)[0]
            self.assertEqual(run(), expected)

    def test_widening_loop_matches_signed_bytes_and_falls_back_for_short_source(self):
        from cod_runtime import Method
        from midp_host import GuestException
        from run_cod import Runtime, vertex_copy_loops

        class Module:
            # target[i] = (short)(byte)source[i], returning the final i
            code = bytes.fromhex("23 4f 39 40 a7 99 0d 40 39 3f 39 ac 72 b4 "
                                 "78 02 01 a1 f0 39 18")
            relocations = {}
            methods = {0: Method("Game", "copy", 0, len(code), 2, 0, 0)}
            def handlers(self, method, pc):
                return ()

        module = Module()
        vm = Runtime([], 2, 2)
        vm.copy_loops[module] = {}
        for fast in (False, True):
            vm.vertex_loops[module] = vertex_copy_loops(module) if fast else {}
            target = [0] * 4
            self.assertEqual(vm.execute(module, 0, [bytes([127, 128, 255, 0]), target]), 4)
            self.assertEqual(target, [127, -128, -1, 0])
            with self.assertRaises(GuestException):
                vm.execute(module, 0, [bytes([23]), target])
            self.assertEqual(target[0], 23)

    def test_vertex_copy_respects_offset_relocated_field_and_overlap(self):
        from cod_runtime import Method
        from midp_host import Instance
        from run_cod import Runtime, vertex_copy_loops

        class Module:
            # this.buffer[i] = source[i-start] for start <= i < end
            code = bytes.fromhex("39 51 3b 3a 99 0f 67 07 3b 40 3b 39 7c ad b5 "
                                 "78 04 01 a1 ef 3b 18")
            relocations = {7: 24}
            methods = {0: Method("Game", "set", 0, len(code), 4, 0, 0)}

        module = Module()
        vm = Runtime([], 2, 2)
        vm.copy_loops[module] = {}
        for fast in (False, True):
            loops = vertex_copy_loops(module)
            self.assertIn(4, loops)
            vm.vertex_loops[module] = loops if fast else {}
            obj = Instance("Game", {24: [0, 0, 0, 0]})
            self.assertEqual(vm.execute(module, 0, [obj, [-32768, 32767], 1, 3]), 3)
            self.assertEqual(obj.fields[24], [0, -32768, 32767, 0])
            obj.fields[24] = [2, 3, 4, 5]
            vm.execute(module, 0, [obj, obj.fields[24], 1, 4])
            self.assertEqual(obj.fields[24], [2, 2, 2, 2])

    def test_wide_field_does_not_overwrite_low_slot(self):
        from types import SimpleNamespace
        from midp_host import Instance
        from run_cod import Runtime
        # this.low = 1; this.wide = 5; return this.wide
        code = bytes((0x3f,0x2c,0x5f,0,0x3f,0x24,5,0x60,0,0x1a,0))
        mod = SimpleNamespace(code=code, relocations={},
                              methods={0: SimpleNamespace(parameters=1, end=len(code))})
        obj = Instance("Game")
        self.assertEqual(Runtime([], 2, 2).execute(mod, 0, [obj]), 5)
        self.assertEqual(obj.fields, {0: 1, 256: 5})

    def test_cod_tableswitch_default_and_signed_lower_bound(self):
        from types import SimpleNamespace
        from run_cod import Runtime

        # low=-2, labels for default, -1 and 0; each target returns its own marker.
        table = bytes([0x37, 0x2f]) + struct.pack("<Hi3h", 3, -2, 6, 6, 6)
        code = table + bytes([0x15, 42, 0x15, 12, 0x15, 13])
        mod = SimpleNamespace(code=code, methods={0: SimpleNamespace(parameters=1, end=len(code))})
        vm = Runtime([], 2, 2)
        for selector, expected in ((-128,42), (-2,42), (-1,12), (0,13), (1,42)):
            self.assertEqual(vm.execute(mod, 0, [selector]), expected)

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

    def test_sleeping_sensor_worker_returns_control_to_game(self):
        from run_cod import Runtime
        vm = Runtime([], 2, 2)
        vm.guest_clock = lambda: vm.elapsed_sleep
        events = []
        def callback(target, method):
            if target == "game":
                vm.threads.append("sensor")
                vm.step_background()
                events.append("frame")
                vm.step_background()
                vm.elapsed_sleep += 25
                vm.step_background()
            else:
                events.append("sample")
                vm.system_call("java.lang.Thread", "sleep", [25], ())
                events.append("sample")
        vm.callback = callback
        vm.threads.append("game")
        try:
            vm.run_threads()
            self.assertEqual(events, ["sample", "frame", "sample"])
            self.assertFalse(vm.background)
        finally:
            vm.close_threads()

    def test_boxed_hashtable_keys_enumerate_as_guest_objects(self):
        from midp_host import Instance
        from run_cod import Runtime
        vm = Runtime([], 2, 2)
        table = Instance("java.util.Hashtable")
        key = Instance("java.lang.Integer", {"value": 17})
        vm.system_call(table.name, "put", [table, key, "sample"], ())
        keys = vm.system_call(table.name, "keys", [table], ())
        self.assertIs(vm.system_call(keys.name, "nextElement", [keys], ()), key)
        equal_key = Instance(key.name, key.fields.copy())
        self.assertEqual(vm.system_call(table.name, "remove", [table, equal_key], ()), "sample")

    def test_accelerometer_channel_lifetime(self):
        from run_cod import Runtime
        from midp_host import GuestException
        from unittest.mock import Mock
        vm = Runtime([], 2, 2)
        vm.device = Mock()
        vm.device.accelerationSample.return_value = [200, -100, 980]
        owner = "net.rim.device.api.system.AccelerometerSensor"
        channel = vm.system_call(owner, "openRawDataChannel", [None], ())
        out = [0, 0, 0]
        vm.system_call(channel.name, "getLastAccelerationData", [channel, out], ())
        self.assertEqual(out, [200, -100, 980])
        vm.system_call(channel.name, "close", [channel], ())
        with self.assertRaises(GuestException):
            vm.system_call(channel.name, "getLastAccelerationData", [channel, out], ())
        self.assertEqual([c.args for c in vm.device.useAccelerometer.call_args_list], [(True,), (False,)])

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
