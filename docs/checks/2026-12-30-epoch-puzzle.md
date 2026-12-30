# Epoch Game Pocket Computer sliding puzzle on Linux

30 December 2026 · [#100](https://github.com/EriArk/JavaEmulator/issues/100) and
[#161](https://github.com/EriArk/JavaEmulator/issues/161) · Local host only.
Work started on shared `main` at `8390434e64a1`.

The built-in puzzle reached the ordered board after a restore in a new
process. The first neutral frame preserved all 11 letters and the hole.
The player then completed 18 legal slides including two reverse moves and
their replay. The [probe](../../tools/gameking-probe/epoch-puzzle.py) uses
the existing machine API. This run exposed no compatibility defect that
warrants a change to [epoch.cpp](../../engines/gameking/portable/epoch.cpp).

## Reading the guest board

The [earlier check](2026-12-30-early-handhelds.md) stopped at frame 239.
I inspected its ordered and shuffled LCD captures. The ordered screen at
frame 179 shows `ABCD / EFGH / IJK.` with a solid dark hole. The probe checks
that frame's SHA-256, then labels the 12 distinct cell interiors by position.
On the 75 × 64 XRGB8888 display each interior is 15 × 15 pixels, starting
at x = 6, 22, 38, 54 and y = 13, 29, 45. Exact matches to those 12 cell
hashes identify the letters and hole in later frames. The clock and grid
lines are outside the samples. The second process receives the same
dictionary of hashes, with no need to replay the opening.

Each direction names the **tile's motion** towards the hole. For example,
Left moves J from column 3 to column 2 on the shuffled top row. The probe
computes the permitted swap from the previous observed grid. During a
redraw only the two participating cells may be incomplete. The other ten
must retain their identities. A completed grid must match the predicted
swap and remain in place through release.

| Frame, starting at 0 | Input or event | Observed rows, with `.` for the hole |
| ---: | --- | --- |
| 239 | Select and Start | `E.JK / IADC / FGBH` |
| 259 | First Left | `EJ.K / IADC / FGBH` |
| 1199 | Save after `LLURDRUULDDL` | `EAC. / IGJD / FBKH` |
| 1200 | First neutral frame after load | `EAC. / IGJD / FBKH` |
| 1279 | Left blocked at right edge, clock area changed | `EAC. / IGJD / FBKH` |
| 1308 | Right returns C | `EA.C / IGJD / FBKH` |
| 1378 | Up returns J | `EAJC / IG.D / FBKH` |
| 1536 | Down then Left restores the saved arrangement | `EAC. / IGJD / FBKH` |
| 2577 | One slide left | `ABCD / EFGH / IJ.K` |
| 2667 | Last Left moves K | `ABCD / EFGH / IJK.` |

The final 14 directions were `UURDRURDDLUULL`. The route has 26 forward
slides plus four for retracing and redoing two moves. Undo here means
ordinary opposite pad presses. There was one blocked attempt and no second
load. After the last release interval ended at frame 2719 the whole screen,
including the clock, stayed identical for another 120 neutral frames.

## Cross-process comparison

The recording process (PID 235850) saved a fresh 3,024-byte v1 checkpoint
and continued uninterrupted. The restore process (PID 236404) opened the
same firmware without a cartridge, loaded that file and resaved it identically
in memory before stepping. Both runs matched over frames 1200–2839 inclusive,
covering 1,640 full displays and 1,312,000 generated stereo pairs at 48 kHz.

| SHA-256 input | Matched digest |
| --- | --- |
| Checkpoint | `9885bc29f1205a7085d68ab1c1d3cd634111f98fa522e24b8a4d2b65dbf04712` |
| Concatenated XRGB8888 frames | `598da0ebf1932442c976e375709ae8eee860599c3ac330339628e2c756b7d82f` |
| Concatenated stereo PCM | `ddfa613157df312d831b22be5e36ff673e5ef696d8c0edd4dba8ccba5baf34d0` |
| Final serialized state | `b1072827247e2c470a314a32c328b4e05746317acc7db2b8d5132fcd9fb2c8d5` |

## Reproduction

Linux 7.0.0-56-generic x86-64, Python 3.12.3. Use the cached
[early restore player](2026-12-30-early-restore.md) and the authorized
4,096-byte `egpcboot.bin` (CRC32 `ee1ea65d`). The probe checks the
[existing SHA-256 pin](../../tools/gameking-probe/test.py) before launch.
The library and adapter source matched the earlier build record. No rebuild.

Run from the checkout root in Bash. The two player invocations are separate
low-priority, single-CPU jobs. Use a new private directory for each recording.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
root="$PWD/$d/epoch-puzzle"
mkdir -p "$root"
o=$(mktemp -d "$root/run.XXXXXX")
export TMPDIR="$o"
lib=build/continuation-early-restore/run.28eECM/libabyssgameking_portable.so
boot=build/pocket-review/fixtures/egpcboot.bin
probe=tools/gameking-probe/epoch-puzzle.py
expected=fa8ccb7203f805cd44976ea9827fb6cce333492a002eacb6f1e7490002369a7b
printf '%s  %s\n' "$expected" "$lib" | python3 -B "$d/gentle.py" taskset -c 3 sha256sum --check -
python3 -B "$d/gentle.py" taskset -c 3 python3 -B -u "$probe" record "$o/session" \
    --lib "$lib" --boot "$boot" | tee "$o/record.log"
python3 -B "$d/gentle.py" taskset -c 3 python3 -B -u "$probe" restore "$o/session" \
    --lib "$lib" --boot "$boot" | tee "$o/restore.log"
```

The original ignored evidence is under `build/continuation-1229/epoch-puzzle/`
in `input.log`, `record.log`, `restore.log` and `session/reference.json`.
The private `session/puzzle.v1` came only from this probe. The log columns
for a slide give the first settled frame, direction, moved letter and board
in row order. Select was held on frames 125–134 and Start on 200–209.
Each legal press lasted 24 frames followed by 56 released. The blocked
press used 24 frames and 55 released after the first neutral frame.
Exploratory runs with shorter taps and gaps missed some moves. Their timing
alone cannot distinguish guest polling from a host input issue.

This covers one deterministic shuffle with injected input. No user saves,
cartridges, legacy state conversion, JNI, Android, Retroid, physical or touch
controls, audio playback, Show FPS, wall-clock accuracy, updates, distribution
or live release checks. The earlier private device result used a different
engine.
