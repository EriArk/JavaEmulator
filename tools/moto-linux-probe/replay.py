#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Replay a private MOT1 program on Linux. Run twice, once with --resume."""
from hashlib import sha256
from pathlib import Path
import argparse
import ctypes as c
import shutil
import struct
import time
import zlib


def runtime(path):
    lib = c.CDLL(str(path.resolve()))
    for name in ('open','frame','done','checkpoint','flush','screen'):
        getattr(lib,'moto_'+name).restype = c.c_bool
    for name in ('close','key','touch','cancel'):
        getattr(lib,'moto_'+name).restype = None
    lib.moto_open.argtypes = [c.c_char_p,c.c_char_p]
    lib.moto_checkpoint.argtypes = [c.c_bool]
    lib.moto_key.argtypes = [c.c_int,c.c_bool]
    lib.moto_touch.argtypes = [c.c_int,c.c_int]
    lib.moto_error.restype = c.c_char_p
    lib.moto_presented.restype = c.c_uint
    return lib


def capture(screen, width):
    def chunk(name, data):
        return struct.pack('>I',len(data))+name+data+struct.pack('>I',zlib.crc32(name+data))
    height = len(screen)//width
    header = struct.pack('>IIBBBBB',width,height,8,2,0,0,0)
    raw = bytes(screen)
    rgb = bytearray(len(screen)*3)
    for i in range(3):
        rgb[i::3] = raw[2-i::4]
    rows = b''.join(b'\0'+rgb[i:i+3*width] for i in range(0,len(rgb),3*width))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+chunk(b'IDAT',zlib.compress(rows,1))+chunk(b'IEND',b'')


def run(args):
    lib = runtime(args.library)
    panel = (c.c_uint32*76800)()
    pcm = (c.c_int16*1600)()
    saves = args.work/'saves'
    if not args.resume:
        saves.mkdir(parents=True)
        if args.files:
            if not args.files.is_file() or args.files.is_symlink() or args.files.stat().st_size > 9 << 20:
                raise ValueError('Expected a regular Motorola file overlay')
            shutil.copyfile(args.files,saves/'moto.files')
    with args.game.open('rb') as f:
        width = 240 if struct.unpack('<III',f.read(12))[1]==87 else 320
    if not lib.moto_open(bytes(args.game),bytes(saves)):
        raise RuntimeError(lib.moto_error())
    try:
        start = args.slot if args.resume else 0
        if args.resume:
            if not lib.moto_checkpoint(False) or not lib.moto_screen(panel):
                raise RuntimeError('Unable to restore this program')
            if bytes(panel)!=(args.work/'saved.raw').read_bytes():
                raise ValueError('The restored screen changed')
        trace = sha256()
        images = set()
        audible = 0
        presented = lib.moto_presented()
        for i in range(start,args.end):
            if i==args.slot and not args.resume:
                if not lib.moto_checkpoint(True):
                    raise RuntimeError('Could not save the checkpoint')
                (args.work/'saved.raw').write_bytes(bytes(panel))
            for at,symbol,length in args.key:
                if at==i:
                    lib.moto_key(symbol,True)
                if at+length==i:
                    lib.moto_key(symbol,False)
            for at,x,y,length in args.pen:
                if at==i:
                    lib.moto_touch(x,y)
                if at+length==i:
                    lib.moto_touch(-1,-1)
            fresh = lib.moto_frame(0,panel,pcm)
            if args.expect_exit and i+1==args.end:
                if not lib.moto_done() or lib.moto_error():
                    raise RuntimeError(f'Expected a normal stop at tick {i}, got {lib.moto_error()!r}')
            elif lib.moto_done():
                raise RuntimeError(f'Program stopped at tick {i} with {lib.moto_error()!r}')
            count = lib.moto_presented()
            if count!=presented+int(fresh):
                raise ValueError('Inconsistent frame count')
            presented = count
            if fresh:
                images.add(zlib.crc32(panel))
            if any(pcm):
                audible += 1
            if i>=args.slot:
                trace.update(struct.pack('<IBI',i,fresh,presented))
                if fresh:
                    trace.update(panel)
                trace.update(pcm)
            if not args.resume and i in args.capture:
                (args.work/f'{i}.png').write_bytes(capture(panel,width))
            if args.rest_ms:
                time.sleep(args.rest_ms/1000)
        if not lib.moto_flush():
            raise RuntimeError('Could not flush game files')
        expected = args.work/'continuation.sha256'
        if args.resume:
            if expected.read_text().strip()!=trace.hexdigest():
                raise ValueError('Replay changed after restoring the checkpoint')
        else:
            expected.write_text(trace.hexdigest()+'\n')
        print('resume' if args.resume else 'initial', 'ticks',args.end-start,'presentations',presented,
              'distinct',len(images),'nonzero_pcm',audible,'continuation',trace.hexdigest())
    finally:
        lib.moto_close()


if __name__=='__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('library',type=Path)
    parser.add_argument('game',type=Path)
    parser.add_argument('work',type=Path)
    parser.add_argument('--end',type=int,required=True)
    parser.add_argument('--slot',type=int,required=True)
    parser.add_argument('--key',type=int,nargs=3,action='append',default=[],metavar=('AT','SYM','TICKS'))
    parser.add_argument('--pen',type=int,nargs=4,action='append',default=[],metavar=('AT','X','Y','TICKS'))
    parser.add_argument('--capture',type=int,action='append',default=[])
    parser.add_argument('--rest-ms',type=int,default=0)
    parser.add_argument('--resume',action='store_true')
    parser.add_argument('--files',type=Path,help='Copy an existing file overlay before a new launch')
    parser.add_argument('--expect-exit',action='store_true',help='Require a guest exit on the last tick')
    options = parser.parse_args()
    if not 0<options.slot<options.end:
        parser.error('Choose a checkpoint after launch and before the final tick')
    if options.files and options.resume:
        parser.error('Choose a fresh launch with files or resume a slot')
    run(options)
