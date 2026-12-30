# SPDX-License-Identifier: GPL-3.0-only
"""Offline staging boundaries with tiny inert inputs and stand-ins for the native checks."""
from contextlib import ExitStack
from hashlib import sha256
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import offline
from offline import check


class Rebuild(unittest.TestCase):
    def setUp(self):
        stack = ExitStack()
        self.addCleanup(stack.close)
        root = Path(stack.enter_context(TemporaryDirectory()))
        self.src, self.dest = root / "sources", root / "candidate"
        self.inputs = root / "platform-inputs.zip"
        self.files = {check.SDL: b"old SDL", check.CORE: b"old core", check.OPTIONS: b"options\n",
                      "assets/licenses/iphone/SDL.txt": b"SDL license", "assets/licenses/iphone/MPL-2.0.txt": b"MPL",
                      "assets/touchHLE_fonts/NOTICE": b"font license", "sdl-java/org/Test.java": b"test"}
        template = b"test template"
        self.write("template", template)
        self.write("LICENSE", b"MPL")
        self.write("vendor/SDL/LICENSE.txt", b"SDL license")
        self.write(offline.JAVA + "/Test.java", b"test")
        self.write(check.OUTPUTS[check.OPTIONS], b"options\n\n# Games that poll contact state once per displayed frame.\n"
                                               b"com.gameloft.UNOFree: --frame-sampled-touch\n")
        self.write(check.OUTPUTS[check.SDL], b"new SDL")
        self.write(check.OUTPUTS[check.CORE], b"new core")
        self.pack()
        values = [k.encode() + b"\0" + sha256(v).digest() for k, v in sorted(self.files.items())
                  if k not in (check.SDL, check.CORE)]
        stack.enter_context(patch.object(offline, "RESOURCES", sha256(b"".join(values)).hexdigest()))
        stack.enter_context(patch.object(offline, "TEMPLATES", {"template": sha256(template).hexdigest()}))
        stack.enter_context(patch.object(offline.platform, "check_inputs"))
        stack.enter_context(patch.object(offline.prepare, "check_java"))
        stack.enter_context(patch.object(check, "load_image", side_effect=lambda data: (data, 16384)))
        self.sdl = stack.enter_context(patch.object(offline.prepare, "check_sdl"))
        self.core = stack.enter_context(patch.object(check, "check_core"))

    def pack(self):
        with ZipFile(self.inputs, "w") as z:
            for key, value in self.files.items():
                z.writestr(check.PREFIX + key, value)
        self.pin = sha256(self.inputs.read_bytes()).hexdigest()

    def write(self, rel, data):
        file = self.src / rel
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(data)

    def stage(self):
        offline.stage(self.inputs, self.pin, self.src, self.dest)

    def test_only_new_pair_and_options_change(self):
        offline.stage(self.inputs, self.pin, self.src)
        self.sdl.assert_not_called()
        self.assertFalse(self.dest.exists())
        self.stage()
        for name, old in self.files.items():
            expected = (self.src / check.OUTPUTS[name]).read_bytes() if name in check.OUTPUTS else old
            self.assertEqual((self.dest / name).read_bytes(), expected)
        self.sdl.assert_called_once()
        self.core.assert_called_once()
        with self.assertRaisesRegex(ValueError, "overlay"):
            self.stage()
        self.assertEqual((self.dest / check.CORE).read_bytes(), b"new core")

    def test_old_outputs_and_failed_checks_do_not_promote(self):
        for key in (check.SDL, check.CORE):
            path = self.src / check.OUTPUTS[key]
            old = path.read_bytes()
            self.write(check.OUTPUTS[key], self.files[key])
            with self.assertRaisesRegex(ValueError, "old input"):
                self.stage()
            self.assertFalse(self.dest.exists())
            path.write_bytes(old)
        self.core.side_effect = ValueError("missing entry")
        with self.assertRaisesRegex(ValueError, "missing entry"):
            self.stage()
        self.assertFalse(self.dest.exists())

    def test_source_or_reference_drift_blocks_the_stage(self):
        for name in ["template", "LICENSE", "vendor/SDL/LICENSE.txt", offline.JAVA + "/Test.java",
                     check.OUTPUTS[check.OPTIONS]]:
            file = self.src / name
            old = file.read_bytes()
            file.write_bytes(b"changed")
            with self.subTest(path=name), self.assertRaises(ValueError):
                self.stage()
            self.assertFalse(self.dest.exists())
            file.write_bytes(old)
        self.pin = "0" * 64
        with self.assertRaisesRegex(ValueError, "SHA-256 mismatch"):
            self.stage()
        self.files["assets/touchHLE_fonts/NOTICE"] = b"changed"
        self.pack()
        with self.assertRaisesRegex(ValueError, "resources"):
            self.stage()
        self.assertFalse(self.dest.exists())


if __name__ == "__main__":
    unittest.main()
