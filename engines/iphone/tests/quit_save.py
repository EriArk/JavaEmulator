#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
"""Build an unsigned ARMv7 UIKit quit probe. Exit at FIRST READY at 100%
speed, then cold-start the same sandbox and look for ABYSS QUIT PASS.
"""

import argparse

import es2_triangle as arm
from save_files import constant, keep, record


# Darwin flags in touchHLE's libc/posix_io.rs.
WRONLY, CREAT, TRUNC, EXCL = 0x001, 0x200, 0x400, 0x800
PATH = 'Documents/QuitSave.bin'
FIRST = b'Start\x00QuitSave pending\n'
FINAL = b'QuitSave\x00done\xff\n'


def note(message):
    arm.call('NSLog', constant('ABYSS QUIT ' + message))


def save_path():
    # Each delegate callback has its own autorelease pool.
    arm.call('NSHomeDirectory')
    arm.nonzero('home')
    arm.msg(arm.R0, 'stringByAppendingPathComponent:', constant(PATH))
    return keep('path')


def write_record(path, payload, first):
    stage = 'seed' if first else 'final'
    arm.msg(path, 'fileSystemRepresentation')
    arm.nonzero(stage + ' filename')
    if first:
        arm.call('open', arm.R0, WRONLY | CREAT | EXCL, 0o600)
    else:
        arm.call('open', arm.R0, WRONLY | TRUNC)
    arm.emit(0xe3500000)  # cmp r0,#0
    arm.movw(1, arm.string(stage + ' open'), 11)
    arm.branch('fail', 11)  # blt, including fd -1
    fd = arm.slot()
    arm.store(fd)
    if not first:
        note('TRUNCATED')
        arm.call('usleep', 650_000)
    arm.call('write', fd, *payload)
    written = arm.slot()
    arm.store(written)  # Close even after a short write.
    arm.call('close', fd)
    arm.check(stage + ' close', expected=0)
    arm.check(stage + ' write', written, payload[1])


def verify(path, payload, stage):
    address, length = payload
    arm.msg(arm.host('NSData'), 'dataWithContentsOfFile:', path)
    actual = keep(stage + ' read')
    arm.msg(actual, 'length')
    arm.check(stage + ' length', expected=length)
    arm.msg(actual, 'bytes')
    arm.nonzero(stage + ' buffer')
    arm.call('memcmp', arm.R0, address, length)
    arm.check(stage + ' bytes', expected=0)


def guest(mode):
    seed, final = record(FIRST), record(FINAL)
    armed = arm.slot()

    arm.begin('launch')
    path = save_path()
    arm.msg(arm.host('NSFileManager'), 'defaultManager')
    arm.nonzero('manager')
    arm.msg(arm.R0, 'fileExistsAtPath:', path)
    arm.emit(0xe3500000)
    arm.branch('first', 0)
    # An empty or stale save is evidence of failure. Never repair it on launch.
    verify(path, final, 'reopen')
    note('PASS')
    arm.branch('done')

    arm.label('first')
    write_record(path, seed, first=True)
    verify(path, seed, 'seed')
    arm.load(0, 1)
    arm.store(armed)
    note('FIRST READY')
    arm.branch('done')

    arm.begin('terminate')
    arm.load(0, armed)
    arm.emit(0xe3500000)
    arm.branch('quick', 0)
    arm.load(0, 0)
    arm.store(armed)
    note('TERMINATE')
    arm.call('sleep', 2)
    arm.call('usleep', 50_000)
    write_record(save_path(), final, first=False)
    note('CLOSED IDLE')
    arm.call('sleep', 10)
    note('FAIL idle returned')
    arm.branch('done')

    arm.label('quick')
    note('QUICK EXIT')
    arm.branch('done')
    arm.label('fail')
    arm.emit(0xe1a02000)  # mov r2,r0, preserving the stage in r1
    note('FAIL %s value=%d')
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)  # undo begin(), pop {r4,pc}

    delegate = arm.objc_class('QuitSaveDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch'),
        ('applicationWillTerminate:', 'v12@0:4@8', 'terminate')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # preserve the entry stack and align sp
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.call('NSStringFromClass', delegate)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.call('exit', 0)
    for pc, target in arm.branches.items():
        offset = pc - arm.text.base
        delta = (arm.labels[target] - pc - 8) // 4
        arm.text.raw[offset:offset + 3] = arm.words(delta & 0xffffff)[:3]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', help='destination IPA filename')
    args = parser.parse_args()
    arm.FIXTURES['quit'] = arm.Fixture('QuitSave', 'Quit Save', 'quitsave67v1', 'QUIT')
    arm.LICENSE = 'Copyright (c) 2027 Quit Save contributors\n' + arm.LICENSE
    arm.guest = guest
    arm.build(args.output, 'quit')
