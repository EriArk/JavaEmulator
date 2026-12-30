# SPDX-License-Identifier: GPL-3.0-only
"""Exercise both shell entry points and the receipt writer without network, Gradle or Android."""
from hashlib import sha256
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from test_joint_apk import BADGING, CERTS, TREE

HERE = Path(__file__).resolve().parent
REV = 'd' * 40
PINS = [c * 64 for c in 'abc']
ID = 'io.github.eriark.abyssme.jointcheck.debug'
CONTAINER = (HERE / 'container-build.sh').read_text()
SERVER = (HERE / 'run.sh').read_text()


def options(source, marker, args):
    # Stop at argument validation, before any filesystem or external work.
    assert source.count(marker) == 1
    script = source.split(marker)[0] + '\nprintf "%s\\n" "${pins[@]}"'
    if source == CONTAINER:
        script += '\nprintf "%s\\n" "$variant" "$build_dir" "${engine[@]}"'
    return subprocess.run(['bash', '-c', script, 'options', *args], text=True, capture_output=True)


class Driver(unittest.TestCase):
    def test_joint_and_isolated_arguments(self):
        args = ['debug', 'joint', *PINS]
        server = options(SERVER, '\nroot=${ABYSSME_BUILD_ROOT', [REV, *args])
        self.assertEqual(server.returncode, 0, server.stderr)
        self.assertEqual(server.stdout.splitlines(), PINS)
        build = options(CONTAINER, '\ntest ! -e keystore.properties', args)
        self.assertEqual(build.returncode, 0, build.stderr)
        actual = build.stdout.splitlines()
        self.assertEqual(actual[:5], [*PINS, 'Debug', 'symbian-release'])
        isolated = options(CONTAINER, '\ntest ! -e keystore.properties', ['debug', 'portable', PINS[-1]])
        self.assertEqual(isolated.returncode, 0, isolated.stderr)
        flags = isolated.stdout.splitlines()
        self.assertEqual(flags[:3], [PINS[-1], 'Debug', '.'])
        self.assertEqual(actual[5:], flags[3:] + ['-PportablePreview=true', '-PsymbianRelease=true',
                                                 '-PsymbianSourceDir=/sources/symbian'])
        self.assertIn('-PexenCore=portable', actual)
        self.assertNotIn('-PplatformRelease=true', actual)
        self.assertFalse(any(item.startswith('-Ppmb') for item in actual))

    def test_rejects_unsigned_and_bad_pins(self):
        for args in [['unsigned', 'joint', *PINS], ['debug', 'joint', *PINS[:2]],
                     ['debug', 'joint', *PINS, PINS[0]], ['debug', 'portable', *PINS],
                     *[['debug', 'joint', *PINS[:i], 'x' * 64, *PINS[i + 1:]] for i in range(3)]]:
            with self.subTest(args=args):
                self.assertEqual(options(SERVER, '\nroot=${ABYSSME_BUILD_ROOT', [REV, *args]).returncode, 2)
                self.assertEqual(options(CONTAINER, '\ntest ! -e keystore.properties', args).returncode, 2)

    def test_receipt_and_commands(self):
        with TemporaryDirectory() as tmp:
            work = Path(tmp)
            app = work / 'app/build/symbian-release'
            out = work / 'out'
            out.mkdir()
            folder = app / 'outputs/apk/fdroid/debug'
            folder.mkdir(parents=True)
            config = app / 'generated/source/buildConfig/fdroid/debug/ru/playsoftware/j2meloader/BuildConfig.java'
            config.parent.mkdir(parents=True)
            config.touch()
            for suffix in ('app/build/symbian-release/test-results/testFdroidDebugUnitTest',
                           'dexlib/build/test-results/testDebugUnitTest'):
                reports = work / suffix
                reports.mkdir(parents=True)
                (reports / 'TEST-sample.xml').write_text('<testsuite tests="1"/>')
            meta = dict(applicationId=ID, elements=[dict(outputFile='fixture.apk', versionName='test', versionCode=354)])
            assets = HERE.parents[1] / 'engines/webos/bridge/src/main/assets'
            with ZipFile(folder / 'fixture.apk', 'w') as archive:
                for name in ('webos/mojo.js', 'licenses/webos-art.txt'):
                    archive.write(assets / name, 'assets/' + name)
            (out / 'NDK-LINKS.json').write_bytes(b'{}')
            # Run the embedded writer against a private directory with the two verifiers stubbed.
            self.assertEqual(CONTAINER.count("<<'PY'\n"), 1)
            code = CONTAINER.split("<<'PY'\n")[1].split('\nPY\n')[0].replace('/out', str(out))
            with patch('subprocess.run') as invoke, patch('subprocess.check_call'), \
                    patch('subprocess.check_output', side_effect=[CERTS, BADGING, TREE]), \
                    patch.object(sys, 'argv', ['-', 'debug', REV, 'joint', 'symbian-release', *PINS]):
                previous = Path.cwd()
                try:
                    os.chdir(work)
                    (folder / 'output-metadata.json').write_text(json.dumps(meta))
                    exec(code, {})
                    calls = [[str(v) for v in call.args[0]] for call in invoke.call_args_list]
                    self.assertEqual(len(calls), 2)
                    self.assertEqual(calls[0][2:4], ['tools/remote-build/joint.py', 'verify'])
                    self.assertEqual(calls[0][calls[0].index('--inputs-sha256') + 1], PINS[0])
                    self.assertEqual(calls[0][calls[0].index('--symbian') + 1], '/sources/symbian')
                    passed = [arg.split('=', 1)[1] for arg in calls[0] if arg.startswith('--component=')]
                    self.assertIn('aux/Host$Service', passed)
                    self.assertEqual(calls[1][2:4], ['tools/portable-distribution/ndk.py', 'verify'])
                    self.assertEqual(calls[1][-1], PINS[2])
                    info = json.loads((out / 'BUILD-INFO.json').read_bytes())
                    self.assertEqual([info[k] for k in ('platformInputsSha256', 'platformSourcesSha256',
                                                        'portableKitSha256')], PINS)
                    self.assertEqual(info['android']['applicationId'], ID)
                    self.assertEqual(info['android']['platformComponents'], passed)
                    self.assertEqual(info['android']['certificateSha256'], 'a' * 64)
                    self.assertEqual(info['ndkLinksSha256'], sha256(b'{}').hexdigest())
                    self.assertFalse(info['production_signed'] or info['device_tested'])
                    meta['applicationId'] = 'io.github.eriark.abyssme'
                    (folder / 'output-metadata.json').write_text(json.dumps(meta))
                    with self.assertRaisesRegex(ValueError, 'application ID'):
                        exec(code, {})
                finally:
                    os.chdir(previous)


if __name__ == '__main__':
    unittest.main()
