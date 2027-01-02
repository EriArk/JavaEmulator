#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
# Copyright (c) 2027 Detach contributors
"""Generate Detach.ipa, an unsigned ARMv7 UIKit probe for touchHLE.

Joining a live detached worker should return EINVAL. A repeated detach is
unspecified on iOS. Its EINVAL here checks touchHLE's own detached-state policy.
"""

import argparse

import es2_triangle as arm
from audio_play import EQ, NE, put, status
from save_edges import capture
from save_files import constant, keep

EINVAL = 22
SENTINEL = 0x51a7


def poll(name, slot):
    """Leave the observed word in r0, or zero after 200 sleeps of 5 ms."""
    arm.movw(4, 200)
    arm.label(name)
    arm.call('usleep', 5000)
    arm.load(0, slot)
    arm.emit(0xe3500000)  # cmp r0,#0
    arm.branch(name + '_done', NE)
    arm.emit(0xe2544001)  # subs r4,r4,#1
    arm.branch(name, NE)
    arm.label(name + '_done')


def guest(mode):
    release, result = arm.slot(), arm.slot()
    arm.begin('worker')
    arm.call('pthread_self')
    ready = capture()
    # A host that accepts the join will block main. Exit independently so
    # that main can still report the bad join and run the control.
    poll('gate', release)
    arm.emit(0xe3500000)
    arm.movw(0, 2, EQ)  # 1 = released by main, 2 = timed out
    finished = capture()
    arm.movw(0, 0)
    arm.emit(0xe28dd010, 0xe8bd8010)  # undo begin(), pop {r4,pc}

    arm.label('control')
    arm.movw(0, SENTINEL)
    arm.emit(0xe12fff1e)  # bx lr

    arm.begin('launch')
    bounds = [arm.slot() for _ in range(4)]
    arm.msg(arm.host('UIScreen'), 'mainScreen')
    screen = keep('screen')
    arm.call('objc_msgSend_stret', bounds[0].addr, screen, arm.selector('bounds'))
    window, label = arm.slot(), arm.slot()
    for target, cls in ((window, 'UIWindow'), (label, 'UILabel')):
        arm.msg(arm.host(cls), 'alloc')
        arm.msg(arm.R0, 'initWithFrame:', *bounds)
        arm.nonzero(cls)
        arm.store(target)
    arm.msg(arm.host('UIFont'), 'boldSystemFontOfSize:', 0x42000000)  # 32 pt
    arm.msg(label, 'setFont:', capture())
    arm.msg(label, 'setTextAlignment:', 1)
    arm.msg(window, 'addSubview:', label)
    arm.msg(label, 'release')
    arm.msg(window, 'makeKeyAndVisible')

    def show(verdict, color):
        arm.msg(arm.host('UIColor'), color + 'Color')
        arm.msg(label, 'setBackgroundColor:', capture())
        arm.msg(label, 'setText:', constant('Detach ' + verdict))

    arm.call('pthread_self')
    main = keep('main')

    def create(entry):
        handle = arm.slot()
        status('pthread_create', handle.addr, 0, arm.labels[entry], 0)
        arm.nonzero(entry, handle)
        arm.call('pthread_equal', main, handle)
        arm.check(entry + ' is main', expected=0)
        return handle

    worker = create('worker')
    poll('start_wait', ready)
    arm.nonzero('worker ready')
    arm.call('pthread_equal', arm.R0, worker)
    arm.nonzero('worker self')
    arm.check('early exit', finished, 0)
    arm.call('pthread_detach', worker)
    first = capture()
    arm.check('detach', first, 0)
    arm.call('pthread_detach', worker)
    repeat = capture()
    arm.call('pthread_join', worker, 0)
    joined = capture()
    put(release, 1)
    poll('finish_wait', finished)
    gate = capture()

    control = create('control')
    arm.call('pthread_join', control, result.addr)
    clean = capture()
    arm.call('NSLog', constant('ABYSS DETACH first=%d repeat=%d join=%d gate=%d control=%d value=%x'),
             first, repeat, joined, gate, clean, result)
    arm.check('join', joined, EINVAL)
    arm.check('gate', gate, 1)
    arm.check('control join', clean, 0)
    arm.check('sentinel', result, SENTINEL)
    arm.check('repeat policy', repeat, EINVAL)
    arm.call('NSLog', constant('ABYSS DETACH PASS'))
    show('PASS', 'green')
    arm.branch('done')

    arm.label('fail')
    arm.emit(0xe1a02000)  # r1 holds the stage, r2 gets the observed value
    arm.call('NSLog', constant('ABYSS DETACH FAIL %s=%d'))
    put(release, 1)
    show('FAIL', 'red')
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)

    delegate = arm.objc_class('DetachDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # preserve initial sp and align it
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.call('NSStringFromClass', delegate)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.call('exit', 0)
    for pc, target in arm.branches.items():
        i = pc - arm.text.base
        delta = (arm.labels[target] - pc - 8) // 4
        arm.text.raw[i:i + 3] = arm.words(delta & 0xffffff)[:3]


def build(output):
    fixture = arm.Fixture('Detach', 'Detach', 'detach', 'DETACH')
    credits = ('Copyright (c) 2027 Detach contributors\n'
               'Copyright (c) 2027 Audio Play contributors\n'
               'Copyright (c) 2027 Save Edges contributors\n' + arm.LICENSE)
    image = arm.macho(emit_guest=guest)
    with open(output, 'xb') as target:
        arm.write_ipa(target, fixture, image, credits)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', help='new IPA filename')
    build(parser.parse_args().output)
