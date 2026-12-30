#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check expanded PMB link commands with Ninja's read-only tools."""
from pathlib import Path
import subprocess
import tempfile
import unittest

import configure


PLAN = """rule ARCHIVE
  command = rm -f $out && ar csrDT $out @$out.rsp
  rspfile = $out.rsp
  rspfile_content = $in
rule LINK
  command = gcc @$out.rsp
  rspfile = $out.rsp
  rspfile_content = -o $out $in -Wl,-z,max-page-size=65536 libqemuutil.a
build libqemuutil.a: ARCHIVE util.o data.o
build qemu-system-arm: LINK main.o board.o | libqemuutil.a
build unused: LINK test.o
"""


class LinkTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.plan = self.root / 'build.ninja'
        self.plan.write_text(PLAN)
        self.inputs = set(self.ninja('-t', 'inputs', configure.TARGET).splitlines())
        self.targets = self.ninja('-t', 'targets', 'all')

    def ninja(self, *args):
        self.assertEqual(args[0], '-t')
        return subprocess.check_output(['ninja', *args], cwd=self.root, text=True)

    def commands(self):
        return configure.link_commands(self.ninja, self.targets, self.inputs)

    def test_response_files(self):
        commands = self.commands()
        self.assertEqual(set(commands), {'libqemuutil.a', configure.TARGET})
        self.assertIn('util.o data.o', commands['libqemuutil.a'])
        self.assertIn('main.o board.o', commands[configure.TARGET])
        # Order is part of the evidence even if the member set stays the same.
        self.plan.write_text(PLAN.replace('-o $out $in', '-o $out board.o main.o'))
        self.assertNotEqual(commands, self.commands())

    def test_hidden_changes(self):
        raw = self.ninja('-t', 'commands', configure.TARGET)
        for old, new, error in [
                ('65536', '4096', 'max-page-size'),
                ('-o $out $in', '-o $out main.o', 'board.o'),
                (' = $in\n', ' = util.o util.o\n', 'util.o'),
                ('65536 libqemuutil.a', '65536', 'local archives'),
                ('-o $out $in', '-o $out $in extra.o', 'extra.o'),
                ('-o $out $in', '-o $out $in @other.rsp', 'Unexpanded'),
                ('-o $out $in', '-o other $in', 'link command')]:
            with self.subTest(change=new):
                self.plan.write_text(PLAN.replace(old, new))
                self.assertEqual(raw, self.ninja('-t', 'commands', configure.TARGET))
                with self.assertRaisesRegex(ValueError, error):
                    self.commands()

    def test_archive_destination(self):
        self.plan.write_text(PLAN.replace('csrDT $out', 'csrDT other.a'))
        with self.assertRaisesRegex(ValueError, 'archive output'):
            self.commands()

    def test_explicit_library(self):
        plan = PLAN.replace('libqemuutil.a\n', 'libqemuutil.a /sysroot/libz.so.1\n')
        self.plan.write_text(plan)
        self.inputs = set(self.ninja('-t', 'inputs', configure.TARGET).splitlines())
        self.assertIn('/sysroot/libz.so.1', self.commands()[configure.TARGET])
        self.plan.write_text(plan.replace('/sysroot/', '/stale/', 1))
        with self.assertRaisesRegex(ValueError, 'Undeclared link libraries'):
            self.commands()


if __name__ == '__main__':
    unittest.main()
