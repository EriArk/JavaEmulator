# Crazy Cobra V2 clears level 002 and opens Arena, 30 December 2026

Independent ExEn player on Linux x86-64 for #60 and #161. The
[previous check](2026-12-30-exen-compat.md#host-results) reached a moving
snake on level 002. This check starts with its saved game and uses the
132 × 176 LCD at normal speed. The unmodified player collected all ten
pills, saved through the guest dialog and opened level 003 from EEPROM.
**A later Arena slot failed to load.** A private change to the EXP2
reader recovered it. The [subsequent integrated fix](2026-12-30-exen-math.md)
also covers the earlier EXP1 writer. The comparisons here use the
original engine and the first, EXP2-only experiment.

## Starting card

The [old VM checkpoint](2026-12-29-exen-runtime.md#what-ran) opens on
level 001. Neither that slot nor a plain seed was loaded. Each
[host process](../../tools/exen-probe/level.cpp) copies its inputs to a
new card before opening a Session. The two different 2,064-byte EEP1
files explain why the choice of starting directory matters.

* The copy from `build/continuation-exen/verified/data/cpp/portable`
  matched `build/continuation-exen-1230/cobra/portable` byte for byte,
  SHA-256 `d551570ef0f32e8dfd837b12338f446aad3bd642b0ddecf9d42aa5d79bc3948a`.
  Both directories had already been used for `continue`. The first
  trial unexpectedly selected 001 (`2c4893f4`) and ran to 15,625 ms.
  I excluded it and added a selector check before entering the game.
* The separate [prior replay](2026-12-30-exen-compat.md#reproduction)
  under `build/continuation-exen-1230/original/portable` had stopped
  after saving the next stage. Its EEP1 SHA-256 was
  `df0c0c0e687b12176bfe729232f90d39be4cf9ab86affafde559df5393f69c9a`.
  Both files passed the EEP1 checksum and EXN and simulator identity
  checks. Their payloads differed only at offsets 144, 148–150, 289
  and 298 in the 300-byte game context beginning at payload offset 608.

The owner's unmodified `CrazyCobra.GameTopLevel` (100,192 bytes) and
V2 simulator (405,504 bytes) matched the [original pins](2026-12-29-exen-runtime.md#inputs-and-scope)
and their private copies. The player reads the simulator as data. No
Handyplay files or new downloads were needed. The starting
checkout was `563869d43275` on `main`, portable tree `0a628523cd97`.
The 12 [cached objects](2026-12-30-exen-followup.md#reproduction),
12 corresponding sources and two headers matched the
[prior manifest](2026-12-30-exen-outcome.md#evidence-and-focused-reproduction).

## Input conventions

The first tick is 0. Each tick lasts 125 guest ms. A press at tick
`n` starts at `125 × n` ms and ends three ticks later. The displayed
frame for tick `n` is sampled at `125 × (n + 1)` ms. The host sends
keys through [Session](../../engines/exen/portable/session.cpp).
The field has 14 columns and 11 rows of seven-pixel cells, starting at
LCD pixel (17, 49). Cell coordinates start at (0, 0) at the top left.

## Level 002 on the unchanged player

The first four presses of 5 opened the level selector (`492a3518`),
the Classic banner (`b2c65bef`) and the field (`7c5b7ad1`). These raw
LCD CRC32 values matched the earlier run. The previous observation
ended at tick 83. The snake had already taken the pill at (8, 10).
I planned the turns from those earlier frames and checked the remaining
pill positions on the new frames. Each visible pill had 16 pixels of
colour `#006d55` in its seven-by-seven cell.

| Pickup ticks | Cells in order | Pills left | Last raw LCD CRC32 |
| --- | --- | ---: | --- |
| 74, 84 | (8, 10), (13, 10) | 8 | `0a5adfb9` |
| 94, 104 | (13, 5), (13, 0) | 6 | `c08db747` |
| 114, 124 | (8, 0), (8, 5) | 4 | `cb90f0b9` |
| 142 | (11, 5) | 3 | `32a4752b` |
| 166, 182 | (4, 4), (0, 0) | 1 | `f639a058` |
| 210 | (4, 6) | 0 | `e4ffe62e` |

At 15,625 ms the first process saved a checkpoint. A second process
loaded it and made two more turns. At 17,912 ms, 37 ms into the seventh
pickup cue, it saved another checkpoint with note 59 active and continued
without reloading. The last pill disappeared at 26,375 ms. The level
completion prompt appeared at 30,875 ms. Clear (button 2, guest −7)
selected **No** at 32,125 ms. The game confirmed the save at 32,250 ms.
The EEPROM payload changed from CRC32 `00da3a96` to `02df0e47`.
Only game context bytes +144, +148, +149 and +150 changed, from zero to
161, 2, 3 and 1 respectively.

Another process restored the 17,912 ms slot. Its first interval finished
the remaining 88 ms of the tick. All 8,448 signed samples in that interval
were nonzero. The previous LCD was reused once at 31,000 ms. The final
pre-stop state and the stored EEP1 matched the uninterrupted continuation.
The EEP1 SHA-256 was
`c44611db5e7f772b55afbcfe3110fb1261c4698cf7056c3d51c916d2169a5d91`.

## Level 003 and the checkpoint fault

A new process copied **only that EEP1**. It displayed level 003 at
4,500 ms (`bc81706f`), an Arena instruction page at 6,500 ms
(`92ebb3a4`) and the moving Arena banner at 10,500 ms (`3eb0dbbc`).
On both successful cold launches, opening the selector changed the live
EEPROM back to payload CRC32 `00da3a96`. The resulting files matched
the first trial's input. Preserve the EEP1 from **before** the next
launch to reproduce a saved stage.

The 10,500 and 12,125 ms Arena checkpoints both loaded on the unchanged
player. Pressing 2 at tick 98 turned the snake towards (9, 7). At
12,875 ms the pill moved to (6, 6). The game started another cue.
The 12,912 ms checkpoint passed the save-time byte comparison but a
fresh process reported `Invalid ExEn state array` before any input.
This 282,001-byte slot has SHA-256
`ded10c33f957413eca88914a41c640f941edb49755b1b08471281fc8cfa4e5c7`.

The EXP2 checksum and game and simulator IDs were correct.
[mathState](../../engines/exen/portable/language.cpp#L92) lazily appends
the trigonometric period and random accumulator to the declared static
fields of class 21. The class had two words before the pickup and four
after it. The other 62 class lengths were unchanged. The
[writer](../../engines/exen/portable/state.cpp#L80) saves all four, while
the original reader at `563869d4` limited each
class to its declared count. This explains the failure before the
reader reaches the audio data.

The private `state-math.patch` accepts exactly the declared count or
two extra words for EXP2 class 21, with a positive signed period for
the extended form. Other classes and EXP1 keep their prior size rules.
Only the private host link used the replacement object. Both the
12,125 ms and 12,912 ms slots serialized byte for byte immediately
after loading with this reader.
Pressing 4 at tick 106 moved the snake left. At 13,875 ms it took
the second pill and a new one appeared at (8, 1). The original player
reached the same point from the 12,125 ms slot with no intervening load.
Both processes saved at 13,912 ms. A fresh process using the private
reader loaded the second pickup with note 59 active and raw LCD
`721470a4`. It reserialized the slot exactly without advancing time.
The private card is `rescue/portable` under the evidence root. The slot
SHA-256 is `426e5b19ff5d6f2ab68082d5dbd51821c86016ee24e35ab1babf45ab45c9588f`.

## Direct comparisons

The [offline check](../../tools/exen-probe/check-level.py) compares the
restored image, subsequent clocks, submission flags, ARGB pixels, PCM
bytes, final EXP2 and EEP1. Counts exclude the initial restored image.
Audio is signed 16-bit interleaved stereo at 48 kHz. The CRCs below
cover the subsequent buffers and final state excluding its checksum.

| Continuation | Intervals / submissions | ARGB | PCM bytes / CRC32 | Nonzero samples / peak | Final EXP2 bytes / CRC32 |
| --- | ---: | --- | --- | ---: | --- |
| 002, 17,912–32,750 ms, unchanged | 119 / 118 | `a4fab4b8` | 2,848,896 / `ca07f768` | 308,416 / 8,224 | 226,673 / `476a911f` |
| 003, 12,912–13,912 ms, private reader against unchanged control | 9 / 8 | `485d2ee0` | 192,000 / `8fb2d26e` | 57,594 / 8,223 | 282,001 / `7314b8eb` |

## Private evidence and reproduction

GCC 13.3.0, C++20, Python 3.12.3 and zlib 1.3. The ignored directory
`build/continuation-1229/exen-level` holds the inputs, disposable cards,
`*.trace`, `*.views`, selected LCD captures and `compare.log`. See
`turn.time` for the original load error, `structure.log` for the static
field counts and `results.sha256` for the slot and binary identities.
The on-disk patch SHA-256 is
`d1c7306d35c98d12271c89faea04d98d38aaf64a230e572ae7af30b2650f1a4c`.
It passed `git apply --check` against the starting reader. Only the
private copy used that prototype. The EXN, simulator and prior EEP1 files
passed the final digest check.

Use Bash from the checkout root on this workstation while Godot is idle.
These checks read the retained evidence without running the VM.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
root="$d/exen-level"
cobra_leaf() { python3 -B "$d/gentle.py" taskset -c 3 "$@"; }
# Two source files have since changed. Check their original Git bytes separately.
for file in engines/exen/portable/{state,language}.cpp; do
    digest=$(awk -v path="$file" '$2 == path {print $1}' "$root/pins.sha256")
    test "$(git show "563869d4:$file" | sha256sum | cut -d' ' -f1)" = "$digest"
done
cobra_leaf sha256sum --quiet -c <(grep -Ev '/(state|language)[.]cpp$' "$root/pins.sha256")
cobra_leaf sha256sum --quiet -c "$root"/{copies,saved,results}.sha256
cobra_leaf cmp "$root/saved/eeprom.bin" build/continuation-exen-1230/original/portable/eeprom.bin
cobra_leaf python3 -B tools/exen-probe/check-level.py "$root" --arena
```

For fresh captures, use the verified private binaries in the same shell.
`guarded` links the new probe with the 12 unchanged objects.
`trial` substitutes only `state-host.o`, compiled from a private copy of
`state.cpp` with the above diff. The commands below use absolute ticks,
`:` for a three-tick press, `+` for extra milliseconds and `=` to check
a raw LCD CRC32. Every command is a separate process.

```bash
w=$(mktemp -d "$root/recheck.XXXXXXXX")
export TMPDIR="$PWD/$w"
cobra_play() {
    local binary=$1 mode=$2 input=$3 name=$4
    shift 4
    cobra_leaf "$root/$binary" "$mode" "$root/inputs/download1.exn" "$root/inputs" \
        "$input" "$w/$name" "$@" >"$w/$name.trace"
}
cobra_play guarded cold "$root/saved" field 10:5 34:5 37=492a3518 50:5 \
    63=b2c65bef 64:5 75=7c5b7ad1 86:2 106:4 116:8 125 save
finish=(150:4 164:8 168:4 172:2 180:4 184:8 200:6 208:2 257:C 262)
cobra_play guarded load "$w/field/portable" record 132:6 138:2 143+37 save "${finish[@]}"
cobra_play guarded load "$w/record/portable" replay 150:4 164:8 167=c18a9074 168:4 \
    172:2 180:4 183=f639a058 184:8 200:6 208:2 211=e4ffe62e 250=71696172 257:C 262=5a49de21
cobra_play guarded cold "$w/record/portable" next 10:5 34:5 50:5 64:5 84 save
cobra_play guarded load "$w/next/portable" arena 84=3eb0dbbc 84:5 97 save
cobra_play guarded load "$w/arena/portable" pickup 97=f2e299f6 98:2 103+37 save 106
# Expected failure on the original reader, before the first sampled frame.
if cobra_play guarded load "$w/pickup/portable" turn 106=ce8eaf33 106:4 111+37 save \
    2>"$w/turn.error"; then exit 1; fi
grep -Fx 'Invalid ExEn state array' "$w/turn.error"
cobra_play trial load "$w/pickup/portable" rescue 106=ce8eaf33 106:4 111+37 save
cobra_play guarded load "$w/arena/portable" control 97=f2e299f6 98:2 103+37 106=ce8eaf33 106:4 111+37 save
cobra_play trial load "$w/arena/portable" oldshape 97=f2e299f6
cobra_play trial load "$w/rescue/portable" handoff 111+37
cobra_leaf cmp "$w/rescue/portable/slot.exnstate" "$w/handoff/final.exp2"
cobra_leaf python3 -B tools/exen-probe/check-level.py "$w" --arena
```

For a new link, compile `tools/exen-probe/level.cpp` with
`c++ -std=c++20 -O0 -fPIC -pthread -Wall -Wextra -Werror -Iengines/exen/portable -c`.
Link that object with `build/continuation-exen-followup/obj/*.o` and
`-pthread -l:libz.so.1`. The trial uses the same compile flags for
`state-host.cpp` and omits the cached `state.o`. Guard each step separately.

Only one game edition, one LCD, injected keys and generated PCM were
checked. Arena remains unfinished. No malformed slot suite, EXP1 run,
speaker output, JNI, Android, device, Show FPS, build distribution or
release check.
