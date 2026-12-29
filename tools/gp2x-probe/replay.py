#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare a checkpoint with a fresh process. Accept only caller-supplied game packs."""
import argparse
import ctypes as c
from hashlib import sha256
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import zlib


def run(args):
    storage = args.work / 'saves'
    lib = c.CDLL(str(args.library.resolve()))
    lib.gph_error.restype = c.c_char_p
    lib.gph_presented.restype = c.c_uint
    for name in ('open', 'done', 'frame', 'screen', 'flush', 'checkpoint'):
        getattr(lib, 'gph_' + name).restype = c.c_bool
    screen = (c.c_uint32 * (320 * 240))()
    pcm = (c.c_int16 * 1600)()

    def check(result, action):
        if not result:
            raise RuntimeError(f'{action} failed: {lib.gph_error()!r}')

    check(lib.gph_open(bytes(args.pack), bytes(storage)), 'open')
    trace = sha256()
    images, audible = set(), 0
    start = args.slot if args.resume else args.start
    try:
        if args.resume or args.seed:
            check(lib.gph_checkpoint(False), 'load')
            check(lib.gph_screen(screen), 'screen')
            if not args.resume and (args.seed / 'saved.xrgb').read_bytes() != bytes(screen):
                raise ValueError('Seed framebuffer differs')
        for i in range(start, args.end):
            if i == args.slot:
                if not args.resume:
                    check(lib.gph_checkpoint(True), 'save')
                    (args.work / 'saved.xrgb').write_bytes(bytes(screen))
                elif (args.work / 'saved.xrgb').read_bytes() != bytes(screen):
                    raise ValueError('Restored framebuffer differs')
            buttons = 0
            for at, bit, length in args.press:
                if at <= i < at + length:
                    buttons |= 1 << bit
            fresh = lib.gph_frame(buttons, screen, pcm)
            check(not lib.gph_done(), f'frame {i}')
            if fresh:
                images.add(zlib.crc32(screen))
            if any(pcm):
                audible += 1
            if i >= args.slot:
                trace.update(struct.pack('<IBI', i, fresh, lib.gph_presented()))
                if fresh:
                    trace.update(screen)
                trace.update(pcm)
            if i in args.capture and not args.resume:
                (args.work / f'{i}.xrgb').write_bytes(bytes(screen))
        check(lib.gph_flush(), 'flush')
        expected = args.work / 'continuation.sha256'
        if args.resume:
            if trace.hexdigest() != expected.read_text().strip():
                raise ValueError('Cold replay mismatch')
        else:
            expected.write_text(trace.hexdigest() + '\n')
            (args.work / 'final.xrgb').write_bytes(bytes(screen))
        print('resume' if args.resume else 'initial', args.pack.name, 'steps', args.end-start,
              'presented', lib.gph_presented(), 'distinct', len(images), 'nonzero_pcm', audible,
              'continuation', trace.hexdigest(), flush=True)
    finally:
        lib.gph_close()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('library', type=Path)
    parser.add_argument('pack', type=Path)
    parser.add_argument('work', type=Path, help='New directory for isolated game data and evidence')
    parser.add_argument('--slot', type=int, required=True)
    parser.add_argument('--end', type=int, required=True)
    parser.add_argument('--press', type=int, nargs=3, action='append', default=[],
                        metavar=('STEP', 'BUTTON_BIT', 'DURATION'))
    parser.add_argument('--capture', type=int, action='append', default=[])
    parser.add_argument('--seed', type=Path, help='Earlier isolated run to branch from')
    parser.add_argument('--start', type=int, default=0, help='Step at which the seed was saved')
    parser.add_argument('--resume', action='store_true', help=argparse.SUPPRESS)
    args = parser.parse_args()
    if bool(args.seed) != bool(args.start):
        parser.error('Supply --seed and --start together')
    if not 0 <= args.start < args.slot < args.end or any(not 0 <= p[1] <= 18 for p in args.press):
        parser.error('Use 0 <= start < slot < end and button bits 0 through 18')
    if not args.resume:
        args.work.mkdir()
        storage = args.work / 'saves'
        storage.mkdir()
        if args.seed:
            for name in ('slot.gphstate', 'gph.files'):
                source = args.seed / 'saves' / name
                if source.exists() or name == 'slot.gphstate':
                    shutil.copyfile(source, storage / name)
    run(args)
    if not args.resume:
        subprocess.run([sys.executable, '-B', *sys.argv, '--resume'], check=True)
