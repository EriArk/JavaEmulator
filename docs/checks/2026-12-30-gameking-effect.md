# AntiAir fires again while the GM-218 effect timer is busy

30 December 2026 · #94 and #161 · Linux x86-64, Python 3.12.3, local only.
Started on shared `main` at `563869d43275`.

**Start fired a shot worth 100 points. After restoring during the hit effect,
Right+A produced a second hit and 200 points. Right alone left the score at
100.** The [probe](../../tools/gameking-probe/sound_play.py) uses the existing
[timed test launcher](../../tools/gameking-probe/fixtures.py). Its output
remained silent. No change to the launcher, board, player or save format.

## Why game PCM remains open

I compared the two local 131,072-byte GameKing images with the members of
Inufuto's cached ZIPs and the [pinned hashes](2026-12-30-gameking-guest.md#inputs-and-visible-result).
Both matched. The two editions were [AntiAir Mini](https://inufuto.web.fc2.com/8bit/antiair/#gameking)
of 7 November 2026 and [Aerial Mini](https://inufuto.web.fc2.com/8bit/aerial/#gameking)
of 8 November 2026. Only AntiAir ran here.

At `inufuto/Cate_examples` revision `fd08c61be8122dd0d157599f63c3b9d1f3c914ba`
both games use the same [Adpcm.csx](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Adpcm.csx#L14-L40).
The cached script matches the [earlier digest](2026-12-30-gameking-service.md#author-evidence).
It attributes the magnitude and row change tables to GM-218 firmware at
`$6969` and `$6A69`. I found no independent, permitted table set or hardware
output reference for either GM-218 or GM-220. The local tree names six WAV
inputs for AntiAir and seven for Aerial. None of their blobs were present
offline. Those files would be encoder inputs. Aerial's own `Sound.asm` was
also unavailable locally.

The [independent decoder](../../engines/gameking/portable/gm218_adpcm.h)
requires caller-supplied tables. The [generated DAC tests](2026-12-30-gameking-audio.md)
and [cartridge reads](2026-12-30-gameking-mix.md#what-the-games-requested)
establish separate parts of the path. I did not use firmware data, substitute
a waveform or infer the tables. No downloads or new components.

## In-game test

Inufuto documents A to shoot. The pinned [ScanKeys.asm](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/ScanKeys.asm#L13-L32)
also maps Start to `Keys_Button0`. [Sound.asm](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Sound.asm#L36-L76)
uses `PlayBWait` for the intro. Fire and SmallBang each use `PlayB` directly
with command `$4B`, script `[ID, $FF]` and repeat 1. The [input order](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/makefile#L63-L84)
and [table layout](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/MakeSoundRom.csx#L12-L18)
identify the two entries used here.

| B ID | Source call / input | Cartridge file offset | Bytes | Timer ticks including pad |
| ---: | --- | ---: | ---: | ---: |
| 0 | Fire / fire | `$8024` | 440 | 881 |
| 1 | SmallBang / highBang | `$81DD` | 1,953 | 3,907 |

The probe reads the cartridge table through the pointer at file offset
`$50` and checks each zero pad. At rate index 4 a tick takes 1,024 cycles
at 6 MHz. The launcher counts interrupts without decoding payloads. While
`$9B & 8` is set, ticks left equal twice the little-endian byte count at
`$0F30`, plus one for the pad, minus the half-byte flag at `$0F32`.

I loaded an in-memory copy of the [guest check](2026-12-30-gameking-guest.md#inputs-and-visible-result)
v1 state after frame 227, originally reached with A on 12–14 and Left+A
on 36–47. Frames start at zero and cover 100,000 cycles each. All ranges
are inclusive. Hold Start alone on 232–236, Right on 268–305, and add A on
298–305 for the second shot. Release all buttons outside those intervals.

| Frame | Observation after the step | Ticks left |
| ---: | --- | ---: |
| 229 | Intro finished, music loop requested on A (`$4A`, ID 5) | 0 |
| 235 | First Fire on B, with Start alone | 817 |
| 249 | Base at x 22–25 on row 31, projectile at x 23–24 on row 20 | 0 |
| 265 | First SmallBang, score changes from 00 to 100 | 3,845 |
| 297 | Save with Right held and half-byte flag set | 720 |
| 298 | Same picture and timer with or without A | 623 |
| 299 | New Fire with A / first SmallBang continues without A | 792 / 525 |
| 315 | Both bases at x 31–34. Only the A branch has a shot at x 31–32 on row 20 | 0 / 0 |
| 329 | Second SmallBang and score 200 / no new request and score 100 | 3,821 / 0 |
| 346 | Row 10 empty / remaining lower UFO at x 33–38 | 2,161 / 0 |

At 297 the first hit timer had advanced 3,187 ticks, or 1,593 byte
intervals and one low half. The launcher loads a fresh length on every
`$4B`. Both 298 and 299 end busy, but a new request is visible in the
command log at 299. With A, 89 ticks of the new Fire have already elapsed
by then and the timer first clears at 308. Without A the original timer
clears at 305. A future playback test needs to follow each request even
when consecutive frames both show busy. Hardware priority, mixing,
decoder state and the instant of sound onset remain unverified.

## Restore and evidence

Recording continued from 227 through 346 without a reload. Separate Linux
processes restored the 43,232-byte v1 slot from 297 and immediately resaved
it byte for byte (SHA-256
`b3bb105da9dabd2f34f66e0b7bc8a7de29f90272f2fbbd74f595788c3577b2f1`).
The Right+A replay matched every 48 × 32 XRGB frame and every state byte
on 298–346. The control loaded the same slot and omitted only A. All 800
stereo pairs per step at 48 kHz were zero in every run.

SHA-256 over the concatenation of XRGB, PCM and v1 bytes per frame in
order for those 49 steps was
`394c8eb1b24fa36024b2ba3ac7fe29d856accbbe552670afb66279b7f14ebaba`
for both the recording and replay, and
`a1063ec2994c09e1155428d5861b30a47f47f84c7d6c2b35c487f4d7bd072595`
for Right alone. I also compared the 79 saved pictures and slots from
an earlier process restarted after 267 with the uninterrupted run.
All matched on 268–346.

## Reproduction

Run from the checkout root with the existing [Linux DMA test library](2026-12-30-pocket-io.md),
SHA-256 `90f8a0673a929efa4df93a469788df19d4f45b06a0ed7cfc017f3766adc1a63b`.
The generated launcher matched the earlier one byte for byte
(`43dd15d7af1850549088904e7951c41c7f196fc8aece2583de484861260946f8`).
The input slot SHA-256 was
`5a855cbd19de5419eabfa464e8315b50def10bf5b777feddc087ca803ef477cf`.
Use a fresh private directory and run one guarded process at a time
with no Godot process running.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
o="$PWD/$d/gameking-effect"
mkdir -p "$o"
run=$(mktemp -d "$o/recheck.XXXXXX")
export TMPDIR="$run"
lib="$PWD/$d/pocket-io.PZXJlE/final/libabyssgameking_portable.so"
cart="$PWD/build/pocket-review/fixtures/antiair.gk"
slot="$PWD/$d/gameking-guest/antiair-after/227.slot"
check_antiair() {
    if pgrep -ix 'godot.*' >/dev/null; then return 1; fi
    python3 -B "$d/gentle.py" taskset -c 3 python3 -B -S -u \
        tools/gameking-probe/sound_play.py "$@" --lib "$lib" \
        --homebrew "$cart" --work "$run" | tee "$run/$1.log"
}
check_antiair record --slot "$slot"
check_antiair replay
check_antiair control
```

Private evidence in `build/continuation-1229/gameking-effect/` includes
`inputs.log`, `coverage.log`, `one.log`, `turn.log`, `noA.log`, `lcd.log`,
`branch-lcd.log`, `probe/{record,replay,control}.log`, private XRGB and
v1 captures under `probe/{record,control}/`, `compare.log` and `cpu.log`.

No production defect established. No full game, firmware service, GM-220
run, physical controls, speaker, user save, JNI, Android, device, Show FPS,
upgrade, release or distribution check.
