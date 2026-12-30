# Caanoo level 02 and saving progress in Xump, 30 December 2026

Local x86-64 Linux check for #88 and #161. The standalone player cleared
level 02 with **146 points and five lives**. A fresh process loaded the
next password screen and entered **level 03 with 260 points**. After
the file output fix, CONTINUE reopened level 03 from Xump's own files
with a fresh score and three lives. The 260 points remained on the
high score list. This continues the [previous run](2026-12-30-linux-play.md)
from its turn checkpoint. The [earlier private Retroid build](2026-11-29-caanoo.md)
used a different engine.

## Starting point

The user-supplied Retroguru Xump v1.00 for Caanoo (July 2014) stayed
private. The ZIP, ARM executable, imported GPH1 and direct Linux library
SHA-256 values matched the [previous inventory](2026-12-30-linux-play.md#inputs).
At `0c87b84dce1b` the portable GamePark sources and shared ARM adapter
still matched `2a8f6c44124d`. The initial runs reused `linux-play/caanoo.so`
and [replay.py](../../tools/gp2x-probe/replay.py) from `94f31978`.
The host used Python 3.12.3. No JNI or audio output device was involved.

The working pack, GSS1 and 320 × 240 framebuffer were separate copies.
The seed before tick 655 had 346 presentations, 126 points, four lives
and a downward axis of 32767. Its SHA-256 was
`fd1943f804846e4daa750976e9a91f1fabe0082ac3c537bdb7d06fc83c3367fe`.
The GSS1 checksum passed and its model and game identity matched shelf
58 and CRC-32 `a982af0c`. No guest files were present in that slot.

## Controller and progression

All new inputs used injected digital bits at the host API. The
[Caanoo adapter](../../engines/gp2x/portable/input.cpp) converts direction
bits to axes. No stick sweep or level 01 replay was needed.

- At tick 660 the first checkpoint still held Down and button 8
  (guest mask `0x100`, Y = 32767). In a branch, B (bit 13, guest
  button 2) overlapped Down at tick 665. The game displayed PAUSED.
  At 672 the checkpoint held B alone with both axes centered.
- Holding B through tick 685 and releasing left the same pause picture
  through tick 705. The checkpoint before 704 had no button, axis or
  pending event. A separate press of bit 9 resumed play at 127 points.
- From that released checkpoint the player crossed the long row,
  reached the far corner at 142 and turned down. The checkpoint before
  921 still held Down at 145. After release at 926, tick 933 showed
  WELL DONE, 146 points, 14 on the timer and five life icons.
- In a separate continuation from 921, bit 12 left the result prompt
  visible through 956. Two B presses opened the next password screen
  and entered level 03. The first frame inspected on the new board
  at 986 showed 260 points, five lives and 19 on the timer.

## Leaving the game

The second pause came during a rightward move on level 03. Two Down
presses left RESUME visible. Right selected RESTART and Left restored
RESUME. Two successive Right presses reached MAIN MENU. Confirming
with B opened NEW HIGHSCORE at 260. Up, Right, Up entered `ZZ`. After
B the sixth row showed 260 and ZZ. Another B returned to RUN XUMP and
Up wrapped to EXIT. These actions use Xump's own menus.

There was still no `gph.files` at the menu. Confirming EXIT at 1157
stopped the guest on 1159 with no engine error, both before and after
restoring the slot at 1155. The API does not report a process exit code.
Both save directories contained an identical 117-byte GSF1 with a
valid checksum. The sixth record of the 66-byte `xump.hi` changed
from 157 to 260 and the new name matched the display. But `xump.cfg`
had **zero bytes**. The empty file shadows the 392-byte, 28-line
configuration in the read-only pack.

The executable imports both `fwrite` and `fprintf`. The saved process
contained integer and string templates for settings including
`last_pw`. Opening a file for replacement truncated it. In the original
[ABI adapter](../../engines/gp2x/portable/abi.cpp), `fprintf` returned
zero without writing anything. The binary score writer was unaffected.

The fix shares the bounded guest formatter with `sprintf` and `snprintf`.
It passes the resulting bytes through the [overlay writer](../../engines/gp2x/portable/files.cpp)
used for `fwrite`, without a trailing terminator. No host format string,
path or stream comes from the guest. This covers simple integer, string,
character and literal percent conversions. Limits include ten argument
words for `fprintf`, a 256-character field width, 4,096-byte string reads
including the terminator and 8,192 bytes of output. Unsupported conversions
such as floating point fail the individual call before writing. A series
of independent calls is not an atomic replacement of a game file.

## Same exit after the fix

On the original library the [small ARM regression](../../tools/gp2x-probe/check.py)
failed with a zero-length marker. On the new one it passed. The guest
checks a seven-byte formatted write, rejection of a floating-point
conversion and a two-byte `fwrite` at the same cursor. The host checks
the entire GSF1 including the checksum.

The initial fixed library SHA-256 was
`9f208252b2b08bdc975df0ca7044756891e55d9e4143def93dec6fc2205c9a60`.
Both libraries loaded copies of the same menu slot at 1152. The new
slots at 1155 matched byte for byte. Both pairs of processes stopped
on tick 1159 and produced the same five-tick video and audio digest
`98ade83b42b7c55d2894a0766a488ba20f51368cfe4a37fda99c880973ab0f45`.
Four PCM blocks contained nonzero samples. The exit block was silent.

| Saved data | Original host | Fixed host |
| --- | --- | --- |
| Sixth score | 260, ZZ | 260, ZZ |
| `xump.hi` | 66 bytes | All 66 bytes identical |
| `xump.cfg` | Empty | 392 bytes, 28 lines |
| `gph.files` | 117 bytes | 509 bytes |

The two independent fixed exits wrote identical files. Only zero-based offsets
50, 52 and 53 of the configuration differed from the packaged defaults.
They belong to `last_pw`, which now matched the level 03 password
displayed by the game. The fixed GSF1 SHA-256 was
`d8a10c61a39bf29eb83a313e3c21d15a0e3e7f33b0bdc0e0ec6a295bf193484e`.
The change does not recover data lost from an earlier empty configuration.

## Signed field width

An added ARM guest call exposed a formatting bug in the first fix.
`%04i:%3d` produced `00-7:  4`. The final formatter writes `-007:  4`
and reports eight bytes. The regression now checks those bytes in the same
marker, following the rejected conversion and preceding the two-byte
`fwrite`. The updated host library SHA-256 is
`ed39656a88c7b9ee2bbb3204765135c31e62b49643b172b65b1d4d80b64fe648`.
After recompiling only `abi.cpp` and relinking, the marker passed. From
the same Xump slot at 1152, both exits at 1159 matched the initial fix's
five-tick continuation and produced the identical 509-byte file. The
original cold boot and extended totals below used the first fix.
See `before-width.log` and `check-width/verify.log` in the evidence folder.

## Cold start with game files only

A new process started from the same pack and a copy of the fixed
`gph.files`. It had **no prior slot or framebuffer**. To stay within
the per-command CPU limit the tool then made new checkpoints during
this boot, starting at tick 100. Down selected CONTINUE and B opened
the password screen. No code was typed. Both full frames at 276 and
283 matched the previous session's captures at 968 and 974 respectively.

B started level 03 with **zero points and three lives**. The timer
read 20 at tick 293. Comparing that screen to tick 986 of the first
session gave an exact match for all 31 occupied 16 × 16 cells including
the character. The HUD and the 209 background cells below it differed.
The comparison used zero-based tile coordinates in the 320 × 240 image.
Row 5 has columns 3–4 and 15–16, row 6 has 3–16, rows 7–10 have
column 9, row 11 has columns 3–9 and row 12 has 3–4.

In a branch from the new password slot, the player crossed the grey
tiles and moved down. A fresh process resumed this move at tick 368.
The first point appeared by 374. After release the character stopped
on the path. B paused the game again. In a longer branch from 368 the
player reached the corner at four points and turned left. At 440
the display showed six points and three lives.

Selecting MAIN MENU with six points skipped the name and high score
screens. To check what the game had actually loaded, the local reader
skipped the GSS1 file overlay, CPU state, imports and sample bank and
read the decompressed guest RAM pages. The 42 name bytes at `0xcb714`
and six little-endian 32-bit scores at `0xcb740` matched the two parts
of the original `xump.hi` in the first session at 975. At 1152 they
matched the new file. The new session had those same updated arrays at
250, 471 and 497, including ZZ and 260 in sixth place. These locations
apply only to this executable and run. The second EXIT at tick 500
left the entire 509-byte GSF1 unchanged in both processes.

## Cold comparisons

All 19 comparisons matched across **350 replay ticks**, 197 presentations
and 280,000 stereo sample frames at 48 kHz. Of 350 audio blocks, 338
contained a nonzero sample. The counts include overlapping branches
and the controlled exit comparison on both libraries. They do not
measure real-time speed.

| Host | Comparisons | Replay ticks | Presentations | Nonzero PCM blocks |
| --- | ---: | ---: | ---: | ---: |
| Original, through first EXIT | 12 | 231 | 131 | 229 |
| Fixed, same EXIT and subsequent boot | 7 | 119 | 66 | 109 |

Two negative controls checked the new probe behavior. With identical
video and audio on exit, comparing the original 117-byte save against
the corrected one failed with `Cold replay game files differ`. Moving
away from EXIT at 1152 and letting the replay reach its limit failed
the required exit check. Without `--expect-exit` a guest stop still
fails the run.

## Reproduction

Use the verified local inputs above from the repository root. Keep
work directories private. The following setup uses the workstation's
single-CPU wrapper for each step separately.

```bash
set -eo pipefail
umask 077
d=build/continuation-1229
source "$d/environment"
mkdir -p "$d/caanoo-level"
w=$(mktemp -d "$d/caanoo-level/check-XXXXXXXX")
export TMPDIR="$PWD/$w"
leaf() { python3 -B "$d/gentle.py" taskset -c 3 "$@"; }
old="$d/linux-play/caanoo.so"
new="$w/fixed.so"
leaf cp "$d/import-rnXiXRny/caanoo.gph" "$w/caanoo.gph"
mkdir -p "$w/seed/saves"
leaf cp "$d/linux-play/turn/saves/slot.gphstate" "$w/seed/saves/"
leaf cp "$d/linux-play/turn/saved.xrgb" "$w/seed/"
probe=tools/gp2x-probe/replay.py
branch() {
    local lib=$1 out=$2 from=$3 start=$4 slot=$5 end=$6
    shift 6
    leaf python3 -B "$probe" "$lib" "$w/caanoo.gph" "$w/$out" \
        --seed "$w/$from" --start "$start" --slot "$slot" --end "$end" "$@"
}
branch "$old" pause seed 655 660 679 --press 655 4 9 --press 656 8 10 --capture 659
branch "$old" action pause 660 672 694 --press 660 4 6 --press 660 8 2 \
    --press 665 13 10 --press 682 9 6 --capture 665 --capture 693
branch "$old" neutral action 672 704 723 --press 672 13 14 --press 706 9 6 \
    --capture 685 --capture 705 --capture 722
branch "$old" cross neutral 704 810 823 --press 704 9 6 --press 716 6 107 --capture 809
branch "$old" finish cross 810 921 946 --press 810 6 65 --press 885 4 41 \
    --capture 884 --capture 920 --capture 933
branch "$old" third finish 921 975 995 --press 921 4 4 --press 941 12 6 \
    --press 959 13 6 --press 980 13 6 --capture 956 --capture 968 --capture 974 --capture 986
branch "$old" options third 975 1018 1044 --press 976 13 6 --press 987 6 29 \
    --press 1011 13 5 --press 1023 4 6 --press 1036 4 5 --capture 1008 --capture 1043
branch "$old" choose options 1018 1041 1055 --press 1019 6 5 --press 1030 2 5 \
    --press 1043 0 6 --capture 1023 --capture 1040
branch "$old" leave choose 1041 1062 1094 --press 1042 6 5 --press 1053 6 5 \
    --press 1066 13 6 --capture 1059 --capture 1077
branch "$old" name leave 1062 1114 1140 --press 1063 13 5 --press 1080 0 5 \
    --press 1093 6 5 --press 1104 0 5 --press 1117 13 5 --capture 1113 --capture 1123
branch "$old" main name 1114 1152 1162 --press 1114 13 5 --press 1131 13 6 \
    --press 1145 0 5 --capture 1127 --capture 1151
branch "$old" exit main 1152 1155 1195 --press 1157 13 6 --expect-exit
```

Each branch starts at the named **slot**, even when the parent also ran
further for comparison. Ticks start at zero. `--press` takes a start,
bit and duration. The slot is before the specified tick and the end
is exclusive. The replay checks the stored picture immediately after
loading, then hashes tick numbers, presentation flags and counts, fresh
XRGB frames and the stereo PCM blocks. From the `name` run on, the
updated tool copies the save directory at checkpoint time, before any
later write. The cold process uses that copy. The tool also compares
the final presence and bytes of `gph.files` separately from the digest.

Only two host objects needed recompilation. The header adds a function
declaration outside the state and guest structures. GCC 13.3.0 linked
the other [previously checked objects](2026-12-30-linux-play.md#linux-host)
after their SHA-256 values matched the retained inventory.

```bash
for unit in files abi; do
    leaf g++ -O1 -DNDEBUG -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden \
        -std=c++17 -Wall -Wextra -Iengines/arm/sky -c "engines/gp2x/portable/$unit.cpp" \
        -o "$w/$unit.o"
done
leaf g++ -shared -Wl,-z,defs,--gc-sections "$d/arm-mixer/after-arm.o" \
    "$w/abi.o" "$d/bin2"/{audio,codecs,devices}.o "$w/files.o" \
    "$d/bin2"/{input,loader,machine,storage,tasks,video}.o -o "$new" -lz -lm
# The old library must fail on the empty marker.
if leaf python3 -B tools/gp2x-probe/check.py "$old" Board.test_formatted_file; then
    exit 1
else
    test "$?" -eq 1
fi
leaf python3 -B tools/gp2x-probe/check.py "$new" Board.test_formatted_file
branch "$new" fixed-exit main 1152 1155 1195 --press 1157 13 6 --expect-exit
leaf cmp "$w/exit/continuation.sha256" "$w/fixed-exit/continuation.sha256"
leaf cmp "$w/fixed-exit/saves/gph.files" "$w/fixed-exit/cold-saves/gph.files"
leaf python3 -B "$probe" "$new" "$w/caanoo.gph" "$w/boot" \
    --files "$w/fixed-exit/saves/gph.files" --slot 100 --end 108
branch "$new" title boot 100 250 263 --press 170 8 10 --press 240 13 6 --capture 249
branch "$new" continue title 250 284 313 --press 253 4 6 --press 269 13 6 \
    --press 290 13 6 --capture 262 --capture 276 --capture 283 --capture 293
branch "$new" score continue 284 368 397 --press 284 13 6 --press 295 6 49 \
    --press 355 4 17 --press 386 13 6 --capture 367 --capture 374 --capture 384 --capture 393
branch "$new" table score 368 471 502 --press 368 4 37 --press 415 2 17 \
    --press 441 13 6 --press 451 6 5 --press 462 6 5 --press 475 13 6 \
    --capture 415 --capture 440 --capture 470 --capture 483
branch "$new" close table 471 497 522 --press 472 13 5 --press 486 0 5 \
    --press 500 13 6 --expect-exit --capture 496
leaf cmp "$w/third/968.xrgb" "$w/continue/276.xrgb"
leaf cmp "$w/third/974.xrgb" "$w/continue/283.xrgb"
leaf cmp "$w/fixed-exit/saves/gph.files" "$w/close/saves/gph.files"
```

## Evidence and limits

Private evidence remains under `build/continuation-1229/caanoo-level/`.
`inputs.sha256` identifies the retained originals, `reuse.log` the reused
objects and `commands` the exact capture lists. `review.log` covers all
19 digests, GSS1 counters and checksums and the final unchanged input
hashes. See `before.log`, `after.log`, `exit-records.log`, `fixed-result.log`
and `negative.log` for the regression. `code.log` records the initial
full playfield mismatch. `board.log` and `rank.log` cover the tile and
guest RAM comparisons. No game data, saves or images accompany the source.

This is one local Caanoo edition. The rest of level 03, a full playthrough,
other games, F100 and Wiz behavior with this change remain unverified.
No Android build, physical controller, device, audible playback, Show FPS,
app lifecycle, shared audio frontend, distribution or live release check.
