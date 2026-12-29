# Game.com audio after checkpoint restore, 29 December 2026

**Offline Linux host check for the portable adapter, #161 and #93.**
This follows the [initial Game.com checks](2026-12-29-gamecom-portable.md).
No commercial system file, cartridge, recording or extracted sample was
used. The [new test](../../tools/gameking-probe/test_gamecom_restore.py)
uses the [existing generated SM8521 diagnostic](../../tools/gameking-probe/test_gamecom.py)
and nine additional programs assembled from original instructions.

## Reproduction and cause

The earlier Linux host library had SHA-256
`a965f418679a0311ab0bd80a2473632f9befd2e82bbc3fdd8e425dceb3dd00d6`.
After three frames with both generated cartridges, the test saved the
machine, ran eight more frames, reopened it and replayed the same input.
Each block contained 800 signed 16-bit stereo pairs at 48 kHz.

| Bytes differing from uninterrupted output | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Previous PCM | 2506 | 2468 | 2542 | 2588 | 2582 | 2580 | 2600 | 2564 |
| Updated PCM from a new checkpoint | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

All LCD pixels and CPU checkpoint bytes already matched in the earlier
run. The pinned CSP2 serializer includes the sound registers and wave
tables. The [adapter](../../engines/gameking/portable/gamecom.cpp)
previously rebuilt the audio pipeline at the restored CPU cycle and lost
the fractional sample clock, oscillator phases, noise generator, DAC latch
enable, DC and speaker filter history and any playing clip.

## Compatibility

The outer version, model 11, media identity, CRC32, 66,212-byte file
length and independent 8 KiB SRAM file remain unchanged. The pinned
66,184-byte CSP2 payload has a reserved header area and a separate LCD
page for captures when vertical synchronization is disabled. This adapter
enables synchronization. The extension requires the page to be inactive.

| Offset in CSP2 | Length | Use |
| --- | --- | --- |
| 105 | 4 | `GCA1` audio version tag in reserved header bytes |
| 25992 | 80 | Mixer state at the start of the inactive page |

Offsets in the complete file are 133 and 26,020. The outer checksum
covers both fields. The audio state uses fixed-width integers and IEEE
floating point on the same little-endian hosts as the shared header.
The frame-end callback has advanced the mixer to the CPU cycle. The
adapter restores that anchor and derives the DAC level from SGDA. A
playing clip keeps its original bank, cartridge slot, address, block count
and playback position. The mixer regenerates the clip from the matching
installed media, including reads across a banked image boundary. No ROM
bytes, sample queue, pointers, output blocks or filter coefficients are
added to the save. The maximum input for a clip is 65,536 bytes. Restore
checks the cursor on a temporary mixer before changing the live CPU.

An untagged save retains the previous audio restart behavior. A load
followed immediately by a save preserves the original bytes. The first
subsequent guest frame enables capture of the new mixer state. Old saves
cannot recover lost audio history. An older core can read an upgraded
save and clears the tag on its next save. The new adapter ignores stale
page contents after that downgrade.

The [shared comparison](../../tools/gameking-probe/test_previous.py)
passed all 12 comparisons against the earlier library, including both
Microvision lengths, the unchanged 66,212-byte Game.com slot and 8 KiB SRAM.
Immediate resave of the older slot, screen, PCM and battery checks remain
exact. For the first *new* Game.com snapshot after advancing, the helper
checks the outer CRC, removes only the new tag and 80 mixer bytes and
recalculates the legacy CRC before comparison. The dedicated test requires
full byte equality between new checkpoints.

## Focused host checks

The previous and updated adapters used the same pinned Cub Spiele.Com
sources at `ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db`. All six offline
files, including the BSD-3-Clause license, matched the [existing SHA-256
list](../../engines/gameking/portable/inputs.sha256). See the [source
notice](../../engines/gameking/portable/GAMECOM.txt). No upstream file,
manifest, build selector or notice changed.

From the checkout root on this Linux workstation, use the previous
Game.com host objects and zlib headers. The normal and sanitizer links
each recompile only `gamecom.cpp`. Each command acquires the shared CPU
lock and starts below 75,000 millidegrees. Resume a deferred step after
cooling. The same Python probe also accepts any updated host library
via `--lib` alone to check the ten current programs without a baseline.

```bash
set -eu
umask 077
ulimit -c 0
d="$PWD/build/continuation-gamecom-restore"
mkdir -p "$d"
export TMPDIR="$d"
export CPATH="$PWD/build/pocket-review/zlib/usr/include"
export LIBRARY_PATH="$PWD/build/pocket-review/zlib/usr/lib/x86_64-linux-gnu"
port=engines/gameking/portable
cub=build/gameking-portable/sources/cub/src
old=build/review-gameking-agent/obj
base=build/gamecom-check/bin/trial.so
run_checked() {
    nice -n 18 flock -w 24 build/continuation-1229/cpu.lock bash -ec '
        read -r t < /sys/class/thermal/thermal_zone0/temp
        ((t < 75000)) || exit 75
        exec "$@"
    ' _ "$@"
}
run_checked bash -ec 'grep "cub/" engines/gameking/portable/inputs.sha256 |
    (cd build/gameking-portable/sources && sha256sum -c -)'
link_gamecom() {
    local obj=$1 name=$2
    shift 2
    run_checked g++ -std=c++17 -Wall -Wextra -Werror -Wpedantic -fPIC "$@" \
        -I"$cub" -c "$port/gamecom.cpp" -o "$d/$name.o"
    run_checked g++ -shared -Wl,-z,defs "$@" -o "$d/$name.so" "$d/$name.o" \
        "$obj"/{machine,sm8521,audio}.o build/tiger-check/{sharp,segments,microvision,brick}.o \
        "$old"/{core65,cpu-*,epoch*,hartung,src-machine.cpp,timetop}.o \
        build/review-segments-agent/obj/liblcd.a -lz -lm
}
link_gamecom build/gamecom-check/bin trial -O1
run_checked python3 -B tools/gameking-probe/test_gamecom_restore.py --lib "$d/trial.so" --previous "$base"
run_checked python3 -B tools/gameking-probe/test_gamecom.py --lib "$d/trial.so"
run_checked python3 -B tools/gameking-probe/test_previous.py "$base" "$d/trial.so"
link_gamecom build/gamecom-check/diagnostic sanitized -O0 -g1 \
    -fsanitize=address,undefined -fno-omit-frame-pointer -fno-sanitize-recover=all
run_checked env LD_PRELOAD="$(gcc -print-file-name=libasan.so)" \
    ASAN_OPTIONS=detect_leaks=0:abort_on_error=1 UBSAN_OPTIONS=print_stacktrace=1 \
    python3 -B tools/gameking-probe/test_gamecom_restore.py --lib "$d/sanitized.so" --previous "$base"
```

The test runs a DAC ramp, a held DAC value with repeated output gating,
both wavetable channels separately, noise, all three generators together
and four clip cases. The latter include the bank 14 sample rate, system
and cartridge wraparound, changed slot selection, overwritten guest
arguments and the maximum stream length. Each program saves after three
frames. It compares all 200 × 160 pixels, 1,600 signed sample values and
the complete checkpoint per frame against uninterrupted execution for
eight frames. A fresh process reopens each card and compares the SHA-256
of the same sequence. Cold boots set the RTC from the host, so snapshot
hashes from unrelated starts need not match.

All ten programs passed in-process and fresh-process replay. Malformed
audio tags, non-finite values, excessive counters, conflicting LCD page
state, invalid clip positions and sources with recomputed outer CRCs were
rejected before the live state changed. The legacy load, upgrade, downgrade,
second upgrade and battery checks passed. The existing Game.com probe
also passed all six image sizes, both slots, keys, pen, PCM, SRAM and
state validation. ASan and UBSan reported no errors with leak checks
disabled.

No global package tests, real firmware, retail game, Android build, JNI
playback, speaker, device, library migration or release was tested.
Sample equality was checked within the same host build. Other targets,
floating-point implementations and future changes to the pinned
serializer or mixer need separate verification.
