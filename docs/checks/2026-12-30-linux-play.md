# Caanoo stick input in Xump, 30 December 2026

Local x86-64 Linux follow-up for #88 and #161. The [29 December
run](2026-12-29-gamepark-portable.md#player-supplied-software-on-linux)
used digital Right and reached 7 points in level 01 by tick 559. This
check branches from a copy of its earlier slot, before tick 440. The
[November Retroid test](2026-11-29-caanoo.md) used a different engine.

## Inputs

[Retroguru's Xump](https://www.retroguru.com/xump/) v1.00 for Caanoo,
July 2014. The local ZIP's `xump/xump/xump.txt` identifies the edition
and describes the game as freeware with rights retained by the team.
It requires written permission for compilations or other media. This
run used the existing authorized copy privately. No game, checkpoint
or capture accompanies the source.

| Local input | SHA-256 |
| --- | --- |
| Caanoo ZIP | `cce9117fc2a988213638416852cb17275dc98fcdcac08925c0b9226a469783c4` |
| ARM executable `xump/xump/xump` | `20bbb13f52f683b36a33b39ae425cda021d871cee791c4a8a6ee34cb1cedaf65` |
| Previously imported GPH1, shelf 58 | `c480c8756d91c3352dcf891a344cb20dc5ac33e26ddee95f7659ad2175a7d026` |
| Original GSS1 checkpoint | `9e0b8c6ad0e258bcf2b11db09b8fca7a4b00ed576bf59a62964c55d8c4045c40` |

All ten packed members matched the ZIP byte for byte. The slot checksum
and pack identity (`a982af0c`, CRC-32) matched. The saved 320 × 240
picture shows 1 point. The slot records 226 presentations and a full
rightward axis value of 32767 from the earlier digital press. A neutral
interval lets that move finish before the new input.

## Linux host

At `2a8f6c44124d` the GamePark native sources were unchanged from
`922b8939`. The cached Linux objects reproduced the [previous host
library](2026-12-30-gamepark-saves.md#existing-linux-jni-library) byte
for byte. For gameplay the same GamePark and codec objects were linked
directly with the [30 December ARM object](2026-12-30-arm-mixer.md#offline-reproduction)
from `arm.c` blob `3701db76b764efe93e2980dec3ec48d55f70a177`.
The ARM header interface was unchanged. All five local SkyEmu and stb
inputs matched the [pins](../../engines/gp2x/portable/prepare.py).
The gameplay library omits the JNI frontend. No compilation, change to
the runtime or change to the common ARM build was needed.

The direct host library had SHA-256
`952a2ae743a53281dbc5453df8eb287198151e1e03aaae3f29407def1d9c3b2c`.
The [replay tool](../../tools/gp2x-probe/replay.py) now accepts
`--axes STEP X Y DURATION` for the Caanoo stick. Each component ranges
from −32767 through 32767. Steps are absolute, zero-based ticks. The
tool sets both components every tick, including at a cold start in the
middle of a hold. Outside the requested intervals it centers the stick.
The [input adapter](../../engines/gp2x/portable/input.cpp) also accepts
digital direction overrides. None were sent in the new runs.

## Level 01

With the stick centered, Xump finished the step already in progress.
The character stayed on the same tile at 1 point from the capture at
tick 455 to the one at 483. The checkpoint before tick 456 records
zero on both axes and no held buttons. Two fresh processes then took
different paths from copies of that checkpoint.

| Tick | X = 24576, Y = 0 | X = 32767, Y = 0 |
| ---: | --- | --- |
| 483 | 1 point, identical to the neutral picture | 4 points, moving right |
| 519 | 1 point, still on the same tile | 7 points |
| 559 | 1 point, two life icons, OUCH | 10 points, four life icons, WELL DONE |
| 567 | OUCH, press a button | WELL DONE, press a button |

The full-right picture at 545 still showed three life icons. The two
checkpoints during the holds recorded their respective X values and
zero buttons. These observations cover two specific inputs. The exact
threshold and physical controller calibration remain unknown.

## Entering level 02

From the full-right checkpoint at 546, releasing at 556 gave the same
picture at 559 as holding through 567. The slot at 571 contained centered
axes. The first six-tick B press (bit 13, joystick button 2 at tick 572)
opened the password screen by 579. It was still there at 618 without
further input. From the same slot, a second six-tick B press at 592
brought up level 02
with 125 points by tick 603. A new process restored the board at 612.

On level 02, full right moved the character from the upper-left tile
one cell to the right. Full down took it onto the blue path. The slot
before 655 stored X = 0 and Y = 32767, with 126 points visible. Release
at 664 let the character reach the corner. Moving right again at 676
raised the score to **130** by tick 705. All four life icons remained.
The initial and restored continuations showed the same turn.

## Cold comparisons

For each row the tool checked the saved screen before executing the next
instruction in a fresh process. It compared SHA-256 over the tick index,
presentation flag, cumulative presentation count, fresh XRGB pixels and
all interleaved PCM blocks. The table counts presentations **after**
loading, including repeated pictures. All six digests matched.

| Run | Replayed ticks, inclusive | Presentations | Nonzero PCM blocks | Continuation SHA-256 |
| --- | --- | ---: | ---: | --- |
| Center | 456–483 | 16 | 28 | `89e4040a343424d209a8572c555a10d199daf5c3a245d3fac38b0dd00267896d` |
| Partial right | 550–567 | 10 | 18 | `3feb50faacf07ac6e22a6889049a309f9215aaa0f3240b2db440a32a8e2106b6` |
| Full right | 546–567 | 12 | 22 | `22784fbd9815019ddfc03340746e8eae47d42a43220dd8cf0c92c7ce51f5d440` |
| First B press | 571–618 | 27 | 48 | `95881ed2ab37cfc4f24bbf36c84bbe9753760d3f733069b801cc97768b910684` |
| Second board | 612–627 | 8 | 16 | `5ace7f1df0ccd61fd450089353ca3f97f10a9a5018d0ea7ac99d483cb77c2b31` |
| Turn | 655–705 | 28 | 51 | `0dc268342cb576494f169e65afd7c4d79179d29f4d4acdde8f75ac82dab679ef` |

These are overlapping branches. Across the 183 replayed ticks, the
host returned 146,400 stereo sample frames at 48 kHz. Each 800-frame
block had at least one nonzero sample. Audio was measured before playback.
The 60 Hz ticks are simulated. The counts do not measure real-time speed.

## Reproduction from the retained Linux inputs

Run in Bash at the repository root with the verified local files above.
The workstation used GCC 13.3.0 and Python 3.12.3. The [previous
instructions](2026-12-29-gamepark-portable.md#player-supplied-software-on-linux)
identify the imported package and the tick-440 seed. The Linux host
objects came from that check and the ARM mixer check. For the latter,
`after-arm.o` matched `bc1d1b50327058377f681215087621a1dfcc1b928b22b08f6573cd930809a588`.
The first link below checks the cached objects against the original
Linux library. The second produces the test library.

```bash
set -eo pipefail
umask 077
d=build/continuation-1229
source "$d/environment"
mkdir -p "$d/linux-play"
w=$(mktemp -d "$d/linux-play/recheck-XXXXXXXX")
export TMPDIR="$PWD/$w"
lib="$w/caanoo.so"
pack="$d/import-rnXiXRny/caanoo.gph"
seed="$d/run/caanoo2"
play_step() {
    python3 -B "$d/gentle.py" taskset -c 3 "$@"
}
play_step g++ -shared -Wl,-z,defs,--gc-sections,-soname,libabyssgp2x_portable.so,-z,max-page-size=16384 \
    "$d/bin2"/*.o "$d/jni.o" -o "$w/input-check.so" -pthread -lz -lm
cmp "$w/input-check.so" "$d/java/libabyssgp2x_portable.so"
play_step g++ -shared -Wl,-z,defs,--gc-sections "$d/arm-mixer/after-arm.o" \
    "$d/bin2"/{abi,audio,codecs,devices,files,input,loader,machine,storage,tasks,video}.o \
    -o "$lib" -lz -lm
play=(python3 -B tools/gp2x-probe/replay.py "$lib" "$pack")
play_step "${play[@]}" "$w/center" --seed "$seed" --start 440 --slot 456 --end 484 \
    --capture 455 --capture 483
play_step "${play[@]}" "$w/right" --seed "$w/center" --start 456 --slot 550 --end 568 \
    --axes 456 24576 0 112 --capture 483 --capture 519 --capture 549 --capture 559 --capture 567
play_step "${play[@]}" "$w/full" --seed "$w/center" --start 456 --slot 546 --end 568 \
    --axes 456 32767 0 112 --capture 483 --capture 519 --capture 545 --capture 559 --capture 567
play_step "${play[@]}" "$w/advance" --seed "$w/full" --start 546 --slot 571 --end 619 \
    --axes 546 32767 0 10 --press 572 13 6 \
    --capture 559 --capture 570 --capture 579 --capture 595 --capture 618
play_step "${play[@]}" "$w/board" --seed "$w/advance" --start 571 --slot 612 --end 628 \
    --press 572 13 6 --press 592 13 6 --capture 591 --capture 603 --capture 611 --capture 627
play_step "${play[@]}" "$w/turn" --seed "$w/board" --start 612 --slot 655 --end 706 \
    --axes 612 32767 0 8 --axes 628 0 32767 36 --axes 676 32767 0 24 \
    --capture 627 --capture 640 --capture 654 --capture 663 --capture 675 --capture 687 --capture 705
```

The ignored evidence directory is `build/continuation-1229/linux-play/`.
It holds the input and object inventories, `inventory.log`, per-run logs
and folders (`center`, `right`, `full`, `advance`, `board`, `turn`),
framebuffer captures and hashes in `panels.log`, and checks of the
checkpoint counters and life icon positions in `observe.log`.
`validation.log` records unchanged SHA-256 values for the six retained
inputs in `inputs.sha256`. The tool rejected a negative start, zero
duration, X = 32768, Y = −32768 and overlapping intervals supplied in
reverse order. Each refusal preceded work directory creation.

This is a manual GSS1 save and load. No `gph.files` overlay appeared in
these runs. A game-native save, legacy card migration, a QEMU checkpoint,
the rest of level 02 and a full playthrough remain unchecked. No Android
build, UI, Show FPS, physical controls, device update, audible output,
distribution review or live release check was performed.
