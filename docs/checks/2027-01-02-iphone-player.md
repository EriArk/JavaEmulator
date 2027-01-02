# iPhone OS playback completion and character saves, 2 January 2027

## Scope

This is development work after RC 16. The tests used an ARM64 Retroid
Pocket Classic on Android 14, a temporary Android user and a private
diagnostic player. ADB supplied input. No game, saves or diagnostic APK
are included. The tests exercise guest state, not sound quality.

## Short sounds

Generate the two original ARMv7 guests in a new directory, import them
into iPhone OS and run at normal speed without opening the Android menu.
The 110 ms PCM clip is silent. Check the status label and the
`ABYSS AV` lines in each guest's `touchHLE_log.txt`.

```sh
python3 -B engines/iphone/tests/av_finish.py AVFinish.ipa
python3 -B engines/iphone/tests/av_finish.py --delayed AVDelayed.ipa
```

| Guest | SHA-256 |
|---|---|
| AV Finish | `84177a42b8da52ff539c9f5745503b90da238b529d37f3ec207cc2b5dd31db43` |
| AV Delayed | `e5c025e0340cb5b35d16cce28c34748d40f72de9e1cf4563aba37baedb9bf35c` |

* **dev43**, before the player change. No delegate callback arrived
  within 3,016 ms. The player already reported that it had stopped.
* **dev44**, first implementation. The first completion arrived at
  186 ms. The delegate replayed the same player with one repeat.
  The second completion arrived 238 ms later. Both reported success
  and a stopped player. Pause and explicit stop produced no completion.
* **dev44**, delayed guest. With the main loop stalled for 450 ms, the
  second play request returned a playing state, yet only the first
  completion arrived. The trial timed out after another 3,011 ms.
* **dev44**, standalone queue checks. AQ Recycle retired 400 primed
  and 400 started queues. AQ Tone held at callback 68 and sample 336,000
  while paused and advanced to 90 and 441,600 after resume.

The follow-up counts frames consumed by the mixer. It finishes a
pending play before replay and preserves the remaining repeats when
seeking. The delayed guest expects two completions across the restart,
then one more 65–174 ms after a seek to zero during a three-pass play.
The timing window is specific to the test queue and device.

See Apple's [completion callback](https://developer.apple.com/documentation/avfaudio/avaudioplayerdelegate/audioplayerdidfinishplaying(_:successfully:)),
[repeat count](https://developer.apple.com/documentation/avfaudio/avaudioplayer/numberofloops)
and [stop behavior](https://developer.apple.com/documentation/avfaudio/avaudioplayer/stop()).
The queue uses the bundled OpenAL Soft implementation of sample offsets
in `al/source.cpp`, including processed buffers still attached to a source.

## Infinity Blade 1.4.3

On dev44 the existing character defeated the level 7 Feral Troll,
received 996 gold and returned to the courtyard. A new game process
restored 230/480 health, 2,407 gold and one potion. In **Options →
Character Slots** we started a new character in slot 2, blocked and
attacked in the tutorial, reached the first bloodline and exited through
the game menu. The original `SwordSave.bin` stayed byte-identical.
`Slot.bin` and `SwordSave1.bin` appeared alongside it.

On relaunch the second character was active at level 1, Bloodline 1,
zero gold. Selecting **Start** for slot 1 restored level 5, Bloodline 2
and the same courtyard stats. After another exit the selected slot and
second save had changed, while the first save still matched. No full
campaign, physical controller, online play or other device is covered.

## Source and evidence

The follow-up compiled on the isolated ARM64 cross-builder before the
workstation restarted. It awaits a device run. A clean offline source
restore changed only `av_audio_player.rs` and `audio_queue.rs` among
6,720 files compared with the [gesture build](2027-01-02-iphone-gestures.md).
Both matched the files used by that compilation. The 22 platform
preparation tests passed.

| Build | SHA-256 |
|---|---|
| dev43 diagnostic APK | `019c2dd616cd6b9137c9e0011078f2d2220da4195ee052395484d17052631e0f` |
| dev44 diagnostic APK | `1b0f98baf967fa6582fa8562673757ba8d01ed15f54e08089722db4ed76b96f6` |
| Follow-up source tree | `08b7084fb5b275a2562cad1557ee2339023cf3dfb67e3880bd7110698fb66a6f` |
| Follow-up recipe | `baac51692ac3c39c4410bfec2b750915c48a9831078870e2347052b17af8a3ca` |

Local records include `av-finish43.log`, `av-finish44.log`,
`av-delayed44.log`, `dev44-recycle.log`, `dev44-tone-paused.log`,
`dev44-tone-resumed.log`, `dev44-reward4`, `dev44-return-after`,
`dev44-return-second-slot-active` and `dev44-return-slot1-after-reload`.

## Waiting on detached workers

Infinity Blade issued two detach calls on the same thread handle during
startup. The old implementation returned success without updating the
worker. To isolate this from the game, generate a small test guest
with `python3 -B engines/iphone/tests/pthread_detach.py Detach.ipa`.
The IPA SHA-256 is
`8aa1befe406a38d85fa0c1cead0da975db5113ecc5c8152b211b920e0cbbab85`.

On dev44, `detach-44.log` recorded
`first=0 repeat=0 join=0 gate=2 control=0 value=51a7`. The main thread
waited until the detached worker timed out. A separate joinable thread
returned the expected value. This demonstrates a guest API failure.
There is no evidence that it caused a particular game slowdown.

The change records the same detached state as a worker created detached.
Expect `first=0 repeat=22 join=22 gate=1 control=0 value=51a7`. A
[join](https://developer.apple.com/library/archive/documentation/System/Conceptual/ManPages_iPhoneOS/man3/pthread_join.3.html)
on a worker identified as detached should return EINVAL. The
[detach manual](https://developer.apple.com/library/archive/documentation/System/Conceptual/ManPages_iPhoneOS/man3/pthread_detach.3.html)
leaves repeated detach unspecified. The second 22 tests the local runtime's
existing policy. This does not change worker lifetime or reclaim handles.

The offline source restoration changed only `src/libc/pthread/thread.rs`
among the same 6,720 files. Source tree
`1271b71208acdb93c8ef651b670e34d30f14e4cff706b3db70276f3003c7796e`,
recipe `1965a8d8f1ee3f51ea7f16f8f90e0013c2bd7576812d3136dacfee3ee881eb68`.
Two source selection tests passed. Compilation and a repeat device trial
of this change are pending.
