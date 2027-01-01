#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inert fixtures for the gles20 XML projection and offline source checks."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import tarfile
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import check_gles20 as audit


XML = b"""<registry>
<commands>
  <command><proto><name>glDrawArrays</name></proto></command>
  <command><proto><name>glBlitFramebuffer</name></proto></command>
  <command><proto><name>glRenderbufferStorageMultisample</name></proto></command>
  <command><proto><name>glDiscardFramebufferEXT</name></proto></command>
</commands>
<enums><enum name="GL_COLOR_EXT"/></enums>
<feature api="gl" number="2.0"><require><command name="desktop"/></require></feature>
<feature api="gles2" number="2.0" name="GL_ES_VERSION_2_0">
  <require><type name="ignored"/><command name="glDrawArrays"/></require>
</feature>
<feature api="gles2" number="3.0" name="GL_ES_VERSION_3_0">
  <require><command name="glBlitFramebuffer"/></require>
  <require><command name="glRenderbufferStorageMultisample"/></require>
</feature>
<feature api="gles2" number="3.1"><require><command name="later"/></require></feature>
<extensions>
  <extension name="GL_APPLE_framebuffer_multisample" supported="gles2">
    <require><command name="glResolveMultisampleFramebufferAPPLE"/></require>
  </extension>
  <extension name="GL_EXT_discard_framebuffer" supported="gles1|gles2">
    <require><enum name="GL_COLOR_EXT"/><command name="glDiscardFramebufferEXT"/></require>
  </extension>
</extensions>
</registry>"""


class ScopeTests(unittest.TestCase):
    def test_inclusive_version_explicit_extension_and_no_apple_entry(self):
        scopes = audit.scopes(XML)
        expected = {
            'GL_ES_VERSION_2_0': {('command', 'glDrawArrays')},
            'GL_ES_VERSION_3_0': {('command', 'glBlitFramebuffer'),
                                  ('command', 'glRenderbufferStorageMultisample')},
            audit.DISCARD: {('enum', 'GL_COLOR_EXT'), ('command', 'glDiscardFramebufferEXT')},
        }
        self.assertEqual(scopes.pop('union'), set().union(*expected.values()))
        self.assertEqual(scopes, expected)

    def test_fail_closed_on_different_scopes_or_missing_declaration(self):
        for old, new in [(b'gles1|gles2', b'gles1'), (b'number="3.0"', b'number="3.1"'),
                         (b'</require>', b'</require><remove/>'),
                         (b'<name>glBlitFramebuffer</name>', b'<name>other</name>')]:
            with self.subTest(old=old), self.assertRaises(ValueError):
                audit.scopes(XML.replace(old, new))


class SourceTests(unittest.TestCase):
    def setUp(self):
        tmp = self.enterContext(TemporaryDirectory())
        self.root = Path(tmp).resolve()
        self.lab = self.root / 'lab'

    def test_reject_mixed_generators_before_archive_access(self):
        names = ('build.rs', 'lib.rs')
        for folder, label in [(self.root, 'ORIGINAL'), (self.lab, 'EXPERIMENT')]:
            (folder / audit.BINDINGS).mkdir(parents=True)
            hashes = []
            for name in names:
                data = (label + name).encode()
                (folder / audit.BINDINGS / name).write_bytes(data)
                hashes.append(sha256(data).hexdigest())
            self.enterContext(patch.object(audit, label, hashes))
        for name in names:
            path = self.lab / audit.BINDINGS / name
            original = path.read_bytes()
            path.write_bytes((self.root / audit.BINDINGS / name).read_bytes())
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, name):
                audit.inputs(self.root, self.lab)
            path.write_bytes(original)

    def test_credits_match_exact_bytes_alongside_base_notices(self):
        sources = {name: name.encode() + b'\n' for name in audit.NOTICES}
        pins = {name: sha256(data).hexdigest() for name, data in sources.items()}
        self.enterContext(patch.object(audit, 'NOTICES', pins))
        (self.root / 'COPYING.txt').write_bytes(b'base')
        for name, data in sources.items():
            (self.root / name).write_bytes(data)
        audit.check_notices(sources, self.root)
        for name, data in sources.items():
            path = self.root / name
            path.write_bytes(data.rstrip())
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'Changed credit'):
                audit.check_notices(sources, self.root)
            # Even if the same change reaches both sides, the independent digest must hold.
            with self.assertRaisesRegex(ValueError, 'source notice'):
                audit.check_notices({**sources, name: data.rstrip()}, self.root)
            path.write_bytes(data)
        path.unlink()
        with self.assertRaisesRegex(ValueError, 'Missing'):
            audit.check_notices(sources, self.root)

    def test_whole_archive_checked_and_no_ambiguous_or_linked_sources(self):
        archive = self.root / 'test-1.crate'
        package = dict(name='test', version='1', source=audit.REGISTRY)

        def collect():
            return audit.members(self.root, [package], 'test', '1', ['needed'])

        for types in ([tarfile.REGTYPE], [], [tarfile.SYMTYPE], [tarfile.REGTYPE] * 2):
            with tarfile.open(archive, 'w:gz') as stream:
                for kind in types:
                    entry = tarfile.TarInfo('test-1/needed')
                    entry.type = kind
                    entry.size = 1 if kind == tarfile.REGTYPE else 0
                    stream.addfile(entry, BytesIO(b'x'))
            package['checksum'] = sha256(archive.read_bytes()).hexdigest()
            if types == [tarfile.REGTYPE]:
                self.assertEqual(collect(), {'needed': b'x'})
                archive.write_bytes(archive.read_bytes() + b'extra')
                with self.assertRaisesRegex(ValueError, 'SHA-256'):
                    collect()
            else:
                with self.subTest(types=types), self.assertRaises(ValueError):
                    collect()


if __name__ == '__main__':
    unittest.main()
