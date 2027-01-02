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
