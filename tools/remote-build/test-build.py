#!/usr/bin/env python3
"""Run a Linux APK packaging command with disk-backed scratch and durable evidence."""
import argparse
import os
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import time


def stop_group(process):
    # A packager can spawn zipalign, a JVM, or its own build shell.
    try:
        os.killpg(process.pid, signal.SIGTERM)
        deadline = time.monotonic() + 2
        while time.monotonic() < deadline:
            process.poll()
            os.killpg(process.pid, 0)
            time.sleep(0.05)
        os.killpg(process.pid, signal.SIGKILL)
    except ProcessLookupError:
        pass
    process.wait()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('command', nargs=argparse.REMAINDER)
    args = parser.parse_args().command
    if args[:1] == ['--']:
        args = args[1:]
    if not args:
        parser.error('supply a build command after --')

    repo = Path(__file__).resolve().parents[2]
    root = Path(os.environ.get('ABYSSME_BUILD_RUNS', repo / 'build/test-runs')).resolve()
    root.mkdir(parents=True, exist_ok=True)
    fs = subprocess.check_output(['findmnt', '-n', '-o', 'FSTYPE', '-T', root], text=True).strip()
    if fs in ('tmpfs', 'ramfs'):
        parser.error(f'APK build directory resides on {fs}: {root}')

    cancelled = 0

    def cancel(signum, _frame):
        nonlocal cancelled
        cancelled = signum

    for sig in (signal.SIGINT, signal.SIGTERM, signal.SIGHUP):
        signal.signal(sig, cancel)

    run = Path(tempfile.mkdtemp(prefix=time.strftime('%Y%m%d-%H%M%S-'), dir=root))
    print(f'Build directory: {run}', flush=True)
    evidence = run / 'evidence'
    evidence.mkdir()
    with (evidence / 'build.log').open('wb') as log, tempfile.TemporaryDirectory(dir=run, prefix='work-') as scratch:
        work = Path(scratch)
        artifacts = work / 'artifacts'
        artifacts.mkdir()
        tmp = work / 'tmp'
        tmp.mkdir()
        env = dict(os.environ, TMPDIR=str(tmp), TMP=str(tmp), TEMP=str(tmp),
                   ABYSSME_REPO=str(repo), ABYSSME_WORK_DIR=str(work),
                   ABYSSME_ARTIFACTS=str(artifacts), ABYSSME_EVIDENCE=str(evidence))
        env['JAVA_TOOL_OPTIONS'] = (env.get('JAVA_TOOL_OPTIONS', '') +
                                   f' "-Djava.io.tmpdir={tmp}"').strip()
        if cancelled:
            return 128 + cancelled
        try:
            process = subprocess.Popen(args, cwd=work, env=env, stdout=log,
                                       stderr=subprocess.STDOUT, start_new_session=True)
        except OSError as error:
            log.write(f'{error}\n'.encode())
            print(error, file=sys.stderr)
            return 1
        try:
            while process.poll() is None and not cancelled:
                time.sleep(0.1)
        finally:
            stop_group(process)
        if cancelled:
            return 128 + cancelled
        if process.returncode:
            return process.returncode if process.returncode > 0 else 128 - process.returncode
        if not any(p.is_file() and not p.is_symlink() for p in artifacts.glob('*.apk')):
            print('The command produced no final APK in ABYSSME_ARTIFACTS.', file=sys.stderr)
            return 1
        artifacts.rename(run / 'artifacts')
    return 0


if __name__ == '__main__':
    sys.exit(main())
