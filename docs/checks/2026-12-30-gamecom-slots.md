# Game.com slot 2 and saved data, 30 December 2026

Local standalone Linux host check for #93 and #161. The
[probe](../../tools/gameking-probe/test_gamecom_slots.py) generates the
system images and cartridges in a temporary directory. All six cached
Cub Spiele.Com files at `ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db` matched
the [input list](../../engines/gameking/portable/inputs.sha256). Only
[gamecom.cpp](../../engines/gameking/portable/gamecom.cpp) was recompiled.
The link reused the [29 December host objects](2026-12-29-gamecom-restore.md).

## What happened to slot 2

The [earlier observation](2026-12-30-gamecom-compat.md) reproduced on
both libraries. After three frames holding A, `pocket_slot()` read 2.
It read 0 after closing, reopening and loading, before another frame ran.
The SM8521 stores the cartridge latch at CSP2 byte 25. It remained 2.
The separate `cartridge_executed_this_frame` flag starts clear on boot.
The pinned `sm8521_run_cycles` sets it from the mapped banks at the start
of each frame. The [frontend](../../engines/gameking/portable/frontend.c)
samples the slot after execution. The adapter still reports 0 before the
first frame of this reopened session.

Holding A, adding Up, releasing both and moving and lifting the pen
produced slots 2, 2, 1, 1. All four LCD frames, PCM blocks and complete
checkpoints matched uninterrupted execution. No slot or input change
was needed for this sequence.

## The prompt could be skipped or repeated

The second guest selects slot 2, clears both P3 select bits and runs at
`0x6020`. Each 32 KiB cartridge writes its own slot number to the LCD
and SRAM while waiting for A and its release. With both select bits clear,
instruction fetches depend on the restored latch. The marker stayed 2.

The pinned `sm8521_step` in `cub/src/sm8521.c` allows the saved-data
prompt at bank 3, address `0x5e11`, once per boot. The guest calls that
address once per press and counts entries in SRAM byte 1 and on the LCD.
CSP2 omitted `allow_data_found_prompt`, so a load inherited the running
console's decision. Both errors changed guest execution.

| Counter after the indicated input | Uninterrupted | Before fix | After fix |
| --- | ---: | ---: | ---: |
| Rewind to before the first press, then press A | 1 | 0 | 1 |
| Reopen at the first press, release and press A again | 1 | 2 | 1 |

After the fix the full LCD, PCM, 66,212-byte checkpoint and 8,192-byte
battery file matched uninterrupted execution for each replayed step.
These counts demonstrate guest writes in the diagnostic. No commercial
game data loss or real firmware prompt was observed.

## Compatibility

The adapter records whether the prompt was seen in a formerly zero byte
at CSP2 offset 109, file offset 137, immediately after the `GCA1` tag.
The existing CRC covers this byte. A value of 2 with a recomputed CRC
was rejected without changing the running checkpoint. The outer version,
media identity, file size, mixer and SRAM layout are unchanged.

All three previous libraries supplied checkpoints before and after the
first prompt. All six loaded and immediately resaved byte for byte.
Each earlier library read the new state and cleared the flag on resave.
The candidate reloaded and resaved those downgraded states unchanged.
**An older checkpoint cannot say whether the prompt already ran.**
Zero allows the next prompt, matching a fresh boot. This also applies
when loading an old checkpoint over a running session that already saw
the prompt. The previous adapter inherited that session's choice.

## Reproduction

Run from the checkout root on this workstation. The baseline probe
exits with an assertion after printing counts 0 and 2. Run the remaining
commands separately. Each short job uses the common CPU lock and nice
level 18 through `gentle.py`.

```bash
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
export TMPDIR="$PWD/build/continuation-gamecom-slots"
mkdir -p "$TMPDIR"
base=build/continuation-gamecom-play/trial.so
legacy=build/gamecom-check/bin/trial.so
old=build/review-gameking-agent/obj
probe=tools/gameking-probe/test_gamecom_slots.py
python3 -B "$d/gentle.py" bash -ec 'grep "cub/" engines/gameking/portable/inputs.sha256 |
    (cd build/gameking-portable/sources && sha256sum -c -)'
python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$base"
python3 -B "$d/gentle.py" g++ -std=c++17 -Wall -Wextra -Werror -Wpedantic -fPIC -O1 \
    -Ibuild/gameking-portable/sources/cub/src -c engines/gameking/portable/gamecom.cpp -o "$TMPDIR/gamecom.o"
python3 -B "$d/gentle.py" g++ -shared -Wl,-z,defs -o "$TMPDIR/trial.so" "$TMPDIR/gamecom.o" \
    build/gamecom-check/bin/{machine,sm8521,audio}.o build/tiger-check/{sharp,segments,microvision,brick}.o \
    "$old"/{core65,cpu-*,epoch*,hartung,src-machine.cpp,timetop}.o build/review-segments-agent/obj/liblcd.a -lz -lm
python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$TMPDIR/trial.so" \
    --previous "$legacy" --previous build/continuation-gamecom-restore/trial.so --previous "$base"
python3 -B "$d/gentle.py" python3 -B tools/gameking-probe/test_gamecom.py --lib "$TMPDIR/trial.so"
python3 -B "$d/gentle.py" python3 -B tools/gameking-probe/test_gamecom_clip.py --lib "$TMPDIR/trial.so"
python3 -B "$d/gentle.py" sha256sum "$legacy" build/continuation-gamecom-restore/trial.so \
    "$base" "$TMPDIR/trial.so" engines/gameking/portable/gamecom.cpp
```

| Linux input or output | SHA-256 |
| --- | --- |
| Pre-mixer host | `a965f418679a0311ab0bd80a2473632f9befd2e82bbc3fdd8e425dceb3dd00d6` |
| Mixer restore host | `183a7dd4e23b1816fc1a346726f4ec64722c5dcfb4c36f35a47997bd66416fb2` |
| Clip timing baseline | `f5ccc53db60b656b4eb21f0506deb9ce377d8d0c539ca8ac9b88ca951744ef93` |
| Updated gamecom.cpp | `437a8ac68789b843aa2701f388f6dad6859ccec690f2d7eca2ebea1cfcee87ba` |
| Updated host | `f64787dd8b7b7d133fd6126ab8afe2eea0d097dbf2ae4e7bced35855606ff2ed` |

The [existing diagnostic](../../tools/gameking-probe/test_gamecom.py)
passed six image sizes, both slots, 12 keys, pen input, audio, SRAM and
state checks. The [clip probe](../../tools/gameking-probe/test_gamecom_clip.py)
matched all 800 stereo pairs in each of two comparisons.

The main probe reopens the console in the same Python process. A
separate writer and reader also compared the two frames after the
first A press. Both runs produced SHA-256
`947500e0f0d59c61b6f8289baf446233ce41ac00b37b5f42f5f5fea3f4bfe930`
over the LCD, PCM, checkpoint and SRAM for release and the next press.
Both SRAM markers were 2 and both counters were 1. The boot clock can
change the hash across independent runs. Use the same shell for both
steps and compare the two printed hashes within a run.

```bash
pair=$(mktemp -d "$TMPDIR/pair.XXXXXXXX")
for mode in write read
do
    python3 -B "$d/gentle.py" python3 -B - "$TMPDIR/trial.so" "$pair" "$mode" <<'PY' || break
from pathlib import Path
import sys
sys.path.insert(0, 'tools/gameking-probe')
from test_gamecom_restore import digest
from test_gamecom_slots import A, Host, guest, sample
host, folder, mode = Host(Path(sys.argv[1])), Path(sys.argv[2]), sys.argv[3]
slot, result = folder / 'slot.pocketstate', folder / 'expected'
if mode == 'write':
    assert host.start(guest(folder), folder)
    sample(host, folder, 0)
    slot.write_bytes(sample(host, folder, A)[2])
else:
    assert host.start(folder / 'gamecom.portable', folder)
    assert host.load(slot.read_bytes()) and host.save() == slot.read_bytes()
frames = [sample(host, folder, keys) for keys in (0, A)]
assert all(row[3][:2] == bytes([2, 1]) for row in frames)
host.close()
if mode == 'write':
    result.write_bytes(digest(frames))
else:
    assert digest(frames) == result.read_bytes()
print(mode, digest(frames).hex())
PY
done
```

No full build or shared test cycle, Android, JNI, physical input, Retroid,
Show FPS, Pocket Pro, retail media, package upgrade or live release check
was performed.
