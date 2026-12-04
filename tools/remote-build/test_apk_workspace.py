"""Regression checks for the Linux packaging launcher. Run with python3."""
import os
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import time
import unittest


LAUNCHER = Path(__file__).with_name('test-build.py').resolve()


class WorkspaceTests(unittest.TestCase):
    def setUp(self):
        root = LAUNCHER.parents[2] / 'build'
        root.mkdir(exist_ok=True)
        directory = tempfile.TemporaryDirectory(dir=root)
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.env = dict(os.environ, ABYSSME_BUILD_RUNS=str(self.root))

    def run_build(self, command):
        process = subprocess.Popen([sys.executable, LAUNCHER, '--', 'bash', '-ec', command],
                                   env=self.env, stdout=subprocess.PIPE, text=True)
        self.addCleanup(process.stdout.close)
        line = process.stdout.readline()
        self.assertTrue(line.startswith('Build directory: '))
        return process, Path(line.removeprefix('Build directory: ').strip())

    def test_commit_and_rollback(self):
        setup = '''
            test "$TMPDIR" = "$PWD/tmp" && test "$TMP" = "$TEMP"
            test "$PWD" = "$ABYSSME_WORK_DIR"
            echo result > "$ABYSSME_EVIDENCE/report"
            echo intermediate > "$TMP/sample.apk"
            echo APK > "$ABYSSME_ARTIFACTS/sample.apk"
        '''
        success, first = self.run_build(setup)
        failure, second = self.run_build(setup + '\nexit 17')
        self.assertEqual(success.wait(timeout=10), 0)
        self.assertEqual(failure.wait(timeout=10), 17)
        self.assertEqual((first / 'artifacts/sample.apk').read_text(), 'APK\n')
        self.assertFalse((second / 'artifacts').exists())
        for run in [first, second]:
            self.assertEqual((run / 'evidence/report').read_text(), 'result\n')
            self.assertFalse(list(run.glob('work-*')))

    def test_cancel_while_packager_is_running(self):
        for sig in (signal.SIGINT, signal.SIGTERM, signal.SIGHUP):
            with self.subTest(sig=sig):
                process, run = self.run_build('''
                    echo partial > "$ABYSSME_ARTIFACTS/cancelled.apk"
                    trap '' TERM INT HUP
                    echo ready > "$ABYSSME_EVIDENCE/status"
                    exec sleep 30
                ''')
                for _ in range(100):
                    if (run / 'evidence/status').exists():
                        break
                    time.sleep(0.05)
                self.assertTrue((run / 'evidence/status').is_file())
                process.send_signal(sig)
                self.assertEqual(process.wait(timeout=6), 128 + sig)
                self.assertEqual([p.name for p in run.iterdir()], ['evidence'])


if __name__ == '__main__':
    unittest.main()
