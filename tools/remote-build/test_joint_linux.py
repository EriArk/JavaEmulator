# SPDX-License-Identifier: GPL-3.0-only
"""No SSH, Android or credentials. Use a local Git prerequisite and a local shell transfer."""
from contextlib import chdir
from hashlib import sha256
import json
from zipfile import ZipFile
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import joint_linux as client
import joint_apk
from test_joint_apk import BADGING, CERTS, TREE


def local_shell(host, script, *args, **options):
    assert host == 'fixture'
    return subprocess.run(['bash', '-ec', script, 'test', *args], **options)


def link_receipt(apk, kit):
    names, grants, _ = client.native_contract()
    products = {name: dict(sha256=sha256(name.encode()).hexdigest(), driver='aarch64-linux-android29-clang',
                           objects=['main.o'], ndkInputs={'crtbegin_so.o': 'a' * 64}) for name in names}
    return dict(ndk='28.2.13676358', apkSha256=apk, portableKitSha256=kit, products=products,
                tools=dict.fromkeys(('clang', 'ld.lld', 'llvm-strip'), 'a' * 64),
                grants=grants, notice='assets/licenses/nokiageos-portable.txt',
                separate=['bada', 'gizmondo', 'pocketpc'])


class Transport(unittest.TestCase):
    def setUp(self):
        root = TemporaryDirectory()
        self.addCleanup(root.cleanup)
        self.work = Path(root.name)
        self.storage = self.work / 'abyssme-build'
        env = patch.dict(os.environ, HOME=root.name, GIT_CONFIG_NOSYSTEM='1', GIT_TERMINAL_PROMPT='0')
        env.start()
        self.addCleanup(env.stop)
        os.environ.pop('ABYSSME_BUILD_ROOT', None)

    def test_fresh_checkout_uses_only_reviewed_git_objects(self):
        src, dst = self.work / 'source', self.work / 'server'
        for folder in (src, dst):
            folder.mkdir()
            client.git(folder, 'init', '-q')

        def commit(text):
            (src / 'file').write_text(text)
            client.git(src, 'add', 'file')
            client.git(src, '-c', 'user.name=Test', '-c', 'user.email=test@example.invalid',
                       'commit', '-qm', text)
            return client.git(src, 'rev-parse', 'HEAD').decode().strip()

        base = commit('prerequisite')
        tip = commit('reviewed')
        (src / 'file').write_text('later edit')
        (src / 'local').write_text('untracked')
        bundle = self.work / 'app.bundle'
        pin = client.make_delta(src, base, tip, bundle)
        with self.assertRaises(ValueError):
            client.make_delta(src, tip, base, self.work / 'wrong')
        with patch.object(client, 'remote', local_shell):
            client.stage('fixture', tip, 'app.bundle', bundle, pin)
            client.stage('fixture', tip, 'app.bundle', bundle, pin)
        client.git(dst, 'remote', 'add', 'origin', src.as_uri())
        driver = Path(__file__).with_name('run.sh').read_text()
        checkout = driver[driver.index('# A private joint test'):driver.index('test ! -e "$repo/keystore.properties"')]
        env = dict(os.environ, repo=str(dst), revision=tip, root=str(self.storage), target='joint',
                   mode='debug', ABYSSME_JOINT_BASE=base, ABYSSME_JOINT_SHA256=pin)
        for bad in ({'target': 'platform'}, {'mode': 'unsigned'}, {'ABYSSME_JOINT_SHA256': '0' * 64}):
            result = subprocess.run(['bash', '-euc', checkout], env={**env, **bad}, capture_output=True)
            self.assertEqual(result.returncode, 2, result.stderr)
        result = subprocess.run(['bash', '-euc', checkout], env=env, text=True, capture_output=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(client.git(dst, 'rev-parse', 'HEAD').decode().strip(), tip)
        self.assertEqual((dst / 'file').read_text(), 'reviewed')
        self.assertFalse((dst / 'local').exists())
        self.assertEqual(client.git(dst, 'status', '--porcelain'), b'')

    def test_failed_upload_never_changes_inputs(self):
        name, revision = 'portable-kit.zip', 'd' * 40
        f = self.work / 'kit'
        f.write_bytes(b'original')
        dest = self.storage / 'sources/joint' / revision / name
        with patch.object(client, 'remote', local_shell):
            with self.assertRaises(subprocess.CalledProcessError):
                client.stage('fixture', revision, name, f, '0' * 64)
            self.assertEqual(list(dest.parent.iterdir()), [])
            client.stage('fixture', revision, name, f, client.digest(f))
            f.write_bytes(b'changed')
            with self.assertRaises(subprocess.CalledProcessError):
                client.stage('fixture', revision, name, f, client.digest(f))
            self.assertEqual(dest.read_bytes(), b'original')
        with self.assertRaises(ValueError):
            client.remote('-BadOption', 'exit 1')

    def test_batch_ssh_uses_only_the_build_channel(self):
        with patch.object(subprocess, 'run') as invoke:
            client.remote('fixture', 'true')
        command = invoke.call_args.args[0]
        self.assertEqual(command[:2], ['ssh', '-T'])
        for option in ['BatchMode=yes', 'StrictHostKeyChecking=yes', 'ForwardAgent=no',
                       'ForwardX11=no', 'ClearAllForwardings=yes']:
            self.assertIn('-o' + option, command[:-2])
        self.assertEqual(command[-2], 'fixture')

    def test_service_host_private_paths_and_cpu_budget(self):
        driver = Path(__file__).with_name('run.sh').read_text()
        # Exercise the real shell up to the lock, then print the container
        # arguments without invoking Docker, Gradle, SSH or a network.
        start = driver.split('exec 9>', 1)[0]
        run = driver[driver.index('docker run --rm'):].split(' 2>&1 | tee', 1)[0]
        script = 'umask 022\n' + start + '''
umask
repo="$root/repo" out="$root/out/probe" image=fixture
source_mount=()
docker() { printf '%s\\n' "$@"; }
''' + run
        env = dict(os.environ, ABYSSME_JOINT_BASE='f' * 40)
        args = ['bash', '-c', script, 'fixture', 'a' * 40, 'debug', 'joint',
                'b' * 64, 'c' * 64, 'd' * 64]
        result = subprocess.run(args, env=env, text=True, capture_output=True, check=True)
        command = result.stdout.splitlines()
        self.assertEqual(command[0], '0077')
        self.assertEqual(self.storage.stat().st_mode & 0o077, 0)
        self.assertEqual([s for s in command if s.startswith('--cpus=')], ['--cpus=1'])
        for option in ['--cpu-shares=128', '--memory=4g', '--memory-swap=4g', '--read-only',
                       '--cap-drop=ALL', '--security-opt=no-new-privileges']:
            self.assertIn(option, command)
        ordinary = subprocess.run(args, env=dict(env, ABYSSME_JOINT_BASE=''), text=True,
                                  capture_output=True, check=True).stdout.splitlines()
        self.assertIn('--cpus=2', ordinary)
        other = self.work / 'unrelated'
        other.mkdir()
        for path in ['cache', 'tmp', 'sources', 'out', 'build.lock', 'cache/home', 'cache/gradle',
                     'sources/symbian-rc11.zip', 'sources/symbian-rc11.zip.part', 'sources/joint',
                     'sources/joint/' + 'a' * 40]:
            link = self.storage / path
            link.parent.mkdir(parents=True, exist_ok=True)
            link.symlink_to(other)
            with self.subTest(path=path):
                failed = subprocess.run(args, env=env, text=True, capture_output=True)
                self.assertEqual(failed.returncode, 2)
                self.assertIn('dedicated build directories', failed.stderr)
            link.unlink()
        self.assertEqual(list(other.iterdir()), [])

    def test_configured_build_root_for_both_directions(self):
        root = self.work / 'other builder'
        revision = 'c' * 40
        run = '20261230T200054Z-' + revision[:12] + '-debug-joint'
        source = self.work / 'input'
        source.write_bytes(b'reviewed')
        report = root / 'out' / run / 'BUILD-INFO.json'
        report.parent.mkdir(parents=True)
        report.write_bytes(b'{}')
        target = self.work / 'download'
        with patch.object(client, 'remote', local_shell), patch.dict(os.environ, ABYSSME_BUILD_ROOT=str(root)):
            client.stage('fixture', revision, 'app.bundle', source, client.digest(source))
            client.fetch('fixture', run, report.name, target)
            self.assertEqual(target.read_bytes(), report.read_bytes())
            # A receiver must not follow a redirected run or output parent.
            for index, path in enumerate([report.parent, root / 'out']):
                relocated = self.work / f'other-output-{index}'
                path.rename(relocated)
                path.symlink_to(relocated)
                retry = self.work / f'download-{index}'
                with self.assertRaises(subprocess.CalledProcessError):
                    client.fetch('fixture', run, report.name, retry)
                self.assertEqual(retry.read_bytes(), b'')
                path.unlink()
                relocated.rename(path)
            self.assertEqual((root / 'sources/joint' / revision / 'app.bundle').read_bytes(), source.read_bytes())
            self.assertFalse(self.storage.exists())
            os.environ['ABYSSME_BUILD_ROOT'] = str(self.work)
            with self.assertRaises(subprocess.CalledProcessError):
                client.stage('fixture', revision, 'app.bundle', source, client.digest(source))
            self.assertFalse((self.work / 'sources').exists())

    def test_native_report_must_cover_current_selection(self):
        report = link_receipt('a' * 64, 'b' * 64)
        self.assertEqual(len(report['products']), 14)
        self.assertIn('libabyssexen_portable.so', report['products'])
        for field in ('products', 'tools', 'grants', 'separate', 'notice'):
            with self.subTest(field=field), self.assertRaises(ValueError):
                client.verify_native_receipt({**report, field: {}})
        first = next(iter(report['products'].values()))
        for field in ('driver', 'sha256', 'objects', 'ndkInputs'):
            with patch.dict(first, {field: ''}), self.subTest(field=field), self.assertRaises(ValueError):
                client.verify_native_receipt(report)

    def test_downloaded_archive_cross_checks_linked_libraries(self):
        report = link_receipt('a' * 64, 'b' * 64)
        receipt = self.work / 'NDK-LINKS.json'
        archive = self.work / 'layout.zip'
        with ZipFile(archive, 'x') as package:
            package.writestr(report['notice'], b'fixture')
            for name in report['products']:
                package.writestr('lib/arm64-v8a/' + name, name.encode())
        report['apkSha256'] = client.digest(archive)
        receipt.write_text(json.dumps(report))
        info = dict(size=archive.stat().st_size, sha256=report['apkSha256'], ndkLinksSha256=client.digest(receipt))
        client.verify_download(archive, info, self.work)
        report['products']['libdidj_run.so']['sha256'] = '0' * 64
        receipt.write_text(json.dumps(report))
        with self.assertRaisesRegex(ValueError, 'Changed native receipt'):
            client.verify_download(archive, info, self.work)
        info['ndkLinksSha256'] = client.digest(receipt)
        with self.assertRaisesRegex(ValueError, 'libdidj_run.so'):
            client.verify_download(archive, info, self.work)

    def completed_job(self):
        base, tip = 'a' * 40, 'b' * 40
        pins = [c * 64 for c in '1234']
        folder = self.storage / 'out' / f'20261230T010203Z-{tip[:12]}-debug-joint'
        folder.mkdir(parents=True)
        apk = folder / 'fixture.apk'
        report = link_receipt('', pins[2])
        with ZipFile(apk, 'x') as z:
            z.writestr(report['notice'], b'fixture')
            for name in report['products']:
                z.writestr('lib/arm64-v8a/' + name, name.encode())
        report['apkSha256'] = client.digest(apk)
        links = folder / 'NDK-LINKS.json'
        links.write_text(json.dumps(report))
        (folder / 'IMAGE-ID.txt').write_text('sha256:' + 'e' * 64 + '\n')
        (folder / 'JOINT-CHECKOUT.txt').write_text(' '.join((base, tip, pins[-1])))
        (folder / 'SHA256SUMS.txt').write_text(f"{report['apkSha256']}  {apk.name}\n")
        info = dict(revision=tip, mode='debug', target='joint', production_signed=False, device_tested=False,
                    applicationId=client.APP_ID, platformInputsSha256=pins[0], platformSourcesSha256=pins[1],
                    portableKitSha256=pins[2], apk=apk.name, sha256=report['apkSha256'], size=apk.stat().st_size,
                    ndkLinksSha256=client.digest(links), tests=dict(tests=2, errors=0, failures=0),
                    android=joint_apk.parse(BADGING, CERTS, 354, 'test', TREE), versionCode=354, version='test')
        (folder / 'BUILD-INFO.json').write_text(json.dumps(info))
        runner = Path(client.__file__).with_name('run.sh').read_text()
        finish = runner[runner.rindex('if [[ "$target" == joint && -n '):]
        output = subprocess.check_output(['bash', '-eu', '-o', 'pipefail', '-c', finish],
                                         env=dict(os.environ, target='joint', ABYSSME_JOINT_BASE=base, out=str(folder)))
        log = self.work / 'runner.log'
        log.write_bytes(output)
        return apk, client.completed_run('fixture', base, tip, pins, log)

    def test_resume_after_an_interrupted_download_needs_no_upload_or_checkout(self):
        apk, ticket = self.completed_job()
        first, retry = self.work / 'attempt', self.work / 'retry'
        first.mkdir()
        retry.mkdir()

        def interrupt(host, script, *args, **options):
            if args[-1] == apk.name:
                options['stdout'].write(b'incomplete')
                raise subprocess.CalledProcessError(255, 'ssh')
            return local_shell(host, script, *args, **options)

        with chdir(first), patch.object(client, 'remote', interrupt), self.assertRaises(subprocess.CalledProcessError):
            client.download('fixture', ticket, first, first)
        saved = first / client.TRANSFER
        self.assertEqual(json.loads(saved.read_bytes()), ticket)
        self.assertFalse((first / apk.name).exists())
        env = dict(ABYSSME_WORK_DIR=str(retry), ABYSSME_EVIDENCE=str(retry), ABYSSME_ARTIFACTS=str(retry))
        with chdir(retry), patch.dict(os.environ, env), patch.object(client, 'remote', side_effect=local_shell) as ssh, \
                patch.object(client, 'build', side_effect=AssertionError('Unexpected build')), \
                patch.object(os, 'nice'), patch.object(sys, 'argv', ['client', '--host', 'fixture', '--resume', str(saved)]):
            client.main()
        self.assertEqual([c.args[-1] for c in ssh.call_args_list], [*client.RECEIPTS, apk.name])
        self.assertEqual((retry / apk.name).read_bytes(), apk.read_bytes())
        self.assertEqual((first / 'candidate.apk').read_bytes(), b'incomplete')

    def test_resume_binds_host_revision_and_completed_reports(self):
        apk, ticket = self.completed_job()
        with patch.object(client, 'remote', side_effect=AssertionError('Unexpected connection')):
            for bad in [{'host': 'other'}, {'run': '../elsewhere'}, {'revision': 'e' * 40},
                        {'pins': ticket['pins'][:3]}, {'receiptsSha256': 'invalid'}]:
                with self.subTest(bad=bad), self.assertRaises(ValueError):
                    client.download('fixture', {**ticket, **bad}, self.work, self.work)
        (apk.parent / 'IMAGE-ID.txt').write_text('different build\n')
        with chdir(self.work), patch.object(client, 'remote', side_effect=local_shell) as ssh, \
                self.assertRaisesRegex(ValueError, 'Changed build receipts'):
            client.download('fixture', ticket, self.work, self.work)
        self.assertEqual([c.args[-1] for c in ssh.call_args_list], list(client.RECEIPTS))
        self.assertFalse((self.work / apk.name).exists())

    def test_receipt_pins_and_boundaries(self):
        base, tip = 'a' * 40, 'b' * 40
        pins = [c * 64 for c in '1234']
        (self.work / 'JOINT-CHECKOUT.txt').write_text(' '.join((base, tip, pins[-1])))
        links = self.work / 'NDK-LINKS.json'
        apk = 'AbyssME-debug.apk'
        value = sha256(b'test output').hexdigest()
        links.write_text(json.dumps(link_receipt(value, pins[2])))
        (self.work / 'SHA256SUMS.txt').write_text(f'{value}  {apk}\n')
        info = dict(revision=tip, mode='debug', target='joint', production_signed=False, device_tested=False,
                    applicationId=client.APP_ID, platformInputsSha256=pins[0], platformSourcesSha256=pins[1],
                    portableKitSha256=pins[2], apk=apk, sha256=value, ndkLinksSha256=client.digest(links),
                    android=joint_apk.parse(BADGING, CERTS, 354, 'test', TREE), versionCode=354, version='test',
                    tests=dict(tests=2, errors=0, failures=0))
        record = self.work / 'BUILD-INFO.json'
        record.write_text(json.dumps(info))
        self.assertEqual(client.verify_receipts(self.work, base, tip, pins), info)
        for key, other in [('applicationId', 'public'), ('revision', base), ('apk', '../other.apk'),
                           ('device_tested', True), ('portableKitSha256', pins[0]),
                           ('ndkLinksSha256', pins[2]), ('mode', 'unsigned'), ('versionCode', 355),
                           ('android', {**info['android'], 'appComponentFactory': 'other'}),
                           ('android', {**info['android'], 'platformComponents': ['wp7/Wp7Launch']}),
                           ('android', {**info['android'], 'debug': False})]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                record.write_text(json.dumps({**info, key: other}))
                client.verify_receipts(self.work, base, tip, pins)


if __name__ == '__main__':
    unittest.main()
