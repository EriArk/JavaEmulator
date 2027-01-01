# iPhone OS playback, suspension and disposal, 1 January 2027

After RC 15. A private diagnostic APK on a physical Retroid Pocket Classic
ran these checks in a temporary Android user. Touch and key input came
from ADB. Media volume stayed muted. The results cover software output
and the OpenSL queue. Listening, Bluetooth, audible glitches and lip sync
are unverified.

## Changes

The OpenSL playback thread pauses the Android player with its existing
queue intact. Stopping the backend and rebuilding its playback ring during
a pause could invalidate the buffer in use. The guest's independent OpenAL
play, pause and stop states are preserved. AudioQueue and AudioUnit time
run at hardware rate, excluding host pauses. On Android shutdown the guest
can finish its writes while playback remains suspended.

AudioQueue tracks allocated buffers separately from the list of buffers
ready for reuse. Reset detaches even a queue primed before its first start.
Immediate disposal deletes its source and all owned buffers. Source changes
are in [playback.patch](../../engines/iphone/playback.patch),
[opensl-pause.patch](../../engines/iphone/opensl-pause.patch),
[the clock and Android bridge](../../engines/iphone/android_host.rs)
and [IphoneActivity](../../engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneActivity.java).

## Reproduce with original guests

From a new working directory, with `tests` pointing to
[engines/iphone/tests](../../engines/iphone/tests), generate these
unsigned 0BSD test IPAs. No Apple SDK or game is required.

```sh
for name in ALBlank ALTone AQBlank AQTone
do
    python3 -B "$tests/audio_play.py" --mode "$name" "$name.ipa"
done
python3 -B "$tests/aq_recycle.py" AQRecycle.ipa
```

Install each through the iPhone OS library. For the playback tests, check
the initial output, open the host menu for at least six seconds and resume.
Tap the guest to pause, open and close the menu, then tap again to resume.
With ALTone also send the app to the Android home screen and return to the
same player. End the session through the host menu. Compare the ABYSS
AUDIO log with the guest play state. With AQRecycle wait for the count
of 800 immediate disposals, check touch and close normally.

The five outputs matched the exact inputs run on the device. Existing
destinations were refused. All six original ES1/ES2 guests also matched
byte for byte after sharing their Mach-O and ZIP writers.

| New fixture | IPA SHA-256 |
| --- | --- |
| ALBlank.ipa | `423a8790799ba2e52cd82def2ee494a13eb0c65775dba85719bb997277b4322d` |
| ALTone.ipa | `d42490f90b2b8b3e309c712ed60a7553f677088afd3b3d6c9ef92041c24b67f9` |
| AQBlank.ipa | `50aefb655bbc3830a16dfeb33fe73d6a32ff8ccf21dd401ff89f70e415130a51` |
| AQRecycle.ipa | `f88308507d13fe23c00ffc6743494de12cd8ff24b3cb4217cd5633e462365a0d` |
| AQTone.ipa | `530de9f0c8b0d654fe714d6bde3b8bc1e27d96b33d5add16a54aef66d51eae1c` |

## Measurements

The earlier dev32 diagnostic reproduced three problems. An AudioFlinger
track advanced 246,096 frames during about 5.14 seconds of pause.
AQTone's sample position jumped by 583,096 frames at a menu return,
compared with the expected 4,800 frames. AQRecycle failed to acquire
another source after 256 disposals.

A private observer in dev33 summarized 100 ms windows of signed 16-bit
stereo output at 48 kHz. It counted successfully enqueued data and OpenSL
completions, logged numeric levels and upward zero crossings, and saved
no PCM. The observer is absent from the release patch. The local summaries
are in `build/continue-0101/iphone-core/audio/measures.log` with raw counters
and guest logs under `build/continue-0101/upgrade`.

* AQBlank and ALBlank stayed at the dither floor (absolute peak at most 1)
  for all 239 and 222 measured windows respectively.
* AQTone and ALTone produced 226 and 505 steady 1 kHz windows respectively
  with peak 2,441, AC RMS 1,725 and 99 upward crossings on each channel.
  Guest-paused sections included 102 and 154 quiet windows. Transition
  windows were excluded from those counts.
* Across 69 AQTone readings the sample positions were exactly
  `callback_count × 4800 + 9600`. In 137 ALTone readings the extra sources
  kept their paused and stopped states. OpenSL submit and completion
  counters held during both host pauses and a further 33 seconds at
  Android Home. The four guests closed without reported errors.
* AQRecycle reported 400 primed-only and 400 start/stop disposals. Touch
  and exit still worked. The AudioUnit clock uses the same pause-aware
  source but had no separate guest test here.
* In [Infinity Blade 1.4.3](2027-01-01-iphone-armv7.md#bloodline-2-on-the-handheld)
  the initial mixer produced 221 non-silent windows and held at
  1,169 submissions and 1,167 completions through a 22-second pause.
  During combat both active devices held for over six seconds at
  13,818/13,816 and 10,939/10,937. Both resumed. dev33 still submitted
  129 and 131 more buffers at Quit. In dev34, after separating shutdown
  from resume, the active device held at 1,264/1,262 for the final 8.4
  seconds through a clean exit. A previous run's inactive second log
  was excluded.

| Diagnostic | APK SHA-256 |
| --- | --- |
| dev32 | `6cf942da3e594f98aa0bfb6fef0460948b4eb8bcd1161d8939db26e3b8605b61` |
| dev33 | `9a8713742d1f16da2af8f61ebe1c2fccefb82c6ce24d1e57e37b582649fa2b94` |
| dev34 | `09f9006e6776ce3afe29f56846e5958e9484200d958a392530c46f245cdaac6c` |

## Source and packaging

The offline restore compared 6,720 files with the RC 15 input tree.
Only the Android bridge, AudioQueue, AudioUnit, lib.rs and OpenSL backend
differed. They matched the reviewed sources without telemetry. The restored
checkout digest was
`de1ef8ab43201c2bc3d550a67ac0308240b11c7ad5fbd0ebb2628f30c8b5e419`
and the 18-file recipe digest was
`2deafba8e8dc645c4b0afe9ae819b454d7bfcce402b7e6f2d4f157764c98355d`.
Three offline tests passed. Six of 22 platform tests initially used
a temporary path outside the credit writer's build directory. The
fixture now supplies its own build root and all 22 passed. Production
credit checks were unchanged. The initial offline test missed separate
file lists in the Linux snapshot and the distribution review tool. Both
now include the two audio patches. A new snapshot of commit c74b81d4
using the revised launcher matched the 18-file digest. The ten offline
distribution review tests passed. Signed APK testing remains separate.
