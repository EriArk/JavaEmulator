# SPDX-License-Identifier: GPL-3.0-only
"""Small offline tests for direct link provenance. No Android SDK, APK or guest inputs."""
from hashlib import sha256
from io import BytesIO, StringIO
import json
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import ndk


class LinkTest(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.base = Path(work.name).resolve()
        self.ndk = self.base / 'NDK sample'
        self.bin = self.ndk / ndk.TOOLCHAIN / 'bin'
        self.bin.mkdir(parents=True)
        self.reports = self.base / 'reports'
        self.reports.mkdir()
        self.lib = self.bin.parent / 'sysroot/usr/lib/aarch64-linux-android'
        self.lib.mkdir(parents=True)
        self.libcxx = self.lib / 'libc++_static.a'
        self.libcxx.write_bytes(b'fixture archive')
        self.crt = self.lib / 'crtbegin_so.o'
        self.crt.write_bytes(b'startup')
        self.product = 'libabyssexen_portable.so'
        self.driver = self.bin / 'aarch64-linux-android29-clang++'
        self.props = self.ndk / 'source.properties'
        self.props.write_text(f'Pkg.Revision = {ndk.NDK}\n')
        self.stats = f'members\textracted\tarchive\n2\t1\t{self.libcxx}\n2\t0\t{self.libcxx}\n'
        self.trace = f'{self.crt}\n/tmp/build/bridge.o\n{self.libcxx}(first.o)\n'

    def parse(self, stats=None, trace=None):
        return ndk.inventory(self.bin.parent, self.product, self.stats if stats is None else stats,
                             self.trace if trace is None else trace)

    def test_repeated_archive_and_omitted_member(self):
        data = self.parse()
        self.assertEqual(data['objects'], ['bridge.o'])
        key = self.libcxx.relative_to(self.bin.parent).as_posix()
        self.assertEqual(data['archives'], {key: dict(component='libcxx', members=2,
                                                     sha256=ndk.digest(self.libcxx), extracted=['first.o'])})
        self.assertEqual(data['ndkInputs'], {self.crt.relative_to(self.bin.parent).as_posix(): ndk.digest(self.crt)})

    def test_trace_and_archive_disagree(self):
        for data in ('', self.stats.replace('2\t1', '0\t1'), self.stats.replace('2\t1', '2\t0'),
                     self.stats.replace('2\t0', '3\t0'), self.stats.splitlines()[0]):
            with self.subTest(stats=data), self.assertRaises(ValueError):
                self.parse(stats=data)
        for trace in ('', self.trace + '/tmp/extra.so\n', self.trace.replace('bridge.o', 'crt.o'),
                      self.trace.replace(str(self.crt) + '\n', ''), self.trace.replace('(first.o)', '(../other.o)')):
            with self.subTest(trace=trace), self.assertRaises(ValueError):
                self.parse(trace=trace)

    def rejected_link(self, stats, trace):
        """Simulate only the driver. A failed parse must never strip or publish."""
        stderr = StringIO()
        flushed = []
        directory = None

        def driver(command, **kwargs):
            nonlocal directory
            self.assertEqual(command[:4], [self.driver, '-Xlinker', '--trace', '-Xlinker'])
            self.assertTrue(command[4].startswith('--print-archive-stats='))
            path = Path(command[4].split('=', 1)[1])
            directory = path.parent
            if stats is not None:
                path.write_bytes(stats.encode() if isinstance(stats, str) else stats)
            if isinstance(trace, Exception):
                raise trace
            return subprocess.CompletedProcess(command, 0, trace)

        def flush():
            flushed.append((directory.is_dir(), stderr.getvalue()))

        with patch.dict(os.environ, ANDROID_NDK_HOME=str(self.ndk), ABYSSME_NDK_REPORTS=str(self.reports),
                        SAMPLE_SECRET='private-environment'), patch.object(ndk.sys, 'stderr', stderr), \
                patch.object(stderr, 'flush', flush), patch.object(subprocess, 'run', side_effect=driver) as run:
            with self.assertRaises(ndk.LinkInventoryError) as caught:
                ndk.link(self.driver, ['-DKEY=private-command', '-o', str(self.base / self.product)])
        run.assert_called_once()
        self.assertFalse(directory.exists())
        self.assertEqual(list(self.reports.iterdir()), [])
        message = stderr.getvalue()
        self.assertEqual(flushed, [(True, message)])
        self.assertEqual(message, str(caught.exception) + '\n')
        self.assertRegex(message, r'^[ -~]{1,480}\n\Z')
        self.assertIn('product=' + self.product, message)
        for fragment in ('private-', str(self.base), '--print-archive-stats=', 'Traceback'):
            self.assertNotIn(fragment, message)
        return message

    def test_diagnostic_first_unexpected_archive(self):
        other = self.lib / 'libnew.a'
        other.write_bytes(b'unreviewed')
        stats = self.stats.replace(str(self.libcxx), str(other), 1)
        message = self.rejected_link(stats, self.trace)
        self.assertIn('Unexpected static archive', message)
        self.assertIn('stats[2]', message)
        self.assertIn('input=libnew.a members=2 extracted=1', message)
        self.assertIn('stats_lines=3 trace_lines=3', message)
        self.assertNotIn(self.libcxx.name, message)

    def test_diagnostic_first_trace_input(self):
        trace = self.trace + '/private-folder/libextra.so\n/private-folder/second.so\n'
        message = self.rejected_link(self.stats, trace)
        self.assertIn('trace[4] input=libextra.so', message)
        self.assertIn('stats_lines=3 trace_lines=5', message)
        self.assertNotIn('second.so', message)
        message = self.rejected_link(self.stats.splitlines()[0], self.trace)
        self.assertIn('trace[3] input=libc++_static.a member=first.o', message)
        other = self.base / 'libother.a'
        other.write_bytes(b'foreign')
        message = self.rejected_link(self.stats, self.trace + f'{other}(unknown.o)\n')
        self.assertIn('trace[4] input=libother.a member=unknown.o', message)
        malformed = self.trace.replace('(first.o)', '(../private-folder/private-name.o)')
        message = self.rejected_link(self.stats, malformed)
        self.assertIn('trace[3] input=libc++_static.a malformed_member_chars=', message)

    def test_diagnostic_aggregate_counts(self):
        message = self.rejected_link(self.stats.replace('2\t0', '2\t1'), self.trace)
        self.assertIn('input=libc++_static.a extracted=2 traced=1', message)
        message = self.rejected_link(self.stats, self.trace.replace(str(self.crt) + '\n', ''))
        self.assertIn('direct=1 startup=0', message)
        huge = '9' * 600
        stats = self.stats.splitlines()[0] + '\n' + f'{huge}\t{huge}\t{self.libcxx}\n' * 2
        self.assertIn('extracted=<large> traced=1', self.rejected_link(stats, self.trace))

    def test_diagnostic_malformed_and_unreadable_data(self):
        header = self.stats.splitlines()[0] + '\n'
        cases = [
            (None, self.trace, 'Cannot read LLD statistics'),
            (b'\xff', self.trace, 'Cannot read LLD statistics'),
            (self.stats, UnicodeDecodeError('utf8', b'\xff', 0, 1, 'private-trace'), 'Cannot decode LLD trace'),
            ('private-header', self.trace, 'stats[1]'),
            (header + 'private-row\tx', self.trace, 'stats[2] fields=2'),
            (header + f'2\t1\t{self.libcxx}\tprivate-field', self.trace, 'input=libc++_static.a'),
            (header + f'2\tprivate-count\t{self.libcxx}', self.trace, 'Invalid archive counts'),
            (header + f'1\t1\t{self.lib}/missing.a', self.trace, 'input=missing.a'),
            (self.stats, self.trace + 'private-argument=\x1b[31m' + 'X' * 10000, 'input=<redacted:'),
            (self.stats, self.trace + '/private-folder/' + 'a' * 81 + '.so', 'input=<redacted:'),
        ]
        for stats, trace, expected in cases:
            with self.subTest(expected=expected):
                self.assertIn(expected, self.rejected_link(stats, trace))

    def test_diagnostic_silent_on_accepted_link(self):
        output = self.base / self.product
        args = ['-shared', '-o', str(output)]

        def tool(command, **kwargs):
            if command[0] == self.driver:
                self.assertEqual(command[5:], args)
                Path(command[4].split('=', 1)[1]).write_text(self.stats)
                output.write_bytes(b'unstripped')
                return subprocess.CompletedProcess(command, 0, self.trace)
            self.assertEqual(command, [self.bin / 'llvm-strip', '--strip-unneeded', output])
            output.write_bytes(b'stripped')

        with patch.dict(os.environ, ANDROID_NDK_HOME=str(self.ndk), ABYSSME_NDK_REPORTS=str(self.reports)), \
                patch.object(ndk.sys, 'stderr', StringIO()) as stderr, \
                patch.object(subprocess, 'run', side_effect=tool):
            ndk.link(self.driver, args)
        self.assertEqual(stderr.getvalue(), '')
        record = json.loads((self.reports / (self.product + '.json')).read_bytes())
        expected = dict(driver=self.driver.name, sha256=sha256(b'stripped').hexdigest(), **self.parse())
        self.assertEqual(record, expected)

    def test_wrong_ndk_and_external_archive(self):
        self.assertEqual(ndk.check_ndk(self.ndk), self.bin.parent)
        for text in ('Pkg.Revision = 28.2.13676359', self.props.read_text() * 2):
            self.props.write_text(text)
            with self.assertRaises(ValueError):
                ndk.check_ndk(self.ndk)
        backup = self.base / self.libcxx.name
        self.libcxx.rename(backup)
        self.libcxx.symlink_to(backup)
        with self.assertRaisesRegex(ValueError, 'Unexpected static archive'):
            self.parse()

    def test_only_the_built_didj_gl_archive(self):
        with patch.object(ndk, 'ROOT', self.base):
            gl = self.base / 'build/.didj-portable.34Bc/prepared/sources/gl4es/lib/libGL.a'
            self.assertEqual(ndk.archive_name(gl, self.bin.parent, 'libdidj_run.so')[1], 'gl4es')
            with self.assertRaises(ValueError):
                ndk.archive_name(gl, self.bin.parent, 'libzaurus_run.so')
            with self.assertRaises(ValueError):
                ndk.archive_name(gl.parent.parent / 'libGL.a', self.bin.parent, 'libdidj_run.so')

    def test_notice_content_and_source_hash(self):
        pins = {}
        text = b''
        for lib in ndk.RUNTIMES.values():
            name = f'llvm/{lib}/LICENSE.TXT'
            path = self.base / name
            path.parent.mkdir(parents=True)
            path.write_bytes(lib.encode())
            text += name.encode() + b'\n' + path.read_bytes() + b'\n'
            pins[name] = ndk.digest(path)
        self.assertEqual(len(ndk.llvm_notices(self.base, pins, text)), 4)
        for name in pins:
            with self.assertRaisesRegex(ValueError, 'LLVM terms'):
                ndk.llvm_notices(self.base, pins, text.replace(name.encode(), b''))
        path.write_bytes(b'changed')
        with self.assertRaisesRegex(ValueError, 'LLVM terms'):
            ndk.llvm_notices(self.base, pins, text)

    def check_package(self, binary):
        dest = BytesIO()
        with ZipFile(dest, 'w') as zipfile:
            zipfile.writestr('lib/arm64-v8a/' + self.product, binary)
        with ZipFile(dest) as zipfile:
            return ndk.packaged_links(self.reports, {self.product}, zipfile)[self.product]

    def test_bind_to_packaged_bytes(self):
        with self.assertRaisesRegex(ValueError, 'inventory'):
            self.check_package(b'test')
        report = dict(driver=self.driver.name, sha256=sha256(b'test').hexdigest(), **self.parse())
        ndk.write_json(self.reports / (self.product + '.json'), report)
        self.assertEqual(self.check_package(b'test'), report)
        with self.assertRaisesRegex(ValueError, 'do not match'):
            self.check_package(b'bad')
        (self.reports / 'unused').touch()
        with self.assertRaisesRegex(ValueError, 'inventory'):
            self.check_package(b'test')

    @unittest.skipUnless(os.environ.get('HOST_LLD'), 'Set HOST_LLD for a real x86-64 Linux LLD run')
    def test_real_host_archive_selection_and_strip(self):
        # Stand-ins for the NDK layout, real ELF files, GCC, ar, LLD and strip.
        # No Android headers, libraries or execution in this test.
        strip = self.bin / 'llvm-strip'
        strip.write_text('#!/bin/sh\nexec strip "$@"\n')
        strip.chmod(0o755)
        objects = {'bridge': 'extern int add(int); int call(int n) { return add(n); }',
                   'used': 'int add(int n) { return n + 7; }', 'unused': 'int unused(void) { return 5; }'}
        for name, body in objects.items():
            (self.base / (name + '.c')).write_text(body)
        subprocess.run(['cc', '-fPIC', '-c', *[k + '.c' for k in objects]], cwd=self.base, check=True)
        self.crt.write_bytes((self.base / 'unused.o').read_bytes())
        self.libcxx.unlink()
        subprocess.run(['ar', 'rcs', self.libcxx, 'used.o', 'unused.o'], cwd=self.base, check=True)
        (self.lib / 'libc++.a').write_text('INPUT(-lc++_static)\n')
        output = self.base / self.product
        args = ['-shared', '-z', 'defs', str(self.crt), str(self.base / 'bridge.o'),
                '-L' + str(self.lib), '-lc++', '-lc++', '-o', str(output)]
        # Clang forwards these flags to LLD. The test driver receives them directly.
        self.driver.write_text('#!/bin/bash\nargs=()\nfor f in "$@"; do\n'
                               '    if [[ $f != -Xlinker ]]; then args+=("$f"); fi\n'
                               'done\nexec "$HOST_LLD" --threads=1 "${args[@]}"\n')
        self.driver.chmod(0o755)
        with patch.dict(os.environ, ANDROID_NDK_HOME=str(self.ndk), ABYSSME_NDK_REPORTS=str(self.reports)):
            ndk.link(self.driver, args)
            data = self.check_package(output.read_bytes())
            self.assertEqual(next(iter(data['archives'].values()))['extracted'], ['used.o'])
            with self.assertRaisesRegex(ValueError, 'repeated'):
                ndk.link(self.driver, args)
            other = self.base / 'direct.so'
            os.environ.pop('ABYSSME_NDK_REPORTS')
            ndk.link(self.driver, args[:-1] + [str(other)])
            self.assertEqual(output.read_bytes(), other.read_bytes())


if __name__ == '__main__':
    unittest.main()
