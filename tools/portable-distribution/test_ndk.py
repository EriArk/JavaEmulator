# SPDX-License-Identifier: GPL-3.0-only
"""Small offline tests for direct link provenance. No Android SDK, APK or guest inputs."""
from hashlib import sha256
from io import BytesIO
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
