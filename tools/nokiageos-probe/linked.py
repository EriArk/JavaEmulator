#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run the generated DOS and optional MBR probes through the linked Linux runner."""
import argparse
from contextlib import closing
from hashlib import sha256
import os
from pathlib import Path
import selectors
import shutil
import struct
import subprocess
import tempfile
import time
from inspect_disk import Volume

DIAGNOSTIC = 'c29eab6b0e199ac5e89eb282a12f7f92bf67aba56e7cb9897b9064659be00198'
MBR = '935ac9bd7069919616792ab8e0756ab1b0d7536b1c7c4dd93f87be63de9c668a'
BOOT_PROBE = '2be7fd30466b06f16e42ea962e995f055a3fef8c9639cc65ed17c820cdb586e7'


def send(child, *commands):
    child.stdin.write(b''.join(struct.pack('>cH', tag, value) for tag, value in commands))
    child.stdin.flush()


def dot(frame, x):
    offset = (10 * 640 + x) * 4
    return frame[offset:offset + 4] == b'\xff' * 4


def audio_check(log):
    blocks = [tuple(map(int, line.split()[1:])) for line in log.splitlines()
              if line.startswith(b'GEOS_PCM ')]
    tone = 0
    for frames, used, low, high, rises, unequal in blocks:
        if frames != 735 or used != frames or unequal:
            raise ValueError('Expected complete 44.1 kHz blocks with equal left and right samples')
        # 1 kHz at 60 blocks per second yields 16 or 17 rising edges per block.
        if low < -100 and high > 100 and 15 <= rises <= 18:
            tone += 1
    if tone < 4:
        raise ValueError(f'Only {tone} tone blocks. Check the PCM observer link and speaker.')
    print(f'PC speaker produced {tone} tone blocks out of {len(blocks)} stereo blocks')


def records(pending):
    """Match GeosSession's complete display records, including identical buffers."""
    while pending:
        tag = pending[0]
        if tag == ord('='):
            del pending[0]
            yield None
            continue
        if tag not in b'FG':
            raise RuntimeError('Invalid display record')
        length = 640 * 200 * 4 + 1
        if len(pending) < length:
            return
        frame = pending[1:length] if tag == ord('G') else None
        del pending[:length]
        yield frame


def respond(child, frame, mode, step):
    """Advance only when the guest acknowledges the previous input on screen."""
    if mode == 'boot':
        if dot(frame, 23):
            raise RuntimeError(f'MBR guest failed at step {step}')
        if not dot(frame, 20 + step):
            return step
        if step == 0:
            send(child, (b'D', 304), (b'D', 273), (b'D', 13))  # Left Shift, Up, Enter.
            return 1
        if step == 1:
            # Pause, inject Escape while paused, resume, then tap F1.
            send(child, (b'P', 1), (b'D', 27), (b'U', 27), (b'P', 0), (b'D', 282), (b'U', 282))
            return 2
        return None
    if not dot(frame, 10):
        return step
    if dot(frame, 11):
        if mode == 'fresh' and not step:
            raise RuntimeError('Expected a fresh diagnostic disk')
        return None
    if mode == 'fresh' and not step:
        send(child, (b'D', 13), (b'U', 13))
        return 1
    return step


def launch(runner, folder, mode, audio=False):
    deadline = time.monotonic() + 6
    pending = bytearray()
    step = 0
    delivered = 0
    with tempfile.TemporaryFile(dir=folder) as log, subprocess.Popen(
            [runner, folder / 'portable.conf', folder], cwd=folder,
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log) as child, \
            selectors.DefaultSelector() as selector:
        selector.register(child.stdout, selectors.EVENT_READ)
        try:
            while time.monotonic() < deadline:
                if not selector.select(timeout=0.1):
                    continue
                chunk = os.read(child.stdout.fileno(), 65536)
                if not chunk:
                    if (mode != 'guest-exit' and step is not None) or pending:
                        raise RuntimeError(f'{mode} stopped at step {step} with {len(pending)} pending bytes')
                    break
                pending.extend(chunk)
                for frame in records(pending):
                    delivered += 1
                    if frame is None or step is None or mode == 'guest-exit':
                        continue
                    step = respond(child, frame, mode, step)
                    if step is None:
                        # Leave stdin open so EOF cannot substitute for the quit command.
                        send(child, (b'Q', 0))
                        deadline = time.monotonic() + 1.5
            else:
                raise TimeoutError(f'{mode} timed out at step {step} after {delivered} records')
            if child.wait(timeout=1):
                raise RuntimeError(f'Runner exited with status {child.returncode}')
            log.seek(0)
            messages = log.read()
            if mode == 'guest-exit':
                if b'[dosbox] core asked to exit' not in messages:
                    raise RuntimeError('Expected the DOS shell to shut down the core')
                print('Guest rejected the bad save and returned to the shell, which exited without Q')
            else:
                if audio:
                    audio_check(messages)
                print(f'{mode} delivered {delivered} display records. Runner exited on Q')
        except BaseException:
            if child.poll() is None:
                child.kill()
                child.wait()
            log.seek(0)
            print(log.read().decode(errors='replace')[-3000:])
            raise


def check(runner, work, boot=None, audio=False):
    first = work / 'data/first'
    with tempfile.TemporaryDirectory(dir=work) as temp:
        folder = Path(temp)
        disk = folder / 'portable.img'
        config = folder / 'portable.conf'
        shutil.copyfile(first / 'portable.img', disk)
        shutil.copyfile(first / 'portable.conf', config)
        with closing(Volume(disk)) as volume:
            if sha256(volume.files['PHONE/LOADER.EXE']).hexdigest() != DIAGNOSTIC:
                raise ValueError('Use the generated host probe directory')
            original = volume.files
        for mode in ('fresh', 'cold'):
            launch(runner, folder, mode)
            with closing(Volume(disk)) as volume:
                if volume.files != {**original, 'PHONE/PROBE.SAV': b'G'}:
                    raise ValueError('Unexpected diagnostic save or changed file on the FAT disk')
                saved = volume.offsets['PHONE/PROBE.SAV']
        # In this disposable copy the MZ returns via INT 21h/4Ch on a bad save.
        # The final autoexec command is EXIT. Keep the command pipe open throughout.
        with disk.open('r+b') as out:
            out.seek(saved)
            out.write(b'!')
        launch(runner, folder, 'guest-exit')
        with closing(Volume(disk)) as volume:
            if volume.files != {**original, 'PHONE/PROBE.SAV': b'!'}:
                raise ValueError('Guest exit changed the damaged save or another file')
        if boot:
            second = work / 'data/second'
            shutil.copyfile(second / 'portable.img', disk)
            shutil.copyfile(second / 'portable.conf', config)
            program = boot.read_bytes()
            with closing(Volume(disk)) as volume:
                pattern = bytes((i * 31 + 7) % 256 for i in range(80001))
                if (sha256(volume.mbr[:108]).hexdigest() != MBR or volume.files['KERNEL.SYS'] != pattern
                        or struct.unpack_from('<HH', volume.mbr, 432) != (352, 157)
                        or volume.offsets['KERNEL.SYS'] != 352 * 512 or len(program) > 512
                        or sha256(program).hexdigest() != BOOT_PROBE):
                    raise ValueError('Expected the generated MBR disk and a one-sector test program')
            with disk.open('r+b') as out:
                out.seek(352 * 512)
                out.write(program)
            launch(runner, folder, 'boot', audio)
    print('Linked DOSBox ran the generated MZ, accepted Enter and restored its file on cold start')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('runner', type=Path)
    parser.add_argument('work', type=Path)
    parser.add_argument('--boot', type=Path, help='Also run the assembled boot-probe.S on the second disk')
    parser.add_argument('--audio', action='store_true', help='Require the audio.c observer on the MBR test')
    args = parser.parse_args()
    if args.audio and not args.boot:
        parser.error('--audio requires --boot')
    check(args.runner.resolve(), args.work.resolve(), args.boot, args.audio)
