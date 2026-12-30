# Bellwake on the standalone Hartung Game Master

30 December 2026 · [#110](https://github.com/EriArk/JavaEmulator/issues/110)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161) · Linux host only.
Work started on shared `main` at `414523f562d1`. The portable engine is unchanged.

## One playable level

**Bellwake 1.0** gives a skiff 32 strokes to ring three bells and return
to the anchor at A6. Columns run A–G from the left and rows 1–6 from
the top. D5 opens at low tide and D2 at high tide. Each new bell scores
one point and reverses the tide. The top strip shows score, tide and
strokes left. The bottom strip reports a blocked gate, a reef, the
action available on a bell, the trip home, exhaustion or victory.

| Input | Machine mask | Guest action |
| --- | ---: | --- |
| U, D, L, R | `0x10`, `0x20`, `0x40`, `0x80` | Row one cell. A collision costs no stroke. |
| A | `0x01` | Ring the bell under the boat once. |
| B | `0x100` | Undo the last successful move or ring once, including after running dry. |
| S | `0x08` | Start over, including after victory. |

The masks enter [the Hartung adapter](../../engines/gameking/portable/hartung.cpp)
after the frontend's A/B exchange. The cartridge reads active-low port A.
It handles rising presses, with Start, undo and ring taking priority over
movement. Add A while holding a direction to ring without moving again.
Release before repeating a direction. The two LCDs share the command and
data addresses at `$4000` and `$4001`. Port C selects the upper or lower
display and drives a one-bit speaker on bit 4. Short tones block guest
polling. Very short taps during a tone could be missed.

## Inputs and boundaries

The [source](../../tools/gameking-probe/master-game/bellwake.py) builds
both inputs from scratch in Python. The reset stub contains eight bytes
(`04 f0 ff 68 ff 54 00 80`) followed by `ff` padding. Its three
instructions set SP to `$fff0`, select the `$ff` RAM page in V and jump
to `$8000`. It supplies no console services. The cartridge contains the
original uPD78C11 program, chart, tile art, lettering and tone routines.
Movement, collision, scoring, screen writes, audio, undo and restart all
run on the guest. No assembler package, firmware dump, external game,
private guest code or imported asset was used. The new sources use
GPL-3.0-only.

Linux 7.0.0-56-generic x86-64, Python 3.12.3. The cached
[early restore library](2026-12-30-early-restore.md) matched its recorded
digest. All ten offline `maestro/` entries matched the
[input manifest](../../engines/gameking/portable/inputs.sha256).
The opcode and LCD reference was the selected GMaestro source at
`c49773ac86ef0cbf6a79a5cc70d825fd89c23a09` in that cache. See the
[component notices](../../engines/gameking/portable/NOTICE.txt) and
[original selection](2026-12-26-standalone-handhelds.md). No rebuild or
independent binary-to-source comparison.

| Input | SHA-256 |
| --- | --- |
| Cached `libabyssgameking_portable.so` | `fa8ccb7203f805cd44976ea9827fb6cce333492a002eacb6f1e7490002369a7b` |
| Generated 4,096-byte reset input | `669053c69c1250631dd56febea01e3480fdff2ed7cb7617bb9bc7199a4faf501` |
| Generated 8,192-byte cartridge | `6157d6ab7929dde710cf1e795d1d806a420709e714e8ff3140f392993dbdb890` |

## LCD observations

The [Linux probe](../../tools/gameking-probe/master-game/play.py) uses
the existing [machine API binding](../../tools/gameking-probe/test.py).
It injects button masks and reads 61 × 64 XRGB8888 frames. At each
landmark it recognizes the two strips, all 42 tiles and the side borders
using the original artwork as a dictionary. It checks the result against
a separate route and expected chart. The boat hides the tile under it.
These comparisons use neither a RAM decoder nor a host drawing of the
board. The log counts completed steps, restarting at zero after the save.

| Step count | Input or observation | Boat | Bells | Strokes |
| ---: | --- | --- | ---: | ---: |
| 1 | Opening, low tide | A6 | 0 | 32 |
| 61 | Right into closed D2 | C2 | 0 | 26 |
| 73 | Ring, D2 opens and D5 closes | C1 | 1 | 25 |
| 79 / 85 | Duplicate ring refused, then B undoes the first ring | C1 | 1 → 0 | 25 |
| 103 | After ringing again, enter D2 | D2 | 1 | 23 |
| 122 / 123 | Right, then add A and save mid-tone | G1 | 1 → 2 | 19 |
| +5 | Hold both, release Right, release A | G1 | 2 | 19 |
| +35 | Third bell, `BACK TO PORT` | G5 | 3 | 15 |
| +53 | D5 blocks Left | E5 | 3 | 13 |
| +131 / +137 | Exhaustion and blocked movement | B5 | 3 | 0 |
| +143 | B recovers one stroke | B6 | 3 | 1 |
| +149 / +155 | Left wins, Right cannot leave the win screen | A6 | 3 | 0 |
| +161 | Start reproduces the entire opening frame | A6 | 0 | 32 |
| +185 | Row through the reopened lower passage | D5 | 0 | 28 |

An independent `play RRURRRRAL` input reached **F5 with 24 strokes left**.
It rang G5 first. Both northern bells remained visible, G5 showed water,
D2 was open and D5 was shut. This used the same cartridge as the main
route. Only this short branch was played in that order.

## Cold checkpoint

The recording process (PID 285726) continued without loading. A new
process (PID 287107) opened the generated pair, loaded the 3,836-byte
model 3 v1 state via `retro_unserialize` and resaved identical bytes
before stepping. The first resumed frame matched the last saved picture.
The second bell was already sounding at the split. The recording and
continuation together contained 30 rising edges for that bell. The first
and third bells produced 24 and 36, blocked actions 8 and the victory
sequence 78. Both channels used levels 0 and 16,384.

The probe compared **all 185 continuation frames and 148,000 stereo pairs**
(800 per step at 48 kHz) byte for byte, including the turn after reset.
It also compared the states at victory and at the end. The captures use
little-endian XRGB8888 and signed 16-bit interleaved stereo.

| Evidence | SHA-256 |
| --- | --- |
| Opening and reset LCD | `3f3d4ec0d49e3fd037096d3f92419f43c3808c9e53b2aa79424019b022ff642a` |
| LCD at the second bell | `2bb618a4c25c8e6fa7c3c9a413e6ec98050128d42fbef3cbf9e5edbf94bfcb14` |
| Checkpoint | `8e9b98a3e7cbe7d259d04fb2634b6ffd5fc7ac3bcfa579d4f5b69e55f154cef6` |
| Victory LCD | `003d267fc1948cc729cd8b225dc6b822f4127a64c935bde089c7ef9071d7294d` |
| Victory state | `ae9ab08170062e16618b114f8e6f21b1da76e13cbb7272eb1c9941780367fd42` |
| Continuation LCDs | `13466e7b447d0674af56de16fc298f8ef2df2641753c68dfbd2bdbdbf9d8c62e` |
| Continuation PCM | `0da211c9623c9dd6810a3ea572dd202c573e787b70090224e2bd292fdc07e79c` |
| Final state | `f0a46bd4691db25abf2b049ae96eabd87480284cff5647c88a9fe11223212c26` |

## Reproduction

Run from the checkout root in Bash with the local cache and workload
wrapper. Each invocation is a separate short, single-CPU job. Use a new
directory for each recording. The original ignored evidence is under
`build/continuation-1229/master-play/` in `inputs.log`, `record.log`,
`restore.log`, `alternate.log` and `session/`. The program creates its
two inputs in temporary storage. No firmware or cartridge path is needed.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
root="$PWD/$d/master-play"
mkdir -p "$root"
o=$(mktemp -d "$root/run.XXXXXX")
export TMPDIR="$o"
p=tools/gameking-probe/master-game
lib=build/continuation-early-restore/run.28eECM/libabyssgameking_portable.so
expected=fa8ccb7203f805cd44976ea9827fb6cce333492a002eacb6f1e7490002369a7b
leaf=(python3 -B "$d/gentle.py" taskset -c 3)
printf '%s  %s\n' "$expected" "$lib" | "${leaf[@]}" sha256sum --check -
probe=(python3 -B -u "$p/play.py" --lib "$lib")
"${leaf[@]}" "${probe[@]}" record "$o/session" | tee "$o/record.log"
"${leaf[@]}" "${probe[@]}" restore "$o/session" | tee "$o/restore.log"
"${leaf[@]}" "${probe[@]}" play RRURRRRAL | tee "$o/alternate.log"
```

`play` accepts a finite string of turns from reset and prints the actual
LCD in the terminal. Omit the string for the opening. Each normal press
lasts four steps followed by two released. At the recording split the
probe holds Right for one step, adds A for one step, saves, then holds
both for three more, A alone for one and neither for one.

## Still open

No interpreter defect blocked this level. An owner-approved Game Master
MCU image and matching commercial cartridge are still needed to check
the factory boot path and that particular title. The
[earlier portable diagnostics](2026-12-30-early-handhelds.md) and
[private Retroid results](2026-11-22-hartung.md) have different scopes.
The latter used the MAME backend. Neither those runs nor the
[JNI file checks](2026-12-30-early-handheld-saves.md) were repeated here.

No hardware accuracy, real-time performance, physical or touch input,
speaker playback, visible Show FPS, Android, import, user saves, upgrade,
backup, legacy slot conversion, packaging, distribution or live release
verification. This is local probe source and evidence only.
