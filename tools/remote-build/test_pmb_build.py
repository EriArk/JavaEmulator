#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check server hand-off and isolation without Git remotes, Docker, Gradle or an APK."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
REV = '3' * 40
IMAGE = 'sha256:' + 'd' * 64


class PmbBuild(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        self.stage = self.folder / 'builder'
        self.log = self.folder / 'docker.log'
        self.tools = self.folder / 'bin'
        self.tools.mkdir()
        for command in 'bash cp date find flock id mkdir mktemp realpath rm sha256sum tee'.split():
            (self.tools / command).symlink_to(shutil.which(command))
        self.env = dict(PATH=str(self.tools), HOME=str(self.folder), ABYSSME_BUILD_ROOT=str(self.stage),
                        TEST_ROOT=str(ROOT), DOCKER_LOG=str(self.log), IMAGE=IMAGE, TEST_REV=REV, LC_ALL='C')
        self.stub('awk', 'echo 10000000')
        self.stub('git', r'''
if [[ $1 == init ]]; then
    mkdir -p "$2/.git" "$2/tools/remote-build" "$2/engines/pmb887x/portable"
    for f in tools/remote-build/build-pmb.sh engines/pmb887x/portable/Dockerfile; do
        cp "$TEST_ROOT/$f" "$2/$f"
    done
elif [[ $1 == -C && $3 == rev-parse && $4 == HEAD ]]; then
    echo "$TEST_REV"
else
    [[ $1 == -C && $3 =~ ^(remote|status|fetch|-c)$ ]]
fi''')
        self.stub('docker', r'''
printf '%s\n' "$*" >> "$DOCKER_LOG"
case $1 in
  build) ;;
  image) echo "$IMAGE" ;;
  run)
    if [[ $4 == abyssme-pmb-run ]]; then
        [[ -z ${FAIL_LINUX:-} ]] || exit 56
        for mount in "$@"; do
            if [[ $mount == *:/work ]]; then
                work=${mount%:/work}
                mkdir -p "$work/clean/stage"
                echo '{}' > "$work/PMB-BUILD.json"
            fi
        done
    else
        [[ $4 == abyssme-build-run ]]
    fi ;;
  *) exit 55 ;;
esac''')
        self.archive = self.stage / 'sources/pmb' / REV / 'pmb-sources.zip'
        self.archive.parent.mkdir(parents=True)
        self.archive.write_bytes(b'opaque test kit')
        self.pin = hashlib.sha256(self.archive.read_bytes()).hexdigest()

    def stub(self, name, code):
        file = self.tools / name
        file.write_text('#!/bin/bash\nset -eu\n' + code + '\n')
        file.chmod(0o700)

    def run_script(self, name, *args):
        return subprocess.run(['bash', str(HERE / name), *args], env=self.env, text=True,
                              cwd=self.folder, timeout=10, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)

    def test_debug_only_with_one_pin(self):
        for script, prefix in [('run.sh', [REV]), ('container-build.sh', [])]:
            for mode, args in [('unsigned', [self.pin]), ('debug', []),
                               ('debug', ['x' * 64]), ('debug', [self.pin, self.pin])]:
                result = self.run_script(script, *prefix, mode, 'pmb', *args)
                self.assertEqual(result.returncode, 2, result.stdout)
        self.assertFalse(self.log.exists())

    def test_serial_offline_build_and_read_only_stage(self):
        result = self.run_script('run.sh', REV, 'debug', 'pmb', self.pin)
        self.assertEqual(result.returncode, 0, result.stdout)
        lines = self.log.read_text().splitlines()
        linux, android = [line for line in lines if line.startswith('run ')]
        for option in ['--cpus=1', '--network=none', '--read-only', '/repo:/src:ro',
                       f'{self.archive}:/pmb-sources.zip:ro', IMAGE, self.pin]:
            self.assertIn(option, ' '.join(lines[lines.index(linux):lines.index(android)]))
        self.assertIn('/clean/stage:/sources/pmb-stage:ro', android)
        self.assertIn('debug pmb ' + self.pin, android)
        for other in ['portable-kit.zip', 'platform-inputs.zip', 'symbian', 'pmb-sources.zip']:
            self.assertNotIn(other, android)
        out = next((self.stage / 'out').iterdir())
        self.assertEqual((out / 'PMB-IMAGE-ID.txt').read_text().strip(), IMAGE)
        self.assertEqual((out / 'PMB-BUILD.json').read_text().strip(), '{}')
        self.assertIn(f'Artifacts: {out}', result.stdout)
        self.assertFalse((self.stage / 'repo').exists())
        self.assertEqual(list(self.stage.glob('pmb.????????')), [])
        self.assertEqual(len(list((self.stage / 'pmb-work').glob('*/clean/stage'))), 1)

    def test_wrong_checkout_blocks_image_build(self):
        self.env['TEST_REV'] = 'a' * 40
        result = self.run_script('run.sh', REV, 'debug', 'pmb', self.pin)
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(self.log.exists())

    def test_wrong_pin_and_linux_failure_block_android(self):
        result = self.run_script('run.sh', REV, 'debug', 'pmb', 'e' * 64)
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(self.log.exists())
        self.env['FAIL_LINUX'] = '1'
        result = self.run_script('run.sh', REV, 'debug', 'pmb', self.pin)
        self.assertEqual(result.returncode, 56, result.stdout)
        self.assertNotIn('abyssme-build-run', self.log.read_text())
        self.assertNotIn('Artifacts:', result.stdout)

    def test_symlinks_do_not_supply_input(self):
        saved = self.archive.rename(self.archive.with_name('saved.zip'))
        self.archive.symlink_to(saved)
        result = self.run_script('run.sh', REV, 'debug', 'pmb', self.pin)
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(self.log.exists())


if __name__ == '__main__':
    unittest.main()
