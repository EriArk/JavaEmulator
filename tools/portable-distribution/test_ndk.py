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
import indirect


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

    def test_rust_archives_stay_with_their_toolchain_and_profile(self):
        rustlib = self.base / 'rustlib'
        deps = self.base / 'target/aarch64-linux-android/release/deps'
        native = self.base / 'native'
        for path in (native, rustlib, deps):
            path.mkdir(parents=True)
        compiler = rustlib / 'libcompiler_builtins-a90240e87173996f.rlib'
        cpu = deps / 'libpocket_cpu-b0ab73ac7375245a.rlib'
        xmp = native / 'libxmp-lite.a'
        resolve = indirect.archive_resolver(self.base, rustlib, {})
        pc = 'libabysspocketpc_portable.so'
        for lib in (compiler, cpu, xmp):
            lib.write_bytes(lib.name.encode())
        rows = self.stats + f'2\t0\t{compiler}\n3\t1\t{cpu}\n1\t1\t{xmp}\n'
        trace = self.trace + f'{cpu}(sky.o)\n{xmp}(lite-mix.o)\n'
        data = ndk.inventory(self.bin.parent, pc, rows, trace, resolve_archive=resolve)
        self.assertEqual(data['archives']['cargo/' + cpu.name]['extracted'], ['sky.o'])
        self.assertEqual(data['archives']['rustlib/' + compiler.name]['extracted'], [])
        self.assertEqual(data['archives']['wince/native/libxmp-lite.a']['sha256'], ndk.digest(xmp))
        for product, bad in [('libabyssgizmondo_portable.so', xmp), (pc, deps / 'unlisted.a'),
                             (pc, self.base / cpu.name), (pc, deps / 'unknown.rlib')]:
            with self.subTest(product=product, file=bad), self.assertRaises(ValueError):
                resolve(bad, self.bin.parent, product)
        with self.assertRaisesRegex(ndk.LinkInventoryError, 'Unexpected static archive'):
            ndk.inventory(self.bin.parent, 'libabyssgizmondo_portable.so', rows, trace, resolve_archive=resolve)
        with self.assertRaisesRegex(ndk.LinkInventoryError, 'Archive missing'):
            ndk.inventory(self.bin.parent, pc, self.stats, trace, resolve_archive=resolve)

    def test_thin_lto_uses_only_unchanged_members_of_the_matching_dependency(self):
        product = 'libabysspocketpc_portable.so'
        scratch = self.base / 'compiler-tmp/rustcA5jX7'
        deps = self.base / 'target/aarch64-linux-android/release/deps'
        lib = 'libpocket_cpu-0123456789abcdef.rlib'
        rustlib = self.base / 'rustlib'
        for folder in (scratch, deps, rustlib):
            folder.mkdir(parents=True)
        sky = self.base / 'sky.o'
        metadata = self.base / 'lib.rmeta'
        sky.write_bytes(b'original code')
        metadata.write_bytes(b'rust metadata')
        reduced = {}
        resolve = indirect.archive_resolver(self.base, rustlib, reduced)
        with self.assertRaises(ValueError):
            resolve(scratch / lib, self.bin.parent, product)
        subprocess.run(['ar', 'crs', deps / lib, metadata, sky], check=True)
        subprocess.run(['ar', 'crs', scratch / lib, sky], check=True)
        rows = self.stats + f'1\t1\t{scratch / lib}\n'
        trace = self.trace + f'{scratch / lib}(sky.o)\n'
        data = ndk.inventory(self.bin.parent, product, rows, trace, resolve_archive=resolve)
        archives = data['archives']
        indirect.bind_reduced_archives(archives, reduced, 'ar')
        entry = archives['rustc/' + lib]
        self.assertEqual(entry['source'], 'cargo/' + lib)
        self.assertEqual(entry['sourceSha256'], ndk.digest(deps / lib))
        self.assertNotEqual(entry['sourceSha256'], entry['sha256'])
        self.assertNotIn(str(scratch), json.dumps(data))
        data.update(via='rustc', driver=ndk.INDIRECT[product][1], unstrippedSha256='1'*64, sha256='2'*64)
        self.assertTrue(ndk.valid_product(product, data))
        with patch.dict(entry, source='rustlib/other.rlib'):
            self.assertFalse(ndk.valid_product(product, data))
        sky.write_bytes(b'modified code')
        subprocess.run(['ar', 'rs', scratch / lib, sky], check=True)
        with self.assertRaisesRegex(ValueError, 'member differs'):
            indirect.bind_reduced_archives(archives, reduced, 'ar')
        (rustlib / lib).write_bytes(b'unrelated')
        with self.assertRaises(ValueError):
            resolve(scratch / lib, self.bin.parent, product)

    def test_cmake_requires_the_selected_build_and_both_machine_archives(self):
        name = 'libabyssbada_osp.so'
        resolver = indirect.archive_resolver(self.base, None, {})
        files = [self.base / key for key in ndk.OSP_ARCHIVES]
        for lib in files:
            lib.parent.mkdir(parents=True, exist_ok=True)
            lib.write_bytes(lib.name.encode())
        rows = self.stats + ''.join(f'1\t1\t{lib}\n' for lib in files)
        trace = self.trace + ''.join(f'{lib}(selected.o)\n' for lib in files)
        fields = ndk.inventory(self.bin.parent, name, rows, trace, resolve_archive=resolver)
        fields.update(via='cmake', driver='clang++', unstrippedSha256='f' * 64, sha256='a' * 64)
        self.assertTrue(ndk.valid_product(name, fields))
        self.assertNotIn(str(self.base), json.dumps(fields))
        with self.assertRaises(ValueError):
            resolver(self.base / 'libs' / 'libdynarmic.a', self.bin.parent, name)
        fields['archives']['bada/libosp_machine.a']['extracted'] = []
        self.assertFalse(ndk.valid_product(name, fields))

    def test_strip_input_and_packaged_output_are_bound_to_the_original_link(self):
        self.product = 'libabyssgizmondo_portable.so'
        via, driver = ndk.INDIRECT[self.product]
        binary = self.base / self.product
        original = self.base / 'debug.so'
        original.write_bytes(b'original')
        binary.write_bytes(b'stripped')
        data = dict(product=self.product, via=via, driver=driver, unstrippedSha256=ndk.digest(original), **self.parse())
        data['archives']['wince/native/libwince_sky.a'] = dict(
            component='sky', members=1, extracted=['sky.o'], sha256='3' * 64)
        ndk.write_json(self.base / indirect.CAPTURE, data)
        with patch.dict(os.environ, ABYSSME_NDK_REPORTS=str(self.reports)):
            original.write_bytes(b'wrong')
            with self.assertRaisesRegex(ValueError, 'strip input'):
                indirect.finish(self.base, original, binary)
            self.assertFalse(list(self.reports.iterdir()))
            original.write_bytes(b'original')
            indirect.finish(self.base, original, binary)
            self.assertEqual(self.check_package(b'stripped')['unstrippedSha256'], ndk.digest(original))
            with self.assertRaisesRegex(ValueError, 'do not match'):
                self.check_package(b'original')
            with self.assertRaises(FileExistsError):
                indirect.finish(self.base, original, binary)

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
