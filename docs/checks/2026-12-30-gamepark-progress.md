# Xump on GP2X Wiz after the formatted output fix

30 December 2026 · #88 and #161 · Linux x86-64, Python 3.12.3 · local only.
The checkout started at `ea2e19e7d13a` on shared `main`. The portable host,
ARM adapter and [replay tool](../../tools/gp2x-probe/replay.py) matched
`aadb2624669b9a772b444e097be2f7ff1e9899ca`. No compilation or change to
the engine, save format or app.

**Wiz CONTINUE reopened level 03 from the game's own files.** The
263-point entry survived. A second exit rewrote the settings to a
shorter file and a fresh process read the new music volume. Xump
persisted both changes only after confirming EXIT in its main menu.

## Edition and host

The [earlier Linux test](2026-12-29-gamepark-portable.md#player-supplied-software-on-linux)
reached six points in level 01 on Wiz. I used the same authorized
[Retroguru Xump](https://www.retroguru.com/xump/) for Wiz. `xump/xump.txt`
identifies version 1.00, July 2014, freeware with rights retained by the
team. The ZIP matched the original pin. All eight GPH1 members matched
their corresponding ZIP entries byte for byte. The pack contains a
331-byte, 22-line `xump.cfg` with no `last_pw` field. It has no `xump.hi`.
The [Caanoo edition](2026-12-30-caanoo-level.md) came with both files.

| Private input | SHA-256 |
| --- | --- |
| Wiz ZIP | `2c4c713121084fc8ffc5bd09084abcf6d774a2ba2e84659d0c7f11552428063d` |
| ARM program `xump/xump_wiz` | `1346b2af90f221635e2616ba85b0e7b4720b6553b1b92e9ebf232951aaccf4cd` |
| Imported GPH1, shelf 57, CRC-32 `5e4d3182` | `7fbf9bba91f2be0ec84ddeb768d5f4f469b6fba04343327e4a97af7561575285` |
| GSS1 before tick 550 | `74b1c700ea9d98222d1e93db12d9e7b6745c6ffbb6b9333f4c7c4dbcec8144db` |
| Seed XRGB | `012b108167baf72c57b2ff5385f72ef06fc941e21278fd253868eb0986212920` |
| [Final direct library](2026-12-30-caanoo-level.md#signed-field-width) | `ed39656a88c7b9ee2bbb3204765135c31e62b49643b172b65b1d4d80b64fe648` |
| [Earlier direct library](2026-12-30-linux-play.md#linux-host) for exit only | `952a2ae743a53281dbc5453df8eb287198151e1e03aaae3f29407def1d9c3b2c` |

## Digital input and progress

All game input used injected Wiz button bits. The package specifies 6 for
Right, 2 for Left, 4 for Down, 0 for Up, 13 for start/confirm and 15 for pause.
The [Wiz input path](../../engines/gp2x/portable/input.cpp) passes those
bits through. The readme labels pause START. I used the configured bit.
The seed's checksum, model and game CRC matched and its overlay was empty.

- Holding Right from tick 550 through 651 cleared level 01. The picture
  saved before 660 showed 10 points, four lives and WELL DONE. Two
  presses of bit 13 opened the password prompt and then level 02 with 127.
- Right for 17 ticks went off the top platform. The loss screen showed
  three lives. Confirming returned to the password screen. Directions
  alone left that screen up. Another confirmation started the retry.
  Eight ticks of Right stopped on the corner. Down, Right and Down
  cleared the board with 148 points and four lives.
- The next password screen led to level 03 with 263 points at 1163.
  Pause, Right, Right selected MAIN MENU via RESTART. Confirming
  opened NEW HIGHSCORE. Up, Right, Down and confirm entered `Z0`.
  At 1275 the score was fourth. After another confirmation, Up wrapped
  from RUN XUMP to EXIT. The save directory still had no `gph.files`.

## Mixed records on exit

I used copies of the same menu slot before 1304 with both libraries.
Both saved identical checkpoints at 1307. Confirming EXIT at 1309
stopped the guest at 1310 with no engine error, including on replay.
The host reports a stop, without a process exit code. Each pair
matched on all four replay ticks starting at 1307, including the
presentation decisions, serials, fresh frames and 800 stereo pairs
per tick at 48 kHz. Both libraries produced continuation SHA-256
`3375a9f0e90fe03f7c599a769734a31e7688b19e4e20d8f6b571b19e4151d13f`.
Three of the four PCM blocks had nonzero samples.

| Result | Earlier host | Final host |
| --- | ---: | ---: |
| Binary `xump.hi` | 66 bytes | 66 identical bytes |
| Text `xump.cfg` | 0 bytes | 344 bytes, 23 lines |
| Entire `gph.files` | 117 bytes | 461 bytes |

The Wiz executable imports `fprintf`, `fwrite` and `fread`. Its in-memory
settings templates include integer values and `last_pw=%s`. With the
[formatter](../../engines/gp2x/portable/abi.cpp) and [file writer](../../engines/gp2x/portable/files.cpp)
from the fix, the fourth line held the level 03 password from the game.
Removing that single 13-byte line reproduced every byte of the original
configuration. The score file contained six little-endian 32-bit scores
followed by six seven-byte name fields. These are two separate files in
one game overlay. The [earlier generated test](2026-12-30-caanoo-level.md#same-exit-after-the-fix)
covers mixing formatted and binary writes on a single open stream.

The paired exits produced byte-identical copies of each respective
[GSF1](../../engines/gp2x/portable/storage.cpp). Both CRCs passed.
The old SHA-256 was
`3e43f46e6de0e5f56e64bb060b54f439cfa0732b666fe94e9c002d75d180e9c8`.
The new SHA-256 was
`3cd9652ab87a098d56e1f3535b99580c546326a7171bebfa319b15c219475a5d`.

## Cold progress

A separate process opened the verified pack with only a copy of the
461-byte file. The first new slot was made before tick 85 of that boot.
The [offline verifier](../../tools/gp2x-probe/progress.py) skips the
embedded file data, machine state, imports and sample bank before reading
compressed guest RAM pages. All 42 name bytes at `0xd487c` and all 24
score bytes at `0xd48a8` matched the new file in both the pre-exit menu
and the fresh boot. The fourth record was 263 and `Z0` (zero). These
addresses apply to this Wiz executable only.

Down selected CONTINUE at 296. Confirming showed the level 03 password
without typing it. All 307,200 XRGB bytes at 308 matched the frame before
1150 of the first session. Confirming again started the same level
with **zero points and three lives**. At ticks 1163 and 330 of the two
sessions the HUD differed. All 31 occupied 16 × 16 cells, including the
character, matched. The SHA-256 of those cells in probe order was
`23c9bcfa39cab4ee4e688b3eedef3aae282287b4d6619f51a8a1298c24c6f69d`.
After Right and then Down the display at 438 showed two points, three
lives and 17 on the timer.

## Replacing the configuration

I paused at 440, returned to MAIN MENU and opened SETTINGS. One Left
press changed MUSIC VOLUME from 100 to 090. After EXIT TO MENU, both
the regular and replay processes closed with the previous 461-byte
overlay still on disk. The new value was already in the checkpoint.
Confirming EXIT at 600 stopped the guest without an error in both runs.
The two outputs matched. `xump.cfg` shrank to 343 bytes. Only
`mus_volume=100` changed to `mus_volume=90`. The remaining text including
the password matched exactly, with no leftover byte. The full score
file stayed identical. The 460-byte GSF1 SHA-256 was
`b603800e2405db25b673207c613aa13b5e528af913e701610191c20c99aedaf5`.

I started another fresh process with this shorter overlay alone beside
the pack. The same six names and scores were present again. Comparing
the two new boots just before tick 85 found exactly one changed byte
among the saved RAM pages below 1 MiB. The 32-bit value at `0x55338`
changed from 100 to 90, matching the before and after settings slots.
This checks a guest setting in memory. Neither the second settings
screen after reopening nor audible volume was checked.

**Remaining gameplay limitation.** Return to the title and confirm
Xump's EXIT to persist changes. Closing this host at the menu after
registering the score produced no game files. After changing the
volume it retained the previous files. A manual GSS1 checkpoint can
still contain the new state. CONTINUE restores the level with a fresh
score and lives. It does not resume a move. The rest of level 03 and
progress after a game over remain untested.

## Reproduction

Run in Bash from the checkout root with the retained inputs. Use a fresh
private work directory. The guard applies to each invocation separately.
`play_wiz` takes the output name, parent, first tick, checkpoint tick
and exclusive end. It starts from the parent's checkpoint, even when
the parent ran past that point. A start of zero uses the parent's
`gph.files` alone. Each `--press` is a start tick, bit and duration.
Captures are taken after the specified zero-based tick.

```bash
set -eo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
mkdir -p "$d/park-cross"
w=$(mktemp -d "$PWD/$d/park-cross/check-XXXXXXXX")
export TMPDIR="$w"
pack="$PWD/$d/import-rnXiXRny/wiz.gph"
seed="$PWD/$d/run/wiz2"
fixed="$PWD/$d/caanoo-level/check-width/final.so"
lib="$fixed"
park_leaf() {
    if pgrep -x godot >/dev/null; then return 1; fi
    python3 -B "$d/gentle.py" taskset -c 3 "$@"
}
play_wiz() {
    local name="$1" parent="$2" start="$3" save="$4" end="$5"
    shift 5
    local from=()
    if [[ "$start" == 0 ]]; then
        from=(--files "$w/$parent/saves/gph.files")
    elif [[ "$parent" == old ]]; then
        from=(--seed "$seed" --start "$start")
    else
        from=(--seed "$w/$parent" --start "$start")
    fi
    park_leaf python3 -B -S -u tools/gp2x-probe/replay.py "$lib" "$pack" "$w/$name" \
        "${from[@]}" --slot "$save" --end "$end" "$@" | tee "$w/$name.log"
}
play_wiz across old 550 660 662 --press 550 6 102 --capture 582 --capture 628 \
    --capture 647
play_wiz second across 660 727 729 --press 663 13 6 --press 684 13 6 --press 701 6 17 \
    --capture 675 --capture 696 --capture 715
play_wiz retry second 727 805 807 --press 729 13 6 --press 744 6 8 --press 762 4 39 \
    --capture 742 --capture 759 --capture 785
play_wiz corner retry 805 889 891 --press 807 13 6 --press 821 6 8 --press 838 4 40 \
    --capture 816 --capture 836 --capture 872
play_wiz row corner 889 1015 1017 --press 889 6 128 --capture 951 --capture 990
play_wiz win row 1015 1150 1152 --press 1015 6 52 --press 1080 4 40 --press 1137 13 6 \
    --capture 1078 --capture 1122 --capture 1135 --capture 1145
play_wiz menu win 1150 1223 1225 --press 1152 13 6 --press 1167 15 5 --press 1181 6 5 \
    --press 1194 6 5 --press 1208 13 5 --capture 1163 --capture 1177 --capture 1189 \
    --capture 1204
play_wiz name menu 1223 1304 1306 --press 1224 0 5 --press 1237 6 5 --press 1250 4 5 \
    --press 1264 13 6 --press 1279 13 6 --press 1294 0 5 --capture 1261 \
    --capture 1275 --capture 1290
play_wiz exit name 1304 1307 1325 --press 1309 13 6 --expect-exit
lib="$PWD/$d/linux-play/caanoo.so"
play_wiz before name 1304 1307 1325 --press 1309 13 6 --expect-exit
lib="$fixed"
play_wiz boot exit 0 85 87 --capture 79
play_wiz title boot 85 252 254 --press 142 13 10 --press 216 13 5 --capture 198 \
    --capture 238
play_wiz continue title 252 334 336 --press 270 13 5 --press 285 4 5 --press 300 13 6 \
    --press 319 13 6 --capture 281 --capture 296 --capture 308 --capture 312 \
    --capture 330
play_wiz advance continue 334 449 451 --press 334 6 54 --press 399 4 27 \
    --press 440 15 5 --capture 398 --capture 418 --capture 438
play_wiz settings advance 449 536 538 --press 451 6 5 --press 465 6 5 \
    --press 479 13 6 --press 495 0 5 --press 508 0 5 --press 521 13 5 --capture 489 \
    --capture 516 --capture 532
play_wiz volume settings 536 583 585 --press 539 2 4 --press 552 0 5 --press 566 13 5 \
    --capture 549 --capture 562 --capture 579
play_wiz rewrite volume 583 598 620 --press 585 4 5 --press 600 13 6 \
    --capture 596 --expect-exit
play_wiz reopen rewrite 0 85 87
park_leaf python3 -B -S tools/gp2x-probe/progress.py "$pack" "$w"
```

## Local evidence and scope

Under `build/continuation-1229/park-cross/`, `inputs.log`, `old-pin.log`,
`provenance.log` and `investigate.log` identify the inputs and guest
formats. `commands`, the named run directories and matching logs retain
the input schedule, XRGB, checkpoints, game files and replay comparisons.
`record.log`, `regression.log`, `rewrite-data.log`, `comparison.log`,
`verify.log` and `validate.log` cover the byte comparisons. All 18
segments matched their replay tails. Most were only two ticks, with
longer tails on the three exit comparisons. The counts are simulated,
without a real-time speed measurement. `cpu.log` records the separate
guarded jobs.

Only this Wiz edition ran. No F100, Caanoo, full game, actual controller,
Android, JNI, Show FPS, device, backup, legacy card, upgrade, distribution
or live release check. No game data or captures accompany the source.
