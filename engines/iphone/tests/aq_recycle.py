#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
# Copyright (c) 2027 AQ Recycle contributors
"""Generate just AQRecycle.ipa, an unsigned, silent ARMv7 UIKit guest."""

import argparse
import struct

from audio_play import arm, build_fixture, constant, put, skip_if_zero, status, EQ, NE, LS

NAME = 'AQRecycle'
RATE, FRAMES = 48000, 4800
SIZE = FRAMES * 2
TOTAL = 800  # odd attempts prime only, even attempts also start and stop
BATCH = 16


def note(fmt, *args):
    arm.call('NSLog', constant('ABYSS AQ RECYCLE ' + fmt), *args)


def guest(case):
    assert case == NAME
    fmt = arm.data.add(struct.pack('<d8I', RATE, int.from_bytes(b'lpcm', 'big'),
                                   12, 2, 1, 2, 1, 16, 0))
    out, queue, buf, rc = [arm.slot() for _ in range(4)]
    running, size = arm.slot(), arm.slot()
    count, attempt, play, failed = [arm.slot() for _ in range(4)]
    window, label, delegate, timer, pool = [arm.slot() for _ in range(5)]
    shade, white, tapped, font = [arm.slot() for _ in range(4)]

    def check_running(expected):
        put(size, 4)
        put(running, 0xffffffff)
        status('AudioQueueGetProperty', queue, int.from_bytes(b'aqrn', 'big'),
               running.addr, size.addr)
        arm.check('IsRunning', running, expected)

    def show(text, color):
        arm.msg(arm.host('UIColor'), color + 'Color')
        arm.store(shade)
        put(tapped, 0)
        arm.msg(label, 'setBackgroundColor:', shade)
        arm.msg(label, 'setText:', constant(text))

    def cancel():
        # The run loop owns the scheduled timer. Drop the weak slot immediately.
        arm.msg(timer, 'invalidate')
        put(timer, 0)

    # No refill. A callback must never touch a queue or buffer being retired.
    arm.label('returned')
    arm.emit(0xe12fff1e)  # bx lr

    arm.begin('tick')
    skip_if_zero(timer, 'done')
    arm.label('next')
    arm.load(0, count)
    arm.emit(0xe2001001, 0xe2800001)  # and r1,r0,#1 / add r0,r0,#1
    arm.store(attempt)
    arm.emit(0xe1a00001)  # mov r0,r1
    arm.store(play)
    # Only a successful NewOutput transfers ownership. Poison both outputs
    # with NULL so stale addresses cannot satisfy the checks on a later pass.
    put(out, 0)
    status('AudioQueueNewOutput', fmt, arm.labels['returned'], 0, 0, 0, 0, out.addr)
    arm.nonzero('queue', out)
    arm.store(queue)
    put(out, 0)
    put(buf, 0)
    status('AudioQueueAllocateBuffer', queue, SIZE, buf.addr)
    arm.nonzero('buffer', buf)
    arm.emit(0xe5900000)  # capacity
    arm.check('capacity', expected=SIZE)
    arm.load(0, buf)
    arm.load(1, SIZE)
    arm.emit(0xe5801008, 0xe5900004)  # used at +8, data at +4
    arm.nonzero('PCM')
    arm.call('memset', arm.R0, 0, SIZE)
    status('AudioQueueEnqueueBuffer', queue, buf, 0, 0)
    # The lab implementation generates the source here and requires NULL out.
    status('AudioQueuePrime', queue, FRAMES, 0)
    skip_if_zero(play, 'dispose')
    status('AudioQueueStart', queue, 0)
    check_running(1)
    status('AudioQueueStop', queue, 1)
    check_running(0)

    arm.label('dispose')
    # Dispose owns the PCM and buffer. Never free or inspect either afterwards.
    # Clear the handle even on a disposal error to prevent a second attempt.
    arm.call('AudioQueueDispose', queue, 1)
    arm.store(rc)
    put(queue, 0)
    put(buf, 0)
    arm.check('AudioQueueDispose', rc, 0)
    skip_if_zero(failed, 'success')
    arm.branch('failure_screen')

    arm.label('success')
    put(count, attempt)
    arm.emit(0xe20010ff, 0xe3510002)  # (count & 255) <= 2
    arm.branch('marker', LS)
    arm.branch('advance')
    arm.label('marker')
    note('OK disposed=%u play=%u', count, play)
    arm.label('advance')
    arm.load(0, count)
    arm.load(1, TOTAL)
    arm.emit(0xe1500001)
    arm.branch('pass', EQ)
    arm.emit(0xe3100000 | (BATCH - 1))  # tst r0,#15
    arm.branch('next', NE)
    arm.branch('done')  # yield to UIKit between batches, no live queue

    arm.label('pass')
    cancel()
    show('PASS 800', 'green')
    note('PASS disposed=%u primeOnly=400 startStop=400', count)
    arm.branch('done')

    arm.label('fail')
    # arm.check/nonzero leave the stage in r1 and the observed word in r0.
    arm.emit(0xe1a02000)  # mov r2,r0
    arm.load(3, attempt)
    note('FAIL %s value=%d attempt=%u')
    put(failed, 1)
    skip_if_zero(queue, 'failure_screen')
    arm.branch('dispose')
    arm.label('failure_screen')
    cancel()
    show('FAIL', 'red')
    arm.branch('done')

    arm.begin('tap')
    arm.load(0, tapped)
    arm.emit(0xe2200001)  # eor r0,r0,#1
    arm.store(tapped)
    note('TAP disposed=%u failed=%u white=%u', count, failed, tapped)
    skip_if_zero(tapped, 'restore')
    arm.msg(label, 'setBackgroundColor:', white)
    arm.branch('done')
    arm.label('restore')
    arm.msg(label, 'setBackgroundColor:', shade)
    arm.branch('done')

    screen = arm.objc_class('AQRecycleLabel', 'UILabel', [
        ('touchesBegan:withEvent:', 'v16@0:4@8@12', 'tap')])
    arm.begin('launch')
    arm.store(delegate)
    bounds = [arm.slot() for _ in range(4)]
    arm.msg(arm.host('UIScreen'), 'mainScreen')
    arm.store(out)
    arm.call('objc_msgSend_stret', bounds[0].addr, out, arm.selector('bounds'))
    for slot, cls, stage in ((window, arm.host('UIWindow'), 'window'), (label, screen, 'label')):
        arm.msg(cls, 'alloc')
        arm.msg(arm.R0, 'initWithFrame:', *bounds)
        arm.nonzero(stage)
        arm.store(slot)
    arm.msg(arm.host('UIColor'), 'whiteColor')
    arm.store(white)
    arm.msg(arm.host('UIFont'), 'boldSystemFontOfSize:', 0x42000000)  # 32 pt
    arm.store(font)
    arm.msg(label, 'setFont:', font)
    arm.msg(label, 'setTextAlignment:', 1)
    arm.msg(label, 'setUserInteractionEnabled:', 1)
    show('RUNNING', 'orange')
    arm.msg(window, 'addSubview:', label)
    arm.msg(label, 'release')  # the window now retains the label
    arm.msg(window, 'makeKeyAndVisible')
    note('BEGIN pairs=400 frames=4800 rate=48000')
    arm.msg(arm.host('NSTimer'), 'scheduledTimerWithTimeInterval:target:selector:userInfo:repeats:',
            0, 0x3f900000, delegate, arm.selector('tick:'), 0, 1)  # 1/64 s
    arm.nonzero('timer')
    arm.store(timer)
    arm.branch('done')

    arm.begin('terminate')
    # The main run loop handles exit between batches, also on early exit.
    skip_if_zero(timer, 'close')
    cancel()
    arm.label('close')
    arm.msg(window, 'release')
    put(window, 0)
    put(label, 0)
    note('EXIT disposed=%u failed=%u', count, failed)
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)  # undo begin() and return

    cls = arm.objc_class('AQRecycleDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch'),
        ('tick:', 'v12@0:4@8', 'tick'),
        ('applicationWillTerminate:', 'v12@0:4@8', 'terminate')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # preserve initial stack, align sp
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.store(pool)
    arm.call('NSStringFromClass', cls)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.msg(pool, 'drain')
    arm.call('exit', 0)
    for pc, target in arm.branches.items():
        delta = (arm.labels[target] - pc - 8) // 4
        i = pc - arm.text.base
        arm.text.raw[i:i+3] = arm.words(delta & 0xffffff)[:3]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', help='new IPA filename')
    args = parser.parse_args()
    build_fixture(args.output, NAME, guest, 'Copyright (c) 2027 AQ Recycle contributors\n')
