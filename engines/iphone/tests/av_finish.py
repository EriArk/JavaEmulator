#!/usr/bin/env python3
# SPDX-License-Identifier: 0BSD
# Copyright (c) 2027 AV Finish contributors
"""Generate an unsigned ARMv7 AVAudioPlayer delegate probe.

    python3 -B av_finish.py AVFinish.ipa
    python3 -B av_finish.py --delayed AVDelayed.ipa

Launch at normal speed and watch ABYSS AV FINISH. RC 16 should time out
on play 1. Expect two FINISH lines, PAUSE, STOP and PASS on a fixed host.

For ABYSS AV DELAYED, expect two finishes across a stalled restart (the
first may occur inside play), then one 65..174 ms finish after a stalled
seek, followed by quiet pause and stop checks. Run without host pauses.
"""

import argparse
import io
import wave

from audio_play import EQ, LO, LS, arm, put, skip_if_zero
from save_files import constant, keep, record

FIRST, REPLAY, QUIET, PAUSED, STOPPED = range(1, 6)
STALL, REPLAY_QUIET, SEEK = range(6, 9)
RESTART_MS, UNDERRUN_MS = 450, 500
CLIP_MS, SLACK_MS = 110, 45
REPLAY_MIN_MS = 2 * CLIP_MS - SLACK_MS
QUIET_MS, TIMEOUT_MS = 350, 3000


def silence():
    # Unsigned mono PCM fits inline with the guest slots in 1 KiB of __data.
    out = io.BytesIO()
    with wave.open(out, 'wb') as wav:
        wav.setparams((1, 1, 8000, 0, 'NONE', 'not compressed'))
        wav.writeframes(b'\x80' * (8 * CLIP_MS))
    return out.getvalue()


def guest(mode, *, delayed=False):
    title = 'AV Delayed' if delayed else 'AV Finish'
    loops, callbacks = (2, 3) if delayed else (1, 2)

    def note(fmt, *args):
        arm.call('NSLog', constant('ABYSS ' + title.upper() + ' ' + fmt), *args)

    delegate, player, error, timer = [arm.slot() for _ in range(4)]
    window, label, shade = [arm.slot() for _ in range(3)]
    phase, count, start, elapsed, success, playing = [arm.slot() for _ in range(6)]

    def show(text, color):
        arm.msg(arm.host('UIColor'), color + 'Color')
        arm.store(shade)
        arm.msg(label, 'setBackgroundColor:', shade)
        arm.msg(label, 'setText:', constant(text))

    def clock():
        # The lab's mach timebase is 1:1 ns. Keep bits 10..41 of r1:r0
        # for wrap-safe subtraction over an interval of up to 73 minutes.
        arm.call('mach_absolute_time')
        arm.emit(0xe1a00520, 0xe1800b01)  # lsr r0,#10 / orr r0,r0,r1,lsl #22

    def enter(state):
        clock()
        arm.store(start)
        put(phase, state)

    def measure():
        clock()
        arm.load(1, start)
        arm.emit(0xe0403001)  # sub r3,r0,r1
        arm.load(1, (1 << 42) // 1000000)
        arm.emit(0xe0802193)  # umull r2,r0,r3,r1: high word in milliseconds
        arm.store(elapsed)

    def compare(value, limit):
        arm.load(0, value)
        arm.load(1, limit)
        arm.emit(0xe1500001)

    def at_least(ms, stage):
        compare(elapsed, ms)
        arm.movw(1, arm.string(stage), LO)
        arm.branch('fail', LO)

    def stall(ms):
        # Stay on the main guest stack. No run-loop turn or player query.
        enter(STALL)
        arm.call('usleep', ms * 1000)
        skip_if_zero(timer, 'done')
        measure()
        at_least(ms - SLACK_MS, 'short stall')
        note('STALL requested_ms=%u elapsed_ms=%u callbacks=%u', ms, elapsed, count)

    def play():
        arm.msg(player, 'play')
        arm.check('play')
        skip_if_zero(timer, 'done')  # a synchronous callback already failed
        arm.msg(player, 'isPlaying')
        arm.check('play state')

    def properties(loops):
        arm.msg(player, 'delegate')
        arm.check('delegate', expected=delegate)
        arm.msg(player, 'numberOfLoops')
        arm.check('numberOfLoops', expected=loops)

    def cancel():
        put(phase, 0)  # even a late first callback must never start a replay
        arm.msg(timer, 'invalidate')
        put(timer, 0)

    # As in AQRecycle, the window owns the status label and the run loop
    # owns the repeating timer. The stalled restart can notify inside play.
    arm.begin('launch')
    arm.store(delegate)
    bounds = [arm.slot() for _ in range(4)]
    arm.msg(arm.host('UIScreen'), 'mainScreen')
    screen = keep('screen')
    arm.call('objc_msgSend_stret', bounds[0].addr, screen, arm.selector('bounds'))
    for target, cls in ((window, 'UIWindow'), (label, 'UILabel')):
        arm.msg(arm.host(cls), 'alloc')
        arm.msg(arm.R0, 'initWithFrame:', *bounds)
        arm.nonzero(cls)
        arm.store(target)
    arm.msg(label, 'setTextAlignment:', 1)
    show(title + ' running', 'orange')
    arm.msg(window, 'addSubview:', label)
    arm.msg(label, 'release')
    arm.msg(window, 'makeKeyAndVisible')
    note('BEGIN clip_ms=%u timeout_ms=%u', CLIP_MS, TIMEOUT_MS)
    arm.msg(arm.host('NSData'), 'dataWithBytes:length:', *record(silence()))
    data = keep('NSData')
    arm.msg(arm.host('AVAudioPlayer'), 'alloc')
    arm.msg(arm.R0, 'initWithData:error:', data, error.addr)
    arm.nonzero('initWithData')
    arm.store(player)
    arm.msg(arm.host('NSTimer'), 'scheduledTimerWithTimeInterval:target:selector:userInfo:repeats:',
            0, 0x3fa00000, delegate, arm.selector('tick:'), 0, 1)  # 1/32 s
    arm.nonzero('timer')
    arm.store(timer)
    arm.msg(player, 'setDelegate:', delegate)
    arm.msg(player, 'prepareToPlay')  # void on RC 16, ignore r0
    skip_if_zero(timer, 'done')
    play()
    if delayed:
        restart = arm.slot()
        note('PLAY playing=1')
        stall(RESTART_MS)
        note('RESTART calling play')
        # Arm before play. A synchronous first finish can advance the
        # phase to REPLAY, and a deferred one must not reset its clock.
        put(phase, FIRST)
        clock()
        arm.store(restart)
        play()
        note('RESTART returned playing=1 callbacks=%u', count)
    else:
        enter(FIRST)
        note('PLAY playing=1')
    arm.branch('done')

    arm.begin('finish')
    # -audioPlayerDidFinishPlaying:successfully: (self, _cmd, player, BOOL)
    arm.check('receiver', expected=delegate)
    if delayed:
        skip_if_zero(timer, 'done')
    arm.emit(0xe1a00002)  # mov r0,r2
    arm.check('sender', expected=player)
    arm.emit(0xe20300ff)  # and r0,r3,#255
    arm.store(success)
    measure()
    arm.load(0, count)
    arm.emit(0xe2800001)
    arm.store(count)
    arm.msg(player, 'isPlaying')
    arm.store(playing)
    note('FINISH n=%u phase=%u elapsed_ms=%u success=%u playing=%u',
         count, phase, elapsed, success, playing)
    if delayed:
        arm.check('success', success)
        compare(count, FIRST)
        arm.branch('first', EQ)
        arm.check('playing at finish', playing, 0)
        at_least(CLIP_MS - SLACK_MS, 'early finish')
        compare(count, REPLAY)
        arm.branch('second', EQ)
        arm.check('duplicate callback', count, 3)
        arm.check('seek callback', phase, SEEK)
        compare(elapsed, REPLAY_MIN_MS - 1)
        arm.branch('one_pass', LS)
        arm.movw(1, arm.string('extra pass after seek'))
        arm.branch('fail')
        arm.label('one_pass')
        enter(QUIET)
        arm.branch('done')

        arm.label('first')
        # A deferred notification can see the restarted player running.
        arm.check('restart callback', phase, FIRST)
        at_least(RESTART_MS - SLACK_MS, 'early first finish')
        put(start, restart)
        put(phase, REPLAY)
        arm.branch('done')

        arm.label('second')
        arm.check('replay callback', phase, REPLAY)
        enter(REPLAY_QUIET)
        arm.branch('done')

    else:
        arm.check('unexpected callback', count, phase)
        arm.check('success', success)
        arm.check('playing at finish', playing, 0)
        compare(count, FIRST)
        arm.branch('first', EQ)
        arm.check('duplicate callback', count, REPLAY)
        at_least(REPLAY_MIN_MS, 'short replay')
        properties(1)
        enter(QUIET)
        arm.branch('done')

        arm.label('first')
        at_least(CLIP_MS - SLACK_MS, 'early finish')
        # No getter probes on the baseline path. Report partial implementations
        # without dispatching a missing selector.
        for name in ('delegate', 'numberOfLoops'):
            arm.msg(player, 'respondsToSelector:', arm.selector(name))
            arm.check('missing ' + name)
        properties(0)
        arm.msg(player, 'setNumberOfLoops:', 1)
        play()  # re-enter the same player directly from its delegate
        enter(REPLAY)
        properties(1)
        note('REPLAY loops=1 playing=1')
        arm.branch('done')

    arm.begin('tick')
    skip_if_zero(timer, 'done')
    measure()
    compare(phase, REPLAY)
    if delayed:
        arm.branch('waiting', LS)
        compare(phase, SEEK)
        arm.branch('waiting', EQ)
        compare(phase, STALL)
        arm.branch('done', EQ)
    else:
        arm.branch('waiting', LO)
        arm.branch('replaying', EQ)
    compare(elapsed, QUIET_MS)
    arm.branch('done', LO)
    arm.msg(player, 'isPlaying')
    arm.check('quiet state', expected=0)
    if delayed:
        compare(phase, REPLAY_QUIET)
        arm.branch('repeats', EQ)
    properties(loops)
    compare(phase, QUIET)
    arm.branch('pause', EQ)
    compare(phase, PAUSED)
    arm.branch('stop', EQ)
    arm.check('stopped', phase, STOPPED)
    arm.check('callbacks', count, callbacks)
    cancel()
    show(title + ' PASS', 'green')
    note(f'PASS callbacks=%u loops={loops} pause=quiet stop=quiet', count)
    arm.branch('done')

    if delayed:
        arm.label('repeats')
        properties(0)
        arm.msg(player, 'setNumberOfLoops:', 2)
        skip_if_zero(timer, 'done')
        properties(2)
        play()
        note('REPEATS loops=2 playing=1 callbacks=%u', count)
        # Only two of three passes reach OpenAL without a run-loop refill.
        # Seeking must preserve the one remaining pass and the playing state.
        stall(UNDERRUN_MS)
        arm.msg(player, 'setCurrentTime:', 0, 0)  # double 0.0 in r2:r3
        skip_if_zero(timer, 'done')
        enter(SEEK)
        arm.msg(player, 'isPlaying')
        arm.check('seek playing')
        note('SEEK zero playing=1 callbacks=%u min_ms=%u max_ms=%u',
             count, CLIP_MS - SLACK_MS, REPLAY_MIN_MS - 1)
        arm.branch('done')

    # Wait longer than all passes after natural completion, pause and stop.
    # Resume from pause before stopping so both actions act on a live player.
    for action, state in (('pause', PAUSED), ('stop', STOPPED)):
        arm.label(action)
        play()
        enter(state)
        arm.msg(player, action)
        skip_if_zero(timer, 'done')
        arm.msg(player, 'isPlaying')
        arm.check(action, expected=0)
        note(action.upper() + ' playing=0 callbacks=%u', count)
        arm.branch('done')

    # A loop boundary should not clear isPlaying. Sample when possible,
    # without requiring a timer tick to land in any particular window.
    if not delayed:
        arm.label('replaying')
        compare(elapsed, REPLAY_MIN_MS)
        arm.branch('sample', LO)
    arm.label('waiting')
    compare(elapsed, TIMEOUT_MS)
    arm.branch('done', LO)
    arm.msg(player, 'isPlaying')
    arm.store(playing)
    note('FAIL timeout phase=%u callbacks=%u elapsed_ms=%u playing=%u',
         phase, count, elapsed, playing)
    arm.branch('failure_screen')

    if not delayed:
        arm.label('sample')
        arm.msg(player, 'isPlaying')
        arm.check('replay state')
        arm.branch('done')

    arm.label('fail')
    # Preserve the stage (r1) and observed value (r0) across NSLog setup.
    stage, observed = arm.slot(), arm.slot()
    arm.store(observed)
    arm.emit(0xe1a00001)  # mov r0,r1
    arm.store(stage)
    note('FAIL %s value=%u phase=%u callbacks=%u elapsed_ms=%u',
         stage, observed, phase, count, elapsed)
    arm.label('failure_screen')
    cancel()
    show(title + ' FAIL', 'red')
    arm.branch('done')

    arm.begin('terminate')
    cancel()
    arm.msg(player, 'setDelegate:', 0)
    arm.msg(player, 'stop')
    arm.msg(player, 'release')
    arm.msg(window, 'release')
    note('EXIT callbacks=%u', count)
    arm.label('done')
    arm.emit(0xe28dd010, 0xe8bd8010)  # undo begin(), pop {r4,pc}

    cls = arm.objc_class(title.replace(' ', '') + 'Delegate', 'NSObject', [
        ('applicationDidFinishLaunching:', 'v12@0:4@8', 'launch'),
        ('audioPlayerDidFinishPlaying:successfully:', 'v16@0:4@8c12', 'finish'),
        ('tick:', 'v12@0:4@8', 'tick'),
        ('applicationWillTerminate:', 'v12@0:4@8', 'terminate')])
    arm.label('start')
    arm.emit(0xe1a0400d, 0xe3cdd007)  # preserve initial stack, align sp
    arm.msg(arm.host('NSAutoreleasePool'), 'new')
    arm.call('NSStringFromClass', cls)
    arm.emit(0xe1a03000, 0xe3a02000, 0xe2841004, 0xe5940000)
    arm.call('UIApplicationMain')
    arm.call('exit', 0)
    for pc, target in arm.branches.items():
        i = pc - arm.text.base
        delta = (arm.labels[target] - pc - 8) // 4
        arm.text.raw[i:i + 3] = arm.words(delta & 0xffffff)[:3]


def build(output, *, delayed=False):
    image = arm.macho('rgb565', framework='AVFoundation',
                      emit_guest=lambda mode: guest(mode, delayed=delayed))
    if delayed:
        fixture = arm.Fixture('AVDelayed', 'AV Delayed', 'audioavdelayedv1', 'AVDelayed')
    else:
        fixture = arm.Fixture('AVFinish', 'AV Finish', 'audioavfinishv1', 'AVFinish')
    credits = ('Copyright (c) 2027 AV Finish contributors\n'
               'Copyright (c) 2027 AQ Recycle contributors\n'
               'Copyright (c) 2027 Audio Play contributors\n' + arm.LICENSE)
    with open(output, 'xb') as target:
        arm.write_ipa(target, fixture, image, credits)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--delayed', action='store_true', help='stall before replay and seek')
    parser.add_argument('output', help='new IPA filename')
    args = parser.parse_args()
    build(args.output, delayed=args.delayed)
