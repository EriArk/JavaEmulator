#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
"""Generate an unsigned ARMv7 save probe. Expect ABYSS SAVE FIRST PASS,
then ABYSS SAVE REOPEN PASS after a cold launch with the same sandbox.
"""

import argparse

import es2_triangle as arm


def constant(text):
    obj = arm.formats.put(0, 0x7c8, arm.string(text), len(text))
    arm.relocations[obj] = '___CFConstantStringClassReference'
    return obj


def note(tag):
    arm.call('NSLog', constant('ABYSS SAVE ' + tag))


def keep(stage):
    arm.nonzero(stage)
    value = arm.slot()
    arm.store(value)
    return value


def record(raw):
    # Align the next slot without writing padding into the file.
    return arm.data.add(raw + bytes(-len(raw) % 4)), len(raw)


def guest(mode):
    # The shorter record shares the prefix through NUL and ends in NUL.
    seed = record(b'SLOT\x00\x01\xff\x80' + bytes(range(24)))
    saved = record(b'SLOT\x00\x02\x00\xfe\x81\x10\xa5\x7f\x00')
    data = arm.host('NSData')
    arm.begin('launch')
    note('BEGIN')
    arm.call('NSHomeDirectory')
    home = keep('home')
    arm.msg(arm.host('NSFileManager'), 'defaultManager')
    manager = keep('manager')

    def path(name):
        arm.msg(home, 'stringByAppendingPathComponent:', constant(name))
        return keep(name)

    slot = path('Documents/SaveFiles.bin')

    def absent(name, target):
        arm.msg(manager, 'fileExistsAtPath:', target)
        arm.check(name, expected=0)

    def write(stage, target, payload, expected=1):
        arm.msg(data, 'dataWithBytes:length:', *payload)
        arm.nonzero(stage + ' data')
        arm.msg(arm.R0, 'writeToFile:atomically:', target, 1)
        arm.check(stage + ' write', expected=expected)

    def verify(stage, payload, handle=None):
        address, size = payload
        if handle is None:
            arm.msg(data, 'dataWithContentsOfFile:', slot)
        else:
            arm.msg(handle, 'readDataToEndOfFile')
        actual = keep(stage + ' read')
        arm.msg(actual, 'length')
        arm.check(stage + ' length', expected=size)
        arm.msg(actual, 'bytes')
        arm.nonzero(stage + ' buffer')
        arm.call('memcmp', arm.R0, address, size)
        arm.check(stage + ' bytes', expected=0)

    arm.msg(manager, 'fileExistsAtPath:', slot)
    arm.emit(0xe3500000)  # cmp r0,#0
    arm.branch('first', 0)
    note('REOPEN')
    verify('reopen', saved)
    note('REOPEN PASS')
    arm.branch('done')

    arm.label('first')
    note('FIRST')
    arm.msg(data, 'dataWithContentsOfFile:', slot)
    arm.check('unexpected save', expected=0)
    missing = path('Documents/SaveFiles.absent')
    # Only the mapped subdirectories of this guest home are writable in touchHLE.
    blocked = path('SaveFiles.blocked')
    absent('source exists', missing)
    absent('target exists', blocked)
    write('seed', slot, seed)
    verify('seed', seed)
    note('SEED OK')

    # A write in place would change what the already open handle reads.
    arm.msg(arm.host('NSFileHandle'), 'fileHandleForReadingAtPath:', slot)
    old = keep('open seed')
    write('replace', slot, saved)
    verify('old handle', seed, old)
    verify('replace', saved)
    note('REPLACE OK')

    arm.msg(slot, 'fileSystemRepresentation')
    name = keep('save path')
    arm.call('rename', name, name)
    arm.check('self rename', expected=0)
    verify('self', saved)
    note('RENAME_SELF OK')
    arm.msg(missing, 'fileSystemRepresentation')
    arm.nonzero('missing path')
    arm.call('rename', arm.R0, name)
    arm.check('missing rename', expected=0xffffffff)  # -1, errno is not modeled
    absent('source appeared', missing)
    verify('missing', saved)
    note('RENAME_MISSING OK')
    write('readonly', blocked, seed, expected=0)
    absent('target appeared', blocked)
    verify('readonly', saved)
    note('READONLY OK')
    note('FIRST PASS')
    arm.branch('done')

    arm.label('fail')
    arm.emit(0xe1a02000)  # mov r2,r0. The emitter left the stage in r1.
    note('FAIL %s value=%d')
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)  # undo begin(), pop {r4,pc}

    # Use the same UIKit entry ABI and branch fixups as es2_triangle.py (0BSD).
    delegate = arm.objc_class('SaveFilesDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # save initial sp, align stack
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
    arm.FIXTURES['save'] = arm.Fixture('SaveFiles', 'Save Files', 'savefiles', 'SAVE')
    arm.LICENSE = 'Copyright (c) 2027 Save Files contributors\n' + arm.LICENSE
    arm.guest = guest
    arm.build(args.output, 'save')
