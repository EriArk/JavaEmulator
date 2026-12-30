# PicoSystem Formula 1 cold start, 30 December 2026

Local Linux 7.0.0-56-generic x86-64 check for #112 and #161, starting at `023d99b0fef7` on
main. A fresh portable probe process opened a copy of the [26 December
save](2026-12-26-board-runtimes.md#picosystem-replacement). Formula 1
showed a high score of **20** and a new race at **0**. The car moved right
and back to the centre. The original and the flushed copy still matched
byte for byte. No runtime change.

## Why the earlier 50 was not the saved score

The local [author release tagged v1.0](https://github.com/joyrider3774/formula1_embedded/releases/tag/v1.0)
has the string `Formula1 v1.1` in both the PicoSystem UF2 payload and
[Main.cpp](https://github.com/joyrider3774/formula1_embedded/blob/d38e675ad625d41b3e782131bc59e38863a94d7d/source/formula1_embedded/Main.cpp#L138-L151).
The cached copies of Main.cpp, game.cpp, savestate.cpp and
PlatformPicoSystem.cpp matched the Git blobs at that tag. The table below
identifies the tested binary independently of the version string.

| Local input | SHA-256 |
| --- | --- |
| PicoSystem_Formula1.uf2 | `5121ed7b7c37feb46f3d3cec41c916b709ea7605d536d189ab841e4b4654acb5` |
| [Source-built guest.rom](../../engines/rp2040-boot/README.md) | `424025ac8f22c269e77ce60465360df5fa4ae728a2bc49711232c68fd380d750` |
| Earlier flash.pages, 4,100 bytes | `88b6a4833bad05c060c73a41937a0dcea52815421f65462ff4ed09c02d629b36` |

In the earlier captures, `17000.xrgb` shows 20/0 and `20100.xrgb` shows
50/50 (high score/current score). The [game loop](https://github.com/joyrider3774/formula1_embedded/blob/d38e675ad625d41b3e782131bc59e38863a94d7d/source/formula1_embedded/game.cpp#L222-L296)
raises the high score in memory during a race. It calls `saveSaveState()`
on entering game over after the third lost life. The [PicoSystem storage
code](https://github.com/joyrider3774/formula1_embedded/blob/d38e675ad625d41b3e782131bc59e38863a94d7d/source/formula1_embedded/PlatformPicoSystem.cpp#L724-L736)
then commits the EEPROM. The [page file](../../engines/picosystem/native/flash.h)
contained sector 4095 with the [seven-byte game record](https://github.com/joyrider3774/formula1_embedded/blob/d38e675ad625d41b3e782131bc59e38863a94d7d/source/formula1_embedded/savestate.cpp#L6-L60)
`db db 14 00 00 00 dd`. The little-endian score is 20. Recomputing CRC-8
over the first six bytes (initial 0, polynomial 0x07) gave 0xdd. The 50
was visible during play. There was no 50-point record in this save.

## One cold race

The [injected sequence](../../tools/picosystem-probe/formula1-cold.seq)
held A from 512 to 1,584 ms and B from 1,392 to 1,504 ms. In this
[edition](https://github.com/joyrider3774/formula1_embedded/blob/d38e675ad625d41b3e782131bc59e38863a94d7d/source/formula1_embedded/game.cpp#L194-L220)
B also steers right. Left was down from 1,616 to 1,712 ms. All times
are multiples of the 16 ms host step.

| Guest ms | Steps returning video so far | Cumulative PCM changes | Display |
| --- | ---: | ---: | --- |
| 960, 1,200, 1,392 | 2 | 5,928 | Same opening credit |
| 1,504 | 3 | 5,928 | 20/0, centre |
| 1,616 | 4 | 5,928 | 20/0, right after releasing B and A |
| 1,792 | 5 | 9,592 | 20/0, centre after releasing Left |

The top 15 rows matched the old 20/0 capture exactly. Only the two car
rectangles changed on the right move, at x 105–140 and 169–204, y 195–230
(887 and 894 pixels respectively). All 240 × 240 pixels matched the
1,504 ms frame again at 1,792 ms. The [probe](../../tools/picosystem-probe/portable.cpp)
checked 86,016 stereo sample frames at 48 kHz and counted level changes
on the first channel. It exited 0 after flush, close and its usual extra
open and flush without stepping. The observed race was on the first open.

## Reproduction with the existing workstation caches

The [colour check](2026-12-30-picosystem-compatibility.md) supplied the
board, PIO and probe objects. The [restart check](2026-12-30-picosystem-followup.md)
supplied the updated CPU object for the MIT pico-emulator pin
`b83786f856eafee9158300234145747169643dec`. The current patch passed
`git apply --reverse --check` against that prepared source. This run
only relinked the existing objects with GCC 13.3.0. Probe SHA-256
`4ac7a39ba8777d491cf775d51a5fd322098899726daea209f8f74e4ea93e4f72`.
Local captures and logs are in `build/continuation-1229/pico-live/`.
The following Bash commands use a fresh directory and require the exact
earlier page file and its 17,000 ms reference frame. Check the input
hashes against the table before running. Keep the original outside the
probe output directory.

```bash
set -eu
source build/continuation-pico/vars
d=build/continuation-1229
source "$d/environment"
fixed=build/continuation-pico-life
game=$cache/PicoSystem_Formula1.uf2
old=build/board-review/final-formula1
python3 -B "$d/gentle.py" sha256sum "$game" "$rom" "$old/flash.pages"
mkdir -p "$d/pico-live"
out=$(mktemp -d "$d/pico-live/run-XXXXXXXX")
export TMPDIR="$PWD/$out"
for i in "${!objs[@]}"; do
    if [[ ${objs[i]} == "$cache/obj/cpu.o" ]]; then objs[i]="$fixed/cpu.o"; fi
done
python3 -B "$d/gentle.py" c++ "${link[@]}" "$s/probe.o" "$cache/machine.o" "${objs[@]}" -lm -o "$out/probe"
mkdir "$out/cold"
cp "$old/flash.pages" "$out/cold/"
python3 -B "$d/gentle.py" "$out/probe" "$rom" "$game" "$pr/formula1-cold.seq" "$out/cold"
python3 -B "$d/gentle.py" cmp "$old/flash.pages" "$out/cold/flash.pages"
python3 -B "$d/gentle.py" cmp -n 14400 "$old/17000.xrgb" "$out/cold/1504.xrgb"
python3 -B "$d/gentle.py" cmp "$out/cold/1504.xrgb" "$out/cold/1792.xrgb"
python3 -B "$d/gentle.py" sha256sum -c - <<HASHES
e2b99a5e4f726b93dda0109f1a22f057e66fe1a861510493223036f721f24970  $out/cold/1504.xrgb
06f7dec1ffd98f51c81270357ad0a7f96de6cbd67333340b4e6ff7f437b6b22a  $out/cold/1616.xrgb
HASHES
```

This run reused game-owned flash from an earlier portable build. It did
not finish another race, save a new high score, restore live CPU state
or test DERP migration. No full rebuild, Android, device, physical input,
audible playback, Show FPS, backup, release or live upstream checks.
No downloads, game assets or saves added to the repository.
