#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
# Copyright (c) 2027 Audio Play contributors
"""Four independent unsigned UIKit ARMv7 audio fixtures for the local touchHLE host."""

import argparse
from math import pi, sin
import struct

import es2_triangle as arm
from save_files import constant, keep

RATE = 48000
BLOCK = 96                         # 2 ms, integral periods for all three pitches
AL_BLOCKS, AQ_BLOCKS = 83, 50
FRAMES = BLOCK * AQ_BLOCKS
CASES = ('ALBlank', 'ALTone', 'AQBlank', 'AQTone')
EQ, NE, LO, LS = 0, 1, 3, 9


def pcm(hz):
    return struct.pack('<96h', *(round(4096 * sin(2 * pi * hz * i / RATE))
                                 for i in range(BLOCK)))


def put(slot, value):
    arm.load(0, value)
    arm.store(slot)


def skip_if_zero(slot, label):
    arm.load(0, slot)
    arm.emit(0xe3500000)  # cmp r0,#0
    arm.branch(label, EQ)


def fill(dest, pattern, repeats, loop):
    # memcpy returns dest. All guest methods preserve r4 for this counter.
    arm.load(4, repeats)
    arm.load(0, dest)
    arm.label(loop)
    arm.call('memcpy', arm.R0, pattern, BLOCK * 2)
    arm.emit(0xe28000c0, 0xe2544001)  # add r0,r0,#192 / subs r4,r4,#1
    arm.branch(loop, NE)


def status(name, *args):
    arm.call(name, *args)
    arm.check(name, expected=0)


def al_ok(stage):
    arm.call('alGetError')
    arm.check(stage, expected=0)


class OpenAL:
    def __init__(self, tone, note):
        self.tone, self.note = tone, note
        self.sources = [arm.slot() for _ in range(3)]
        self.buffers = [arm.slot() for _ in range(3)]
        self.expected = arm.slot(0x1012)  # AL_PLAYING

    def setup(self):
        arm.call('alcOpenDevice', 0)
        self.device = keep('device')
        arm.call('alcCreateContext', self.device, 0)
        self.context = keep('context')
        arm.call('alcMakeContextCurrent', self.context)
        arm.check('make current')
        status('alcGetError', self.device)
        arm.call('alGenBuffers', 3, self.buffers[0].addr)
        arm.call('alGenSources', 3, self.sources[0].addr)
        al_ok('generate')
        size = BLOCK * 2 * AL_BLOCKS
        arm.call('malloc', size)
        scratch = keep('PCM')
        for i, hz in enumerate((1000, 500, 1500)):
            src, buf = self.sources[i], self.buffers[i]
            arm.nonzero('source', src)
            arm.nonzero('buffer', buf)
            pattern = arm.data.add(pcm(hz if self.tone else 0))
            fill(scratch, pattern, AL_BLOCKS, 'pcm%d' % i)
            arm.call('alBufferData', buf, 0x1101, scratch, size, RATE)  # MONO16
            arm.call('alSourcei', src, 0x1009, buf)  # AL_BUFFER
            arm.call('alSourcei', src, 0x1007, 1)    # AL_LOOPING
            al_ok('attach%d' % i)
        arm.call('free', scratch)
        # Prime the two controls silently. Once paused/stopped, restore gain
        # so an unintended restart will produce a distinguishable frequency.
        for src, action in zip(self.sources[1:], ('alSourcePause', 'alSourceStop')):
            arm.call('alSourcef', src, 0x100a, 0)
            arm.call('alSourcePlay', src)
            arm.call(action, src)
            arm.call('alSourcef', src, 0x100a, 0x3f800000)
            al_ok(action)
        self.play()

    def play(self):
        arm.call('alSourcePlay', self.sources[0])
        al_ok('play')
        put(self.expected, 0x1012)

    def pause(self):
        arm.call('alSourcePause', self.sources[0])
        al_ok('pause')
        put(self.expected, 0x1013)

    def inspect(self, playing, clock):
        states = [arm.slot() for _ in self.sources]
        offset = arm.slot()
        for src, state in zip(self.sources, states):
            arm.call('alGetSourcei', src, 0x1010, state.addr)  # AL_SOURCE_STATE
        arm.call('alGetSourcei', self.sources[0], 0x1025, offset.addr)
        al_ok('query')
        self.note('STATE t=%u play=%u main=%x hold=%x stop=%x offset=%u',
                  clock, playing, *states, offset)
        arm.check('main', states[0], self.expected)
        arm.check('hold', states[1], 0x1013)
        arm.check('stop', states[2], 0x1014)

    def close(self):
        arm.call('alSourceStopv', 3, self.sources[0].addr)
        arm.call('alDeleteSources', 3, self.sources[0].addr)
        arm.call('alDeleteBuffers', 3, self.buffers[0].addr)
        al_ok('cleanup')
        arm.call('alcMakeContextCurrent', 0)
        arm.check('clear context')
        arm.call('alcDestroyContext', self.context)
        status('alcGetError', self.device)
        arm.call('alcCloseDevice', self.device)
        arm.check('close device')


class AudioQueue:
    def __init__(self, tone, note):
        self.tone, self.note = tone, note
        self.queue, self.buf, self.count, self.last = [arm.slot() for _ in range(4)]
        self.ts = arm.data.add(bytes(64))

    def enqueue(self):
        # AudioTimeStamp has its f64 sample at +0 and flags/reserved at +56/+60.
        # Poison the outputs before each call. Add two stack words to begin()'s
        # four, then restore the normal frame before any failure branch.
        arm.call('memset', self.ts, 0xff, 64)
        arm.emit(0xe24dd008)
        for off, arg in ((16, 0), (20, self.ts)):
            arm.load(12, arg)
            arm.emit(0xe58dc000 | off)
        arm.call('AudioQueueEnqueueBufferWithParameters',
                 self.queue, self.buf, 0, 0, 0, 0, 0, 0)
        arm.emit(0xe28dd008)
        arm.check('enqueue', expected=0)
        arm.check('sample flags', arm.Value(self.ts + 56), 1)
        arm.check('sample reserved', arm.Value(self.ts + 60), 0)
        arm.call('lround', arm.Value(self.ts), arm.Value(self.ts + 4))
        arm.store(self.last)

    def setup(self):
        # The prepared engine dispatches NULL-run-loop requests on the main
        # run loop. Return the very buffer just consumed, with unchanged PCM.
        arm.branch('new_queue')
        arm.begin('refill')
        arm.movw(12, self.buf.addr)
        arm.emit(0xe58c2000, 0xe1a00001)  # str r2,[ip] / mov r0,r1
        arm.check('callback queue', expected=self.queue)
        arm.nonzero('callback buffer', self.buf)
        prior, step = arm.slot(), arm.slot()
        put(prior, self.last)
        self.enqueue()
        arm.load(0, self.count)
        arm.emit(0xe2800001)
        arm.store(self.count)
        arm.load(0, self.last)
        arm.load(1, prior)
        arm.emit(0xe1500001)  # cmp new,old
        arm.movw(1, arm.string('sample regression'), LO)
        arm.branch('fail', LO)
        arm.emit(0xe0400001)  # sub r0,r0,r1
        arm.store(step)
        arm.load(1, FRAMES)
        arm.emit(0xe1500001)
        arm.movw(1, arm.string('short step'), LO)
        arm.branch('fail', LO)
        arm.load(1, FRAMES + RATE // 4)
        arm.emit(0xe1500001)
        arm.branch('done', LS)  # no more than 250 ms excess
        self.note('GAP cb=%u sample=%u step=%u', self.count, self.last, step)
        arm.branch('done')

        arm.label('new_queue')
        fourcc = int.from_bytes(b'lpcm', 'big')
        fmt = arm.data.add(struct.pack('<d8I', RATE, fourcc, 12, 2, 1, 2, 1, 16, 0))
        pattern = arm.data.add(pcm(1000 if self.tone else 0))
        status('AudioQueueNewOutput', fmt, arm.labels['refill'], 0, 0, 0, 0, self.queue.addr)
        arm.nonzero('queue', self.queue)
        expected = arm.slot()
        arm.label('prime')
        status('AudioQueueAllocateBuffer', self.queue, 2 * FRAMES, self.buf.addr)
        arm.nonzero('buffer', self.buf)
        arm.emit(0xe5900000)  # capacity at +0
        arm.check('capacity', expected=2 * FRAMES)
        arm.load(0, self.buf)
        arm.load(1, 2 * FRAMES)
        arm.emit(0xe5801008, 0xe5900004)  # used at +8, data at +4
        arm.nonzero('data')
        fill(arm.R0, pattern, AQ_BLOCKS, 'copy_pcm')
        self.enqueue()
        arm.check('FIFO start', self.last, expected)
        self.note('PRIME sample=%u', self.last)
        arm.load(0, expected)
        arm.load(1, FRAMES)
        arm.emit(0xe0800001)
        arm.store(expected)
        arm.load(1, 3 * FRAMES)
        arm.emit(0xe1500001)
        arm.branch('prime', LO)
        self.play()

    def play(self):
        status('AudioQueueStart', self.queue, 0)

    def pause(self):
        status('AudioQueuePause', self.queue)

    def inspect(self, playing, clock):
        size, running = arm.slot(4), arm.slot()
        put(running, 0xffffffff)
        status('AudioQueueGetProperty', self.queue, int.from_bytes(b'aqrn', 'big'),
               running.addr, size.addr)
        self.note('STATE t=%u play=%u run=%u cb=%u sample=%u',
                  clock, playing, running, self.count, self.last)
        arm.check('running', running, playing)

    def close(self):
        status('AudioQueueStop', self.queue, 1)
        status('AudioQueueDispose', self.queue, 1)


def guest(case):
    tag = case[:2] + ' ' + case[2:].upper()
    tone = case.endswith('Tone')

    def note(fmt, *args):
        arm.call('NSLog', constant('ABYSS AUDIO ' + tag + ' ' + fmt), *args)

    audio = (OpenAL if case.startswith('AL') else AudioQueue)(tone, note)
    delegate, window, view, color, timer = [arm.slot() for _ in range(5)]
    playing, live, failed, clock = [arm.slot() for _ in range(4)]
    sec, usec, last_wall, wall_us, old_clock, ticks = [arm.slot() for _ in range(6)]

    def observe_time(next_label):
        # Two independent clocks in the Android port. No iOS lifecycle
        # callback is assumed when the host stops scheduling guest code.
        put(old_clock, clock)
        arm.call('mach_absolute_time')
        arm.emit(0xe1a00a20, 0xe1800601)  # lsr r0,#20 / orr r0,r0,r1,lsl #12
        arm.store(clock)
        arm.call('gettimeofday', sec.addr, 0)
        arm.emit(0xe3500000)
        arm.branch(next_label, NE)  # A clock error must not prevent cleanup.
        arm.load(0, sec)
        arm.load(1, 1000000)
        arm.emit(0xe0020190)  # mul r2,r0,r1
        arm.load(1, usec)
        arm.emit(0xe0820001)  # add r0,r2,r1 (microseconds modulo 2^32)
        arm.load(1, last_wall)
        arm.store(last_wall)
        arm.emit(0xe3510000)
        arm.branch(next_label, EQ)  # first observation
        arm.emit(0xe0400001)
        arm.store(wall_us)
        arm.load(1, 1500000)
        arm.emit(0xe1500001)
        arm.branch(next_label, LS)
        arm.load(0, clock)
        arm.load(1, old_clock)
        arm.emit(0xe0400001)
        arm.store(ticks)
        note('WALL_GAP us=%u ticks=%u play=%u', wall_us, ticks, playing)
        arm.label(next_label)

    def paint(name):
        arm.msg(arm.host('UIColor'), name + 'Color')
        arm.store(color)
        arm.msg(view, 'setBackgroundColor:', color)

    def guard():
        skip_if_zero(live, 'done')
        arm.load(0, failed)
        arm.emit(0xe3500000)
        arm.branch('done', NE)

    arm.begin('tap')
    guard()
    skip_if_zero(playing, 'resume')
    audio.pause()
    put(playing, 0)
    paint('orange')
    note('PAUSE')
    arm.branch('inspect')

    arm.label('resume')
    audio.play()
    put(playing, 1)
    paint('cyan' if tone else 'gray')
    note('RESUME')
    arm.branch('inspect')

    arm.begin('tick')
    guard()
    arm.label('inspect')
    observe_time('state')
    audio.inspect(playing, clock)
    arm.branch('done')

    screen = arm.objc_class('AudioPlayView', 'UIView', [
        ('touchesBegan:withEvent:', 'v16@0:4@8@12', 'tap')])
    arm.begin('launch')
    arm.store(delegate)
    note('BEGIN mono16 rate=48000 hz=%u', 1000 if tone else 0)
    bounds = [arm.slot() for _ in range(4)]
    arm.msg(arm.host('UIScreen'), 'mainScreen')
    arm.store(view)
    arm.call('objc_msgSend_stret', bounds[0].addr, view, arm.selector('bounds'))
    for target, cls in ((window, arm.host('UIWindow')), (view, screen)):
        arm.msg(cls, 'alloc')
        arm.msg(arm.R0, 'initWithFrame:', *bounds)
        arm.store(target)
    arm.msg(view, 'setOpaque:', 1)
    arm.msg(window, 'addSubview:', view)
    arm.msg(window, 'makeKeyAndVisible')
    arm.nonzero('view', view)
    arm.nonzero('window', window)
    audio.setup()
    put(live, 1)
    put(playing, 1)
    arm.msg(arm.host('NSTimer'), 'scheduledTimerWithTimeInterval:target:selector:userInfo:repeats:',
            0, 0x3fe00000, delegate, arm.selector('tick:'), 0, 1)  # double 0.5
    arm.nonzero('timer')
    arm.store(timer)
    paint('cyan' if tone else 'gray')
    note('READY')
    arm.branch('inspect')

    arm.begin('terminate')
    observe_time('exit')
    note('EXIT play=%u failed=%u', playing, failed)
    skip_if_zero(live, 'done')
    put(live, 0)
    arm.msg(timer, 'invalidate')
    audio.close()
    note('CLOSED failed=%u', failed)
    arm.branch('done')

    arm.label('fail')
    arm.emit(0xe1a02000)  # r1 contains stage, r2 contains observed value
    note('FAIL %s value=%x')
    put(failed, 1)
    paint('red')
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)  # release outgoing args and pop {r4,pc}

    cls = arm.objc_class('AudioPlayDelegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch'),
        ('tick:', 'v12@0:4@8', 'tick'),
        ('applicationWillTerminate:', 'v12@0:4@8', 'terminate')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # preserve initial sp and align it
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.call('NSStringFromClass', cls)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.call('exit', 0)
    for pc, label in arm.branches.items():
        delta = (arm.labels[label] - pc - 8) // 4
        index = pc - arm.text.base
        arm.text.raw[index:index + 3] = arm.words(delta & 0xffffff)[:3]


def build_fixture(output, name, emit_guest, extra_credit=''):
    # The larger RGB565 layout also fits the queue, PCM and status checks.
    fw = 'OpenAL' if name.startswith('AL') else 'AudioToolbox'
    image = arm.macho('rgb565', framework=fw, emit_guest=lambda _: emit_guest(name))
    fixture = arm.Fixture(name, name[:2] + ' ' + name[2:], 'audio' + name.lower() + 'v1', name)
    credits = 'Copyright (c) 2027 Audio Play contributors\n' + extra_credit + arm.LICENSE
    with open(output, 'xb') as target:
        arm.write_ipa(target, fixture, image, credits)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mode', required=True, choices=CASES)
    parser.add_argument('output', help='new IPA filename')
    args = parser.parse_args()
    build_fixture(args.output, args.mode, guest)
