#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check directional repeat at the guest BIOS through the linked portable runner."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import selectors
import subprocess
import tempfile
from linked import dot, records, send

SECTOR = '9f4cb63603500e5495ee9b6f61cde3926e3c806e33dc7f4057ed6911a144bae8'
CONFIG = '3fca7f3ba85498a03a42c3c078eebe7c80e666348802cc7a5a3c6e48f3e5c88a'
UP, DOWN, RIGHT, LEFT = 273, 274, 275, 276
ENTER, F1, F2 = 13, 282, 283
PAUSE = ((b'P', 1), (b'P', 0))


def press(key):
    return b'D', key


def release(key):
    return b'U', key


# After an F1 delimiter, expect these initial BIOS scans and then only the given repeat.
CASES = [
    ('duplicate down', [press(UP), press(UP)], [0x48], 0x48),
    ('tap Enter', [press(UP), press(ENTER), release(ENTER)], [0x48, 0x1c], 0x48),
    ('tap F2', [press(DOWN), press(F2), release(F2)], [0x50, 0x3c], 0x50),
    ('release newer arrow', [press(RIGHT), press(LEFT), release(LEFT)], [0x4d, 0x4b], 0x4d),
    ('release older arrow', [press(LEFT), press(DOWN), release(LEFT)], [0x4b, 0x50], 0x50),
    ('release both', [press(UP), press(ENTER), release(ENTER), release(UP)], [0x48, 0x1c], None),
    ('pause', [press(RIGHT), press(ENTER), release(ENTER), *PAUSE], [0x4d, 0x1c], None),
    ('no extra Enter', [press(ENTER), press(LEFT), release(LEFT)], [0x1c, 0x4b], None),
]


def check(frame, index):
    name, _, initial, repeat = CASES[index]
    scans, ticks = [], []
    for y in range(12 + index * 16, 28 + index * 16):
        row = frame[y * 2560:(y + 1) * 2560]
        marks = [x for x in range(265) if row[x * 4:x * 4 + 4] == b'\xff' * 4]
        if not marks:
            break
        scan, tick = marks
        scans.append(scan)
        ticks.append(tick - 256)
    n = len(initial)
    good = scans[:n] == initial and len(scans) < 16
    if repeat is None:
        good = good and len(scans) == n
    else:
        # A 250 ms delay spans four or five BIOS ticks. Allow one tick of polling jitter.
        good = (good and len(scans) >= n + 2 and 3 <= ticks[n] <= 6
                and all(code == repeat for code in scans[n:]))
    print('PASS' if good else 'FAIL', name, bytes(scans).hex(' '), 'ticks', *ticks)
    return good


def run(runner, folder):
    pending = bytearray()
    step = failures = 0
    with subprocess.Popen([runner, folder / 'portable.conf', folder], cwd=folder,
                          stdin=subprocess.PIPE, stdout=subprocess.PIPE) as child, \
            selectors.DefaultSelector() as selector:
        selector.register(child.stdout, selectors.EVENT_READ)
        try:
            send(child, (b'S', 1000))
            while selector.select(timeout=120):
                chunk = os.read(child.stdout.fileno(), 65536)
                if not chunk:
                    if step != len(CASES) + 1 or pending or child.wait(timeout=5):
                        raise RuntimeError(f'Unexpected exit at step {step}')
                    return failures
                pending.extend(chunk)
                for frame in records(pending):
                    if frame is None or not dot(frame, 300 + step):
                        continue
                    if step:
                        failures += not check(frame, step - 1)
                    if step == len(CASES):
                        send(child, (b'Q', 0))
                    else:
                        send(child, *PAUSE, press(F1), release(F1), *CASES[step][1])
                    step += 1
            raise TimeoutError(f'No guest progress at step {step}')
        finally:
            if child.poll() is None:
                child.kill()
                child.wait()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('runner', type=Path)
    parser.add_argument('config', type=Path, help='GeosProbe data/second/portable.conf')
    parser.add_argument('sector', type=Path, help='Binary .text from interaction.S')
    args = parser.parse_args()
    config, sector = args.config.read_bytes(), args.sector.read_bytes()
    if sha256(config).hexdigest() != CONFIG or sha256(sector).hexdigest() != SECTOR:
        parser.error('Use the generated configuration and interaction sector')
    with tempfile.TemporaryDirectory(dir=args.sector.resolve().parent) as tmp:
        folder = Path(tmp)
        (folder / 'portable.conf').write_bytes(config)
        with (folder / 'portable.img').open('xb') as disk:
            disk.write(sector)
            disk.truncate(512 * 63 * 16 * 65)
        raise SystemExit(bool(run(args.runner.resolve(), folder)))
