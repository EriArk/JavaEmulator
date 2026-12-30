# Zodiac PCM across guest buffers, 30 December 2026

Local Linux x86-64 work for #85 and #161, shelf 49. When a 48 kHz stream
stepped from the last frame of one buffer to the second frame of the next,
the portable [mixer](../../engines/zodiac/portable/audio.c) played the first
frame of the new buffer instead. It now subtracts the consumed buffer length
and can skip a whole one-frame refill. A zero-length refill or callback error
leaves the rest of that output packet silent.

## Evidence

The original [ARMv4T guest](../../tools/zodiac-probe/pcm.s) supplies numbered
signed 16-bit stereo pairs `(n, -n)` starting at 1. The
[host check](../../tools/zodiac-probe/check.py) expects the left channel at
output index `i` to be `1 + floor(i × input_rate / 44100)` during playback.
Each process returned two 441-pair A packets, an empty X packet and status 0.
Each of the five generated ARMC PRCs matched byte for byte across the two
runs. No external game data was used.

| Guest callback | Before, left channel at zero-based output index | After |
| --- | --- | --- |
| 48 kHz, 24 frames | 25 at 23 and 469 at 441 | 26 and 481 |
| 48 kHz, extended with one frame on the second call | 25 at 23 and 470 at 441 | 26 and 481 |
| 48 kHz, extended with one empty refill | 25 at 441 | 26 after 23 active and 418 silent pairs |
| 48 kHz, extended with one failed refill | 25 at 441 | 26 after 23 active and 418 silent pairs |
| 22.05 kHz, 24 frames | All 882 pairs matched | All 882 pairs matched |

Four cases failed before the change. All 4,410 stereo pairs matched after
it. The [saved 30 December host](2026-12-30-zodiac-compat.md#guest-execution)
also reproduced the first two failures and passed the 22.05 kHz control.
Its SHA-256 matched `66ff877b04df945bd9ce0503dac4e459d6b5df4d32e57f0bf39d9144c259fd6d`.
The two gap cases ran only on the paired host executables below.

## Focused reproduction

The comparison compiled only `audio.c` against the same cached objects from
the [29 December Linux work](2026-12-29-zodiac-portable.md). The cached
SkyEmu header and MIT text matched the recorded SHA-256 values. The older
objects predate the battery change. The paired executables under ignored
`build/continuation-zodiac-gameplay/{before,after}/runner` had SHA-256
`0d84832b72a5f3bfc88dca7b791aeaeab8186d88a3d9d2afea5f2810f599f775` and
`97854ebef485317e090709dc5c884d0f683dfe08b0fa61eb279b63596b0dd9ad`.
The generated inputs are under `five-before` and `five-after` in that tree.

From the repository root on this host with GCC 13.3, GNU Arm binutils 2.42
and Python 3.12.3, run each command separately. The local controller uses
the common lock, nice 18 and short bursts starting below 73.5 °C.
The first Python check is expected to exit 1 with the mismatches above.

```bash
d=build/continuation-1229
source "$d/environment"
export PATH="$PWD/build/arm-review/tools/usr/bin:$PATH"
export PYTHONPATH="$PWD/tools/zodiac-probe"
mkdir -p build/continuation-zodiac-gameplay
work=$(mktemp -d "$PWD/build/continuation-zodiac-gameplay/repeat-XXXXXXXX")
export TMPDIR="$work"
cached="$PWD/build/continuation-zodiac/graphics"
port=engines/zodiac/portable
mkdir "$work/before" "$work/after"
git show aa98d655:engines/zodiac/portable/audio.c > "$work/before/audio.c"
objects=("$cached"/{arm.fast,graphics.opt,host.opt,runner.opt,services.opt,storage.opt,windows.opt}.o)
flags=(-std=gnu11 -O2 -fPIE -fwrapv -fno-strict-aliasing -Wall -Wextra -Werror -pie -I"$port")
test_pcm='from check import pcm, Path; import sys; pcm(*map(Path, sys.argv[1:]))'
python3 -B "$d/gentle.py" cc "${flags[@]}" "$work/before/audio.c" "${objects[@]}" -lz -o "$work/before/runner"
python3 -B "$d/gentle.py" python3 -B -c "$test_pcm" "$work/before" "$work/before/runner"
python3 -B "$d/gentle.py" cc "${flags[@]}" "$port/audio.c" "${objects[@]}" -lz -o "$work/after/runner"
python3 -B "$d/gentle.py" python3 -B -c "$test_pcm" "$work/after" "$work/after/runner"
```

This measures samples on the host pipe only. No full build, complete probe
suite, third-party title, audible playback, timing quality, Android, APK,
Retroid, Show FPS, private runner or release state was checked. No firmware,
SDK, downloads, licence, dependency pin or packaging changes were involved.
