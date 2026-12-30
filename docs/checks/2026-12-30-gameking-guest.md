# GM-218 homebrew waits for the start effect

30 December 2026 · #94 and #161 · Linux x86-64, Python 3.12.3 · local probe only.
Work began on shared `main` at `b73325c17cf9`. The comparison used the same
[previously checked Linux library](2026-12-30-gameking-mix.md#reproduction)
on both sides. Its SHA-256 was
`030cb1e8de9acbdee60f95b7a3ff174c9ca037f27fff0aef661f282817f9b5e7`.
The cached object and [board source](../../engines/gameking/portable/timetop.cpp)
also matched that run's manifest. No compilation or player change.

## What was skipped

With the [old command logger](2026-12-30-gameking-mix.md), a short press of
A both started play and fired a shot. The two games requested the background
loop in the same host frame as the start effect. Inufuto's
[AntiAir PlayBWait and Sound_Start](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Sound.asm#L36-L76)
poll bit 3 of `$9B` after calling `$0F80`. The logger never set it. I found
the polling loop at `$5D26` in AntiAir and `$67A3` in Aerial in the mapped
cartridge program bank. Aerial's own Sound.asm was unavailable locally.

The [optional launcher](../../tools/gameking-probe/fixtures.py) now has a
`timed_effects=True` mode for those two single-ID, one-shot B scripts.
The generated 65C02 code reads the rate from command `$44`, the effect ID
through the `$4B` argument and the length through the banked table pointer
at `$8050`. It sets the busy bit, then counts one nibble per DAC interrupt
at vector `$FFF6`. The interrupt after the last full byte accounts for the
low half of the zero pad and clears busy. The cartridge itself waits,
resumes and issues `$4A`. The host keeps running and delivering input and frames.

The [author's layout](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/MakeSoundRom.csx#L12-L18)
and [rate calculation](2026-12-30-gameking-service.md#author-evidence)
give `(2 × bytes + 1) × 256 × (8 − index)` cycles. The test uses the
board's direct CPU clock mode `$44` at 6 MHz with pitch `256 × (8 + index)`.
This models how long a one-shot request stays busy. The choice of timer,
start phase and instant of clearing the bit are test assumptions. There
was no firmware reference run. No actual audio is decoded or mixed.

## Inputs and visible result

The local 128 KiB images matched their author ZIP members byte for byte
and the [pinned SHA-256 values](../../tools/gameking-probe/test.py).
The dates below come from the cached GameKing sections of the author's
pages. The two makefiles, AntiAir Sound.asm and MakeSoundRom.csx matched
the local Git tree at `fd08c61be8122dd0d157599f63c3b9d1f3c914ba`.
The cached Adpcm.csx matched the digest in the rate report. The check
ran offline. No game assets, system image, decoder tables or new dependency
were added to the source.

| Edition | Cartridge SHA-256 | Start ID / rate index | Bytes / intervals | Nominal cycles |
| --- | --- | --- | --- | ---: |
| [Aerial Mini, 8 Nov 2026](https://inufuto.web.fc2.com/8bit/aerial/#gameking) | `e3e75970c7cf407931d0e80b41edffa284d8f709a3367efaa4120f791378cda3` | 4 / 3 | 7,031 / 14,063 | 18,000,640 |
| [AntiAir Mini, 7 Nov 2026](https://inufuto.web.fc2.com/8bit/antiair/#gameking) | `8bf2dea03d5f851ff3ffc5de23d83421c4c8f4fec2bc505fca1f032199fb4ed9` | 3 / 4 | 10,547 / 21,095 | 21,601,280 |

The [guest check](../../tools/gameking-probe/test_gameking_guest.py)
injected A on frames 12–14. The baseline ended at 17 with a projectile
visible in each game. The timed run also held Left+A on frames 36–47.
The complete 48 × 32 opening picture stayed unchanged throughout the
wait, with no music or fire request. Frame indices start at zero, ranges
are inclusive and each step is 100,000 emulated cycles.

| Game | Music request before / after | Busy frames | Opening XRGB CRC32 | First LCD change after wait | Second Left+A / fire request |
| --- | --- | --- | --- | ---: | --- |
| Aerial | 12 / 192 | 12–191 (180) | `5be15d28` | 193 | 196–207 / 198 |
| AntiAir | 13 / 229 | 13–228 (216) | `4921166b` | 229 | 232–243 / 235 |

The first Aerial assertion incorrectly required the picture to change
on the music request. Recording those events separately showed the
terrain changing one step later. At frame 213 the plane had moved three
pixels left and the shot occupied columns 15–16 on row 10. In AntiAir the
formation moved first. At frame 249 the base had moved from columns 22–25
to 19–22 on row 31 and the projectile occupied columns 22–23 on row 20.
I inspected the captured pixels and ran the final row assertions separately
against those same captures. The fire request and visible projectile can
also occur on different frames.

The timed launcher rejected the other launcher's slot for each game.
After closing and reopening in the same process, the timed v1 slots from
frames 191 and 227 resaved byte for byte (43,232 bytes each). All 22
following pictures and complete states per game matched uninterrupted
execution. All 800 stereo pairs per step were zero, including on replay.
The default, counter and trace launchers each generated the same bytes
as before. The new timed mode has its own launcher CRC.
No change to the state format, licenses, build flags or application.

## Reproduction

From the checkout root on the workstation, use the cached library,
manifest and separate homebrew inputs. Each invocation uses one CPU
through the shared short-job wrapper. Omit `--captures` and its argument
to skip writing the selected XRGB frames.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
o="$PWD/$d/gameking-guest"
mkdir -p "$o"
run=$(mktemp -d "$o/recheck.XXXXXX")
export TMPDIR="$run"
base=build/continuation-gameking-mix
python3 -B "$d/gentle.py" taskset -c 3 sha256sum -c "$base/candidate.sha256"
for game in aerial antiair
do
    python3 -B "$d/gentle.py" taskset -c 3 python3 -B -u tools/gameking-probe/test_gameking_guest.py \
        --lib "$base/libabyssgameking_portable.so" \
        --homebrew "build/pocket-review/fixtures/$game.gk" \
        --captures "$run/$game" | tee "$run/$game.log"
done
```

Private evidence in `build/continuation-1229/gameking-guest/` includes
`host.log`, `input.log`, `source.log`, `locations.log`, `identity.log`,
`aerial.log` (initial failed assumption), `{aerial,antiair}-final.log`,
the matching capture directories, `lcd.log`, `scene.log` and `files.sha256`.

The test does not establish busy timing on hardware, channel A playback,
overlapping effects, repeat scripts, stop during playback or game over.
No BIOS, retail media, other boards, user saves, full game, speaker,
JNI, Android, physical controls, Show FPS, upgrade, distribution or live
release check. The [earlier engine results](2026-12-30-early-handhelds.md)
and [Game.com checks](2026-12-30-gamecom-slots.md) remain separate.
