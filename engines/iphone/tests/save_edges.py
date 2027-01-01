#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
# Copyright (c) 2027 Save Edges contributors
"""Emit an unsigned ARMv7 UIKit file probe. Read ABYSS SAVE_EDGES at launch.

Use a fresh synthetic sandbox on a runtime implementing Darwin strerror(66).
For older debug cores that panic on 66, --skip-strerror omits that one test.
"""

import argparse
from typing import NamedTuple

import es2_triangle as arm
from save_files import constant, keep, record


ENOTEMPTY = 66  # Darwin, independent of the machine generating the IPA.


class Record(NamedTuple):
    address: int
    length: int
    data: arm.Value


def note(fmt, *args):
    arm.call('NSLog', constant('ABYSS SAVE_EDGES ' + fmt), *args)


def capture():
    value = arm.slot()
    arm.store(value)
    return value


def report(tag, **checks):
    """Print the observations and keep a sticky mismatch bit in saved r4."""
    fields = ' '.join(key + '=%d' for key in checks)
    note(tag + ' ' + fields, *(actual for actual, _ in checks.values()))
    for actual, expected in checks.values():
        arm.load(0, actual)
        arm.load(1, expected & 0xffffffff)
        arm.emit(0xe1500001)  # cmp r0,r1
        arm.movw(4, 1, 1)  # movwne r4,#1


def matches(expected):
    """Compare the NSData in r0 with the original bytes, including embedded NUL."""
    arm.load(1, expected.address)
    arm.load(2, expected.length)
    arm.branches[arm.emit(0xeb000000)] = 'compare'  # bl compare
    return capture()


def compare_routine():
    # r0 = NSData (possibly nil), r1 = bytes, r2 = exact nonzero length.
    # Preserve r4 across the call and keep SP aligned for nested host calls.
    arm.label('compare')
    arm.emit(0xe92d4070, 0xe1a04000, 0xe1a05001, 0xe1a06002)  # save r4-r6,lr and args
    arm.msg(arm.R0, 'length')  # nil gives 0
    arm.emit(0xe1500006)  # cmp r0,r6
    arm.branch('different', 1)
    arm.emit(0xe1a00004)  # mov r0,r4
    arm.msg(arm.R0, 'bytes')
    arm.emit(0xe3500000)
    arm.branch('different', 0)
    arm.emit(0xe1a01005, 0xe1a02006)  # mov r1,r5 / mov r2,r6
    arm.call('memcmp')
    arm.emit(0xe3500000)
    arm.branch('different', 1)
    arm.movw(0, 1)
    arm.emit(0xe8bd8070)  # pop {r4-r6,pc}
    arm.label('different')
    arm.movw(0, 0)
    arm.emit(0xe8bd8070)


def guest(with_strerror):
    arm.begin('launch')
    arm.movw(4, 0)
    note('BEGIN')
    for symbol in ('rename', 'rmdir', '__error', 'unlink', 'memcmp'):
        arm.imports[symbol] = arm.Value(arm.functions.put(0))
        arm.nonzero('missing _' + symbol, arm.imports[symbol])
    arm.call('NSHomeDirectory')
    home = keep('home')
    arm.msg(arm.host('NSFileManager'), 'defaultManager')
    manager = keep('manager')
    data = arm.host('NSData')

    def path(parent, suffix):
        # Literal concatenation keeps the final "/." and the absent component.
        arm.msg(parent, 'stringByAppendingString:', constant('/' + suffix))
        return keep(suffix)

    def native(name):
        arm.msg(name, 'fileSystemRepresentation')
        return keep('path bytes')

    def absent(name, stage):
        arm.msg(manager, 'fileExistsAtPath:', name)
        arm.check(stage, expected=0)

    def mkdir(name, stage):
        arm.msg(manager, 'createDirectoryAtPath:attributes:', name, 0)
        arm.check(stage)
        return name

    def payload(raw):
        ptr, length = record(raw)
        arm.msg(data, 'dataWithBytes:length:', ptr, length)
        return Record(ptr, length, keep('record'))

    def contents(name, expected):
        arm.msg(data, 'dataWithContentsOfFile:', name)
        return matches(expected)

    def seed(name, value, stage):
        arm.msg(value.data, 'writeToFile:atomically:', name, 0)
        arm.check(stage + ' write')
        arm.check(stage + ' read', contents(name, value))
        return name

    # No reads, overwrites or cleanup of an earlier run's records. All paths
    # except the one literal Documents case descend from a new tmp directory.
    colon = path(home, 'Documents/save-12:30')
    root = path(home, 'tmp/SaveEdges')
    absent(colon, 'occupied Documents target')
    absent(root, 'occupied scratch')
    mkdir(root, 'scratch mkdir')
    old = payload(b'SE\x00\x80old\xff\x13\x00')
    new = payload(b'SE\x00\xffN\x00')

    # First create atomically. A conventional write to an unsupported host
    # filename can panic in this runtime. Never use it to seed the colon name.
    arm.msg(old.data, 'writeToFile:atomically:', colon, 1)
    created = capture()
    initial = contents(colon, old)
    report('ATOMIC_CREATE', ok=(created, 1), bytes=(initial, 1))
    arm.load(0, created)
    arm.emit(0xe3500001)  # cmp r0,#1
    arm.branch('after_atomic', 1)
    arm.load(0, initial)
    arm.emit(0xe3500001)
    arm.branch('clean_atomic', 1)
    arm.msg(arm.host('NSFileHandle'), 'fileHandleForReadingAtPath:', colon)
    handle = capture()
    arm.msg(new.data, 'writeToFile:atomically:', colon, 1)
    written = capture()
    arm.msg(handle, 'readDataToEndOfFile')
    held = matches(old)
    report('ATOMIC_REPLACE', ok=(written, 1), old_fd=(held, 1),
           bytes=(contents(colon, new), 1))
    arm.label('clean_atomic')
    arm.call('unlink', native(colon))
    cleanup = capture()
    arm.msg(manager, 'fileExistsAtPath:', colon)
    report('CLEAN_COLON', rc=(cleanup, 0), exists=(capture(), 0))
    arm.label('after_atomic')

    def rename(tag, src, dst, replace):
        source = seed(path(root, src), new, src)
        target = path(root, dst)
        if replace:
            seed(target, old, dst)
        else:
            absent(target, dst)
        arm.call('rename', native(source), native(target))
        rc = capture()
        arm.msg(manager, 'fileExistsAtPath:', source)
        report(tag, rc=(rc, 0), source_exists=(capture(), 0),
               bytes=(contents(target, new), 1))

    rename('RENAME_COLON', 'draft', 'save-12:30', False)
    rename('RENAME_REPLACE', 'posix-a', 'posix-b', True)

    def invalid_rmdir(tag, parent, raw):
        slot = mkdir(path(parent, 'slot'), tag + ' mkdir')
        arm.call('rmdir', native(path(parent, raw)))
        rc = capture()
        is_dir = arm.slot()  # BOOL* initially false, high bytes zero
        arm.msg(manager, 'fileExistsAtPath:isDirectory:', slot, is_dir.addr)
        report(tag, rc=(rc, -1), exists=(capture(), 1), directory=(is_dir, 1))

    # Distinct parents let the second check run even if the first erased slot.
    dot = mkdir(path(root, 'dot'), 'dot mkdir')
    invalid_rmdir('RMDIR_DOT', dot, 'slot/.')
    absent(path(root, 'missing'), 'unexpected missing component')
    invalid_rmdir('RMDIR_MISSING', root, 'missing/../slot')

    full = mkdir(path(root, 'full'), 'full mkdir')
    child = seed(path(full, 'child'), old, 'child')
    full_name = native(full)
    arm.call('__error')  # Mach-O symbol ___error, int * for this guest thread
    errno_ptr = keep('errno pointer')
    arm.emit(0xe3a01000, 0xe5801000)  # mov r1,#0 / str r1,[r0]
    arm.call('rmdir', full_name)
    rc = capture()
    arm.load(0, errno_ptr)
    arm.emit(0xe5900000)  # ldr r0,[r0] before any further host call
    errnum = capture()
    report('RMDIR_FULL', rc=(rc, -1), errno=(errnum, ENOTEMPTY),
           child=(contents(child, old), 1))

    # Do not let an erroneous Foundation overwrite seed the POSIX case.
    source = seed(path(root, 'move-a'), new, 'move-a')
    target = seed(path(root, 'move-b'), old, 'move-b')
    error = arm.slot()  # NSError *error = nil
    note('MOVE_EXISTING BEGIN')
    # r0=self, r1=_cmd, r2=source, r3=target, [sp]=&error.
    arm.msg(manager, 'moveItemAtPath:toPath:error:', source, target, error.addr)
    moved = capture()
    arm.msg(error, 'isKindOfClass:', arm.host('NSError'))  # nil returns NO
    report('MOVE_EXISTING', ok=(moved, 0), NSError=(capture(), 1),
           source=(contents(source, new), 1), target=(contents(target, old), 1))

    if with_strerror:
        # Gate the call on the exact observed failure. Never pass an unknown
        # error number to the lab's partial strerror table.
        arm.check('nonempty rc', rc, 0xffffffff)
        arm.check('nonempty errno', errnum, ENOTEMPTY)
        arm.imports['strerror'] = arm.Value(arm.functions.put(0))
        arm.nonzero('missing _strerror', arm.imports['strerror'])
        note('STRERROR BEGIN')
        arm.call('strerror', errnum)
        arm.nonzero('strerror(66)')
        note('STRERROR nonnull=1')
    else:
        note('STRERROR SKIP')
    arm.emit(0xe3540000)  # cmp r4,#0
    arm.branch('mismatch', 1)
    note('PASS' if with_strerror else 'INCOMPLETE strerror skipped')
    arm.branch('done')
    arm.label('mismatch')
    note('FAIL mismatch')
    arm.branch('done')
    arm.label('fail')
    arm.emit(0xe1a02000)  # mov r2,r0, r1 holds the stage string
    note('FAIL %s value=%d')
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)  # release four outgoing words, pop {r4,pc}
    compare_routine()

    # UIKit entry and ARM branch fixups adapted from save_files.py (0BSD).
    delegate = arm.objc_class('SaveEdgesDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # preserve initial sp and align to 8 bytes
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.call('NSStringFromClass', delegate)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.call('exit', 0)
    for pc, name in arm.branches.items():
        offset = pc - arm.text.base
        delta = (arm.labels[name] - pc - 8) // 4
        arm.text.raw[offset:offset + 3] = arm.words(delta & 0xffffff)[:3]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--skip-strerror', action='store_true',
                        help='incomplete diagnostic only for cores lacking strerror(66)')
    parser.add_argument('output', help='destination IPA filename')
    args = parser.parse_args()
    suffix = 'Partial' if args.skip_strerror else ''
    name = 'SaveEdges' + suffix
    title = 'Save Edges' + (' Partial' if suffix else '')
    # The existing writer reserves a larger __TEXT only under this key.
    # Override the fixture and guest in this CLI process, never emit GL code.
    layout = 'rgb565'
    arm.FIXTURES[layout] = arm.Fixture(name, title, name.lower(), 'SAVE_EDGES')
    arm.LICENSE = ('Copyright (c) 2027 Save Edges contributors\n'
                   'Copyright (c) 2027 Save Files contributors\n' + arm.LICENSE)
    arm.guest = lambda mode: guest(not args.skip_strerror)
    arm.build(args.output, layout)
