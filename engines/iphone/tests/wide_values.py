#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
# Copyright (c) 2027 Wide Values contributors
"""Generate an unsigned ARMv7 UIKit guest. Look for ABYSS WIDE_VALUES PASS."""

import argparse

import es2_triangle as arm
from save_edges import capture
from save_files import constant, keep, record


UTF32LE = 0x1c000100  # kCFStringEncodingUTF32LE
POISON = 0xa5a5a5a5


def note(fmt, *args):
    arm.call('NSLog', constant('ABYSS WIDE_VALUES ' + fmt), *args)


def wide(text):
    # Darwin ARMv7 wchar_t is a 32-bit word, unlike NSString's UTF-16 units.
    return arm.data.put(*map(ord, text), 0)


def number(tag, text, base, value, consumed, errnum):
    src = wide(text)
    end = arm.slot(POISON)
    arm.call('__error')
    ptr = keep('errno pointer')
    arm.emit(0xe3a01011, 0xe5801000)  # seed *ptr = 17 before each conversion
    arm.call('wcstoul', src, end.addr, base)
    result = capture()
    arm.load(0, ptr)
    arm.emit(0xe5900000)  # snapshot *ptr before NSLog or any other host call
    err = capture()
    arm.load(0, end)
    arm.load(1, src)
    arm.emit(0xe0400001)  # sub r0,r0,r1 (exact byte distance)
    distance = capture()
    note(tag + ' value=%u endBytes=%u errno=%d', result, distance, err)
    arm.check(tag + ' value', result, value)
    arm.check(tag + ' end', distance, 4 * consumed)
    arm.check(tag + ' errno', err, errnum)


def scan(tag, fmt, matches, expected):
    outputs = [arm.slot(POISON) for _ in expected]
    # The first two pointers use r2,r3. Further pointers use [sp] and [sp+4].
    arm.call('swscanf', wide('水8'), wide(fmt), *(v.addr for v in outputs))
    result = capture()
    note(tag + ' matches=%d char=%x n=%d', result, outputs[0], outputs[1])
    arm.check(tag + ' matches', result, matches)
    for field, actual, wanted in zip(('char', 'n', 'digit', 'n2'), outputs, expected):
        arm.check(tag + ' ' + field, actual, wanted)


def convert(tag, string, start, length, capacity, units, expected):
    # A null destination requests the size. Guard both ends of each real
    # destination and compare all unused bytes, even a partial final word.
    used = arm.slot(POISON)
    if capacity is None:
        out = 0
    else:
        assert len(expected) <= capacity
        guard = b'\xa5' * 4
        initial = guard + b'\xa5' * capacity + guard
        storage, size = record(initial)
        reference, _ = record(guard + expected + initial[4 + len(expected):])
        out = storage + 4

    # Nine words. CFRange occupies r1 and r2. The shared call helper emits
    # the first eight words, leaving our fifth stack word at [sp+16] intact.
    arm.load(12, used.addr)
    arm.emit(0xe58dc010)  # str ip,[sp,#16]
    arm.call('CFStringGetBytes', string, start, length, UTF32LE, 0, 0, out, capacity or 0)
    result = capture()
    note(tag + ' units=%d bytes=%d', result, used)
    arm.check(tag + ' units', result, units)
    arm.check(tag + ' bytes', used, len(expected))
    if out:
        arm.call('memcmp', storage, reference, size)
        arm.check(tag + ' payload/guards', expected=0)


def guest(mode):
    arm.begin('launch')
    arm.emit(0xe24dd008)  # 16 + 8 bytes for stack arguments, keep SP aligned
    note('BEGIN')
    for name in ('__error', 'wcstoul', 'swscanf', 'CFStringGetBytes', 'memcmp'):
        arm.imports[name] = arm.Value(arm.functions.put(0))
        arm.nonzero('missing _' + name, arm.imports[name])

    number('PREFIX', '4096,LODBias=1', 10, 4096, 4, 17)
    number('OVERFLOW', '-4294967296,', 10, 0xffffffff, 11, 34)
    number('HEX_ZERO', ' \t-0,', 16, 0, 4, 17)
    scan('SCAN', '%lc%n', 1, (ord('水'), 1))
    scan('STACK', '%lc%n%u%n', 2, (ord('水'), 1, 8, 2))

    ab = constant('AB')
    convert('MEASURE', ab, 0, 2, None, 2, arm.words(65, 66))
    convert('SHORT', ab, 0, 2, 3, 0, b'')
    convert('ONE', ab, 0, 2, 4, 1, arm.words(65))
    convert('BOTH', ab, 0, 2, 8, 2, arm.words(65, 66))

    raw, size = record('X🦊\0A'.encode('utf-16le'))
    arm.msg(arm.host('NSString'), 'stringWithCharacters:length:', raw, size // 2)
    pair = keep('UTF-16 string')
    convert('PAIR', pair, 1, 4, 7, 2, arm.words(0x1f98a))
    convert('SPLIT', pair, 1, 1, 4, 0, b'')
    convert('EMBEDDED_NUL', pair, 1, 4, 12, 4, arm.words(0x1f98a, 0, 65))

    note('PASS')
    arm.branch('done')
    arm.label('fail')
    arm.emit(0xe1a02000)  # mov r2,r0. The failed stage is in r1.
    note('FAIL %s value=%x')
    arm.label('done')
    arm.emit(0xe28dd018, 0xe8bd8010)  # release 24 bytes, pop {r4,pc}

    # UIKit startup and branch fixups follow save_files.py (0BSD).
    delegate = arm.objc_class('WideValuesDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # save initial sp and align to 8 bytes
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
    arm.FIXTURES['wide'] = arm.Fixture('WideValues', 'Wide Values', 'widevalues', 'WIDE_VALUES')
    arm.LICENSE = ('Copyright (c) 2027 Wide Values contributors\n'
                   'Copyright (c) 2027 Save Edges contributors\n'
                   'Copyright (c) 2027 Save Files contributors\n' + arm.LICENSE)
    arm.guest = guest
    arm.build(args.output, 'wide')
